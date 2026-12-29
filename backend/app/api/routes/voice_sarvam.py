"""Authenticated FastAPI routes for LokMitra's Sarvam AI Voice Agent stack:
- Saaras STT (`saaras:v4`) with auto language detection
- Sarvam Prism Decisions API (`sarvam-prism`, `/v2/systemone`) for intent routing & urgency
- Token Factory (`sarvam-105b-conversations`, `/v2/chat/completions`) with real-time SSE streaming
- Bulbul TTS (`bulbul:v3`) for warm, natural spoken Indic replies

SARVAM_API_KEY stays strictly server-side.
"""

from __future__ import annotations

import asyncio
import base64
import json
import urllib.parse
from typing import Any, Optional

from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile, WebSocket, WebSocketDisconnect
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.core.security import enforce_rate_limit, get_current_user_id
from app.integrations.sarvam.exceptions import SarvamError
from app.models.chat_session import ChatMessage, ChatSession
from app.repositories.hybrid_document_repository import UserDocumentRepository
from app.services.a2ui_service import build_a2ui_surface
from app.services.eligibility_service import DeterministicEligibilityService
from app.services.sarvam_service import SarvamService
from app.services.scheme_catalog import list_scheme_definitions

router = APIRouter(prefix="/api/v1/voice", tags=["Sarvam Voice Agent"])

_MAX_AUDIO_BYTES = 10 * 1024 * 1024  # 10 MB


class VoiceHistoryTurn(BaseModel):
    role: str = Field(pattern="^(user|assistant)$")
    content: str


class MinimalVoiceContextDto(BaseModel):
    first_name: Optional[str] = None
    state: Optional[str] = None
    district: Optional[str] = None
    age_band: Optional[str] = None
    verified_document_types: list[str] = Field(default_factory=list)


class VoiceTurnRequest(BaseModel):
    utterance: str = Field(min_length=1, max_length=2000)
    language_code: str = "en-IN"
    scheme_id: Optional[str] = None
    session_id: Optional[str] = None
    include_tts_audio: bool = True
    tts_speaker: Optional[str] = None
    interaction_mode: str = Field(default="chat", pattern="^(chat|call)$")
    history: list[VoiceHistoryTurn] = Field(default_factory=list)
    context: MinimalVoiceContextDto = Field(default_factory=MinimalVoiceContextDto)


class VoiceTurnResponse(BaseModel):
    reply_text: str
    language_code: str
    provider: str
    model: str
    session_id: Optional[str] = None
    matched_scheme_id: Optional[str] = None
    matched_scheme_name: Optional[str] = None
    eligibility_hint: Optional[str] = None
    prism: Optional[dict[str, Any]] = None
    a2ui: Optional[dict[str, Any]] = None
    audio_base64: Optional[str] = None
    audio_mime_type: Optional[str] = None
    tts_provider: Optional[str] = None
    tts_model: Optional[str] = None
    tts_speaker: Optional[str] = None


class TtsRequest(BaseModel):
    text: str = Field(min_length=1, max_length=2400)
    language_code: str = "en-IN"
    speaker: Optional[str] = None
    pace: float = 1.0


class TtsResponse(BaseModel):
    audio_base64: str
    mime_type: str
    language_code: str
    speaker: str
    model: str
    provider: str


class PrismClassifyRequest(BaseModel):
    utterance: str = Field(min_length=1, max_length=2000)


class CreateSessionRequest(BaseModel):
    title: Optional[str] = None
    mode: str = Field(default="chat", pattern="^(chat|call)$")
    language_code: str = "en-IN"


def _persist_turn_messages(
    db: Session,
    user_id: str,
    session_id: Optional[str],
    utterance: str,
    reply_text: str,
    language_code: str,
    mode: str,
    model_tag: Optional[str],
    a2ui_payload: Optional[dict[str, Any]],
    prism_payload: Optional[dict[str, Any]],
) -> str:
    from datetime import datetime, timezone

    now = datetime.now(timezone.utc)
    sess: Optional[ChatSession] = None
    if session_id:
        candidate = db.get(ChatSession, session_id)
        if candidate is not None and candidate.user_id == user_id:
            sess = candidate
    if sess is None:
        title = (utterance.strip()[:58] + "…") if len(utterance.strip()) > 58 else (utterance.strip() or "New conversation")
        sess = ChatSession(
            user_id=user_id,
            title=title,
            mode=mode,
            language_code=language_code,
            created_at=now,
            updated_at=now,
        )
        db.add(sess)
        db.flush()
    else:
        if sess.title == "New conversation" and utterance.strip():
            sess.title = (utterance.strip()[:58] + "…") if len(utterance.strip()) > 58 else utterance.strip()
        sess.updated_at = now
        sess.language_code = language_code

    db.add(
        ChatMessage(
            session_id=sess.id,
            role="user",
            content=utterance.strip(),
            language_code=language_code,
            created_at=now,
        )
    )
    if reply_text.strip():
        db.add(
            ChatMessage(
                session_id=sess.id,
                role="assistant",
                content=reply_text.strip(),
                language_code=language_code,
                model_tag=model_tag,
                a2ui_json=json.dumps(a2ui_payload, ensure_ascii=False) if a2ui_payload else None,
                prism_json=json.dumps(prism_payload, ensure_ascii=False) if prism_payload else None,
                created_at=now,
            )
        )
    db.commit()
    return sess.id


@router.get("/sessions", dependencies=[Depends(enforce_rate_limit)])
def list_chat_sessions(
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
) -> dict[str, Any]:
    rows = (
        db.query(ChatSession)
        .filter(ChatSession.user_id == user_id)
        .order_by(ChatSession.updated_at.desc())
        .limit(50)
        .all()
    )
    items = [
        {
            "id": s.id,
            "title": s.title,
            "mode": s.mode,
            "language_code": s.language_code,
            "message_count": len(s.messages),
            "updated_at": s.updated_at.isoformat(),
        }
        for s in rows
    ]
    return {"sessions": items}


@router.post("/sessions", dependencies=[Depends(enforce_rate_limit)])
def create_chat_session(
    payload: CreateSessionRequest,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
) -> dict[str, Any]:
    sess = ChatSession(
        user_id=user_id,
        title=(payload.title or "").strip()[:140] or "New conversation",
        mode=payload.mode,
        language_code=payload.language_code,
    )
    db.add(sess)
    db.commit()
    db.refresh(sess)
    return {
        "id": sess.id,
        "title": sess.title,
        "mode": sess.mode,
        "language_code": sess.language_code,
        "message_count": 0,
        "updated_at": sess.updated_at.isoformat(),
    }


@router.get("/sessions/{session_id}", dependencies=[Depends(enforce_rate_limit)])
def get_chat_session(
    session_id: str,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
) -> dict[str, Any]:
    sess = db.get(ChatSession, session_id)
    if sess is None or sess.user_id != user_id:
        raise HTTPException(status_code=404, detail="Chat session not found.")
    msgs = []
    for m in sess.messages:
        msgs.append(
            {
                "id": m.id,
                "role": m.role,
                "text": m.content,
                "language_code": m.language_code,
                "model_tag": m.model_tag,
                "a2ui": json.loads(m.a2ui_json) if m.a2ui_json else None,
                "prism": json.loads(m.prism_json) if m.prism_json else None,
                "created_at": m.created_at.isoformat(),
            }
        )
    return {
        "id": sess.id,
        "title": sess.title,
        "mode": sess.mode,
        "language_code": sess.language_code,
        "messages": msgs,
    }


@router.delete("/sessions/{session_id}", dependencies=[Depends(enforce_rate_limit)])
def delete_chat_session(
    session_id: str,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
) -> dict[str, Any]:
    sess = db.get(ChatSession, session_id)
    if sess is None or sess.user_id != user_id:
        raise HTTPException(status_code=404, detail="Chat session not found.")
    db.delete(sess)
    db.commit()
    return {"deleted": True, "id": session_id}


def get_sarvam_service(
    settings: Settings = Depends(get_settings),
    db: Session = Depends(get_db),
) -> SarvamService:
    return SarvamService(settings=settings, db=db)


def _resolve_grounding(
    db: Session,
    user_id: str,
    payload: VoiceTurnRequest,
) -> tuple[list[dict[str, Any]], list[Any], Any, Optional[dict[str, Any]], Optional[str], dict[str, tuple[str, str]]]:
    target_state = (payload.context.state or "").strip().lower()
    all_schemes = list_scheme_definitions()
    relevant = [
        s
        for s in all_schemes
        if s.jurisdiction == "CENTRAL"
        or (target_state and (s.state_name or "").strip().lower() == target_state)
        or not target_state
    ]
    q = payload.utterance.lower()
    q_norm = q.replace("-", " ")
    matched = next(
        (
            s
            for s in relevant
            if (payload.scheme_id and s.scheme_id == payload.scheme_id)
            or s.name.lower() in q
            or s.scheme_id.lower() in q
            or s.scheme_id.replace("-", " ").lower() in q_norm
        ),
        None,
    )

    # Smart topic-based grounding so the LLM does NOT randomly talk about PM-KISAN / PM-JAY
    # when the citizen is greeting, asking about education, housing, jobs, etc.
    overview_tokens = ("all schemes", "list schemes", "available schemes", "compare schemes", "show schemes", "what schemes", "which schemes", "schemes for me")
    category_keywords = {
        "AGRICULTURE": ("farm", "farmer", "kisan", "crop", "land", "agricultur", "tractor", "seed", "irrigation", "fasal", "kcc"),
        "HEALTHCARE": ("health", "hospital", "medical", "doctor", "insurance", "ayushman", "pmjay", "pm-jay", "treatment", "medicine", "generic", "abha"),
        "EDUCATION": ("student", "scholarship", "college", "school", "study", "education", "laptop", "tuition", "degree", "skill", "loan", "vidyalaxmi", "pmkvy"),
        "HOUSING": ("house", "home", "housing", "awas", "rent", "flat", "construction", "solar", "electricity", "bijli", "pmay"),
        "WOMEN_AND_CHILD": ("woman", "women", "girl", "daughter", "mother", "maternity", "pregnant", "lpg", "gas", "ujjwala", "sukanya", "lakshmi", "ladli", "subhadra", "kanyashree"),
        "SOCIAL_SECURITY": ("pension", "widow", "senior", "elderly", "retired", "disability", "artisan", "vendor", "business", "mudra", "vishwakarma", "svanidhi", "apy", "micro", "monthly"),
    }

    if matched is not None:
        llm_schemes = [matched]
    elif any(tok in q for tok in overview_tokens):
        llm_schemes = relevant
    else:
        matched_cats = {
            cat for cat, kws in category_keywords.items() if any(kw in q for kw in kws)
        }
        if matched_cats:
            llm_schemes = [s for s in relevant if (s.category or "").upper() in matched_cats]
        else:
            # Open-ended greeting or unrelated need: pass empty list so LLM interacts naturally first!
            llm_schemes = []

    grounded_dicts = [
        {
            "scheme_id": s.scheme_id,
            "name": s.name,
            "jurisdiction": s.jurisdiction,
            "category": s.category,
            "benefit_summary": s.benefit_summary,
            "required_documents": s.required_documents,
        }
        for s in llm_schemes
    ]
    user_docs = UserDocumentRepository(db).list_for_user(user_id)
    doc_status_by_type: dict[str, tuple[str, str]] = {}
    for d in user_docs:
        dt = (d.document_type or "").lower().strip()
        st = (d.status or "").lower().strip()
        src = (d.source or "").lower().strip()
        if not dt:
            continue
        # Prefer verified DigiLocker record if multiple exist
        existing = doc_status_by_type.get(dt)
        if existing is None or (st == "verified" and existing[0] != "verified"):
            doc_status_by_type[dt] = (st, src)

    eligibility_snapshot: Optional[dict[str, Any]] = None
    eligibility_hint: Optional[str] = None
    if matched is not None:
        scheme_docs = [d for d in user_docs if not d.scheme_id or d.scheme_id == matched.scheme_id]
        report = DeterministicEligibilityService().evaluate(matched.scheme_id, scheme_docs)
        eligibility_snapshot = {
            "scheme_id": report.scheme_id,
            "scheme_name": report.scheme_name,
            "outcome": report.outcome,
        }
        eligibility_hint = report.outcome.replace("_", " ").title()
    return grounded_dicts, relevant, matched, eligibility_snapshot, eligibility_hint, doc_status_by_type


def _verify_ws_user_id(websocket: WebSocket, settings: Settings) -> Optional[str]:
    """Verify Firebase Bearer token (header or `?token=` query param) or dev header for WebSocket streams."""
    auth_header = websocket.headers.get("authorization")
    token_param = websocket.query_params.get("token")
    bearer: Optional[str] = None
    if auth_header and auth_header.lower().startswith("bearer "):
        bearer = auth_header.split(" ", 1)[1].strip()
    elif token_param:
        bearer = token_param.strip()

    if settings.AUTH_MODE == "firebase":
        if not bearer:
            return None
        try:
            from firebase_admin import auth as firebase_auth

            decoded = firebase_auth.verify_id_token(bearer)
            uid = decoded.get("uid")
            return str(uid) if uid else None
        except Exception:
            return None

    # Dev / test mode
    for key in ("x-user-id", "x-citizen-id"):
        val = websocket.headers.get(key) or websocket.query_params.get(key)
        if val and val.strip():
            return val.strip()
    if bearer:
        if bearer.startswith("dev:"):
            return bearer.split(":", 1)[1].strip() or "dev-user"
        return "dev-user"
    return None


@router.websocket("/stt/ws")
async def voice_stt_realtime_ws(
    websocket: WebSocket,
    settings: Settings = Depends(get_settings),
) -> None:
    """Real-time streaming STT proxy to Sarvam Saaras v4 (`speech-to-text-realtime/ws`).

    Streams raw 16 kHz mono linear16 PCM from Android/Web directly to Sarvam and forwards
    `vad.speech_start`, `transcript.partial`, `vad.speech_end`, and `transcript.final`
    events back token-by-token. `SARVAM_API_KEY` stays strictly server-side.
    """
    user_id = _verify_ws_user_id(websocket, settings)
    if not user_id:
        await websocket.close(code=4401, reason="Unauthorized")
        return

    if not settings.SARVAM_API_KEY:
        await websocket.close(code=1011, reason="Sarvam API key not configured")
        return

    await websocket.accept()

    raw_lang = (websocket.query_params.get("language_code") or "auto").strip()
    if raw_lang.lower() in {"", "auto", "unknown"}:
        lang = "auto"
    elif raw_lang.lower() in {"od-in", "od", "or"}:
        lang = "or-IN"
    elif "-" in raw_lang:
        lang = raw_lang
    else:
        lang = f"{raw_lang}-IN"

    upstream_params = urllib.parse.urlencode(
        {
            "language_code": lang,
            "model": settings.SARVAM_STT_MODEL,
            "encoding": "linear16",
            "sample_rate": "16000",
        }
    )
    upstream_url = f"wss://api.sarvam.ai/speech-to-text-realtime/ws?{upstream_params}"

    import websockets

    try:
        async with websockets.connect(
            upstream_url,
            additional_headers={"Api-Subscription-Key": settings.SARVAM_API_KEY},
            open_timeout=10,
            ping_interval=20,
        ) as upstream:
            async def client_to_sarvam() -> None:
                while True:
                    msg = await websocket.receive()
                    if msg.get("type") == "websocket.disconnect":
                        break
                    raw_bytes = msg.get("bytes")
                    if raw_bytes:
                        b64 = base64.b64encode(raw_bytes).decode("ascii")
                        await upstream.send(json.dumps({"event": "audio_input", "audio": b64}))
                        continue
                    text_msg = msg.get("text")
                    if text_msg:
                        try:
                            parsed = json.loads(text_msg)
                        except json.JSONDecodeError:
                            continue
                        ev = parsed.get("event")
                        if ev in {"audio_input", "config.update", "flush", "end"}:
                            await upstream.send(json.dumps(parsed))

            async def sarvam_to_client() -> None:
                async for raw_msg in upstream:
                    if isinstance(raw_msg, str):
                        await websocket.send_text(raw_msg)
                    elif isinstance(raw_msg, (bytes, bytearray)):
                        await websocket.send_bytes(bytes(raw_msg))

            tasks = [
                asyncio.create_task(client_to_sarvam()),
                asyncio.create_task(sarvam_to_client()),
            ]
            done, pending = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
            for p in pending:
                p.cancel()
            for d in done:
                exc = d.exception()
                if exc and not isinstance(exc, (WebSocketDisconnect, asyncio.CancelledError)):
                    raise exc
    except WebSocketDisconnect:
        return
    except Exception:
        try:
            await websocket.send_text(
                json.dumps({"event": "error", "message": "Realtime speech stream disconnected."})
            )
            await websocket.close(code=1011)
        except Exception:
            pass


@router.post("/stt", dependencies=[Depends(enforce_rate_limit)])
async def voice_stt(
    file: UploadFile = File(...),
    language_code: Optional[str] = Form(default=None),
    mode: str = Form(default="transcribe"),
    _user_id: str = Depends(get_current_user_id),
    service: SarvamService = Depends(get_sarvam_service),
) -> dict[str, Any]:
    audio_bytes = await file.read()
    if not audio_bytes:
        raise HTTPException(status_code=400, detail="Audio file is empty.")
    if len(audio_bytes) > _MAX_AUDIO_BYTES:
        raise HTTPException(status_code=400, detail="Audio file exceeds 10 MB limit.")
    try:
        res = await service.transcribe(
            audio_bytes=audio_bytes,
            filename=file.filename or "audio.wav",
            content_type=file.content_type or "audio/wav",
            language_code=language_code,
            mode=mode,
        )
        return {
            "transcript": res.transcript,
            "language_code": res.language_code,
            "model": res.model,
            "provider": res.provider,
        }
    except SarvamError as exc:
        raise HTTPException(status_code=exc.status_code, detail=exc.message) from exc


class DictateResponse(BaseModel):
    text: str
    transcript: str
    corrections_count: int = 0
    language_code: str
    model: str
    provider: str


def _vocabulary_for_context(context_type: str, extra_raw: Optional[str]) -> list[str]:
    base_terms: dict[str, list[str]] = {
        "search": [
            "PM-KISAN",
            "Ayushman Bharat",
            "PM-JAY",
            "DigiLocker",
            "NFSA",
            "ABHA",
            "UDID",
            "scholarship",
            "pension",
            "ration card",
            "income certificate",
            "caste certificate",
            "domicile certificate",
            "housing",
        ],
        "chat": [
            "PM-KISAN",
            "Ayushman Bharat",
            "PM-JAY",
            "DigiLocker",
            "Aadhaar",
            "PAN",
            "Driving Licence",
            "scholarship",
            "eligibility",
            "income certificate",
            "caste certificate",
            "domicile certificate",
            "land record",
        ],
        "profile_name": ["Puducherry", "Tamil Nadu", "West Bengal", "Karnataka", "Kerala", "Maharashtra"],
        "notes": ["DigiLocker", "income certificate", "caste certificate", "land record", "verified", "pending"],
    }
    words = list(base_terms.get((context_type or "search").lower(), base_terms["search"]))
    if (context_type or "").lower() in {"search", "chat"}:
        for s in list_scheme_definitions()[:15]:
            words.append(s.name)
    if extra_raw:
        try:
            parsed = json.loads(extra_raw)
            if isinstance(parsed, list):
                words.extend(str(item) for item in parsed if str(item).strip())
        except Exception:
            words.extend(part.strip() for part in extra_raw.split(",") if part.strip())
    return words


@router.post("/dictate", response_model=DictateResponse, dependencies=[Depends(enforce_rate_limit)])
async def voice_dictate(
    file: UploadFile = File(...),
    language_code: Optional[str] = Form(default="auto"),
    context_type: str = Form(default="search"),
    vocabulary: Optional[str] = Form(default=None),
    _user_id: str = Depends(get_current_user_id),
    service: SarvamService = Depends(get_sarvam_service),
) -> DictateResponse:
    """Smart dictation via Sarvam Dictate (/v2/dictate) for search, forms, profile & chat input."""
    audio_bytes = await file.read(_MAX_AUDIO_BYTES + 1)
    if not audio_bytes:
        raise HTTPException(status_code=400, detail={"error_code": "EMPTY_AUDIO", "message": "No audio uploaded."})
    if len(audio_bytes) > _MAX_AUDIO_BYTES:
        raise HTTPException(status_code=413, detail={"error_code": "AUDIO_TOO_LARGE", "message": "Audio exceeds 10 MB."})
    try:
        res = await service.dictate(
            audio_bytes=audio_bytes,
            filename=file.filename or "dictation.wav",
            content_type=(file.content_type or "audio/wav").split(";")[0].strip() or "audio/wav",
            language_code=language_code,
            vocabulary=_vocabulary_for_context(context_type, vocabulary),
        )
        return DictateResponse(
            text=res.text,
            transcript=res.transcript,
            corrections_count=len(res.corrections),
            language_code=res.language_code,
            model=res.model,
            provider=res.provider,
        )
    except SarvamError as exc:
        raise HTTPException(status_code=exc.status_code, detail={"error_code": exc.error_code, "message": exc.message}) from exc


@router.post("/tts", response_model=TtsResponse, dependencies=[Depends(enforce_rate_limit)])
async def voice_tts(
    payload: TtsRequest,
    _user_id: str = Depends(get_current_user_id),
    service: SarvamService = Depends(get_sarvam_service),
) -> TtsResponse:
    try:
        res = await service.synthesize(
            text=payload.text,
            language_code=payload.language_code,
            speaker=payload.speaker,
            pace=payload.pace,
        )
        return TtsResponse(
            audio_base64=res.audio_base64,
            mime_type=res.mime_type,
            language_code=res.language_code,
            speaker=res.speaker,
            model=res.model,
            provider=res.provider,
        )
    except SarvamError as exc:
        raise HTTPException(status_code=exc.status_code, detail=exc.message) from exc


@router.post("/prism", dependencies=[Depends(enforce_rate_limit)])
async def voice_prism_classify(
    payload: PrismClassifyRequest,
    _user_id: str = Depends(get_current_user_id),
    service: SarvamService = Depends(get_sarvam_service),
) -> dict[str, Any]:
    """Direct Sarvam Prism (`sarvam-prism`) System-1 decision check for caller intent & urgency."""
    res = await service.classify_intent(payload.utterance)
    if res is None:
        raise HTTPException(status_code=503, detail="Sarvam Prism is not configured.")
    return res.to_dict()


@router.post("/turn", response_model=VoiceTurnResponse, dependencies=[Depends(enforce_rate_limit)])
async def voice_turn(
    payload: VoiceTurnRequest,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    service: SarvamService = Depends(get_sarvam_service),
) -> VoiceTurnResponse:
    import time

    grounded_dicts, relevant, matched, eligibility_snapshot, eligibility_hint, doc_status = _resolve_grounding(
        db, user_id, payload
    )
    prism_res = await service.classify_intent(payload.utterance)
    a2ui_payload = build_a2ui_surface(
        surface_id=f"saarthi_{int(time.time() * 1000)}",
        relevant_schemes=relevant,
        matched_scheme=matched,
        user_doc_status_by_type=doc_status,
        eligibility_outcome=eligibility_snapshot.get("outcome") if eligibility_snapshot else None,
        state_name=payload.context.state,
        prism=prism_res,
        mode=payload.interaction_mode,
        utterance=payload.utterance,
    )

    try:
        chat_res = await service.generate_chat_reply(
            utterance=payload.utterance,
            language_code=payload.language_code,
            history=[t.model_dump() for t in payload.history],
            minimal_context=payload.context.model_dump(),
            grounded_schemes=grounded_dicts,
            eligibility_snapshot=eligibility_snapshot,
            prism_intent=prism_res.intent if prism_res else None,
            interaction_mode=payload.interaction_mode,
        )
    except SarvamError as exc:
        raise HTTPException(status_code=exc.status_code, detail=exc.message) from exc

    audio_b64: Optional[str] = None
    audio_mime: Optional[str] = None
    tts_provider: Optional[str] = None
    tts_model: Optional[str] = None
    tts_speaker: Optional[str] = None

    if payload.include_tts_audio and chat_res.reply_text:
        try:
            tts_res = await service.synthesize(
                text=chat_res.reply_text,
                language_code=payload.language_code,
                speaker=payload.tts_speaker,
            )
            audio_b64 = tts_res.audio_base64 or None
            audio_mime = tts_res.mime_type if audio_b64 else None
            tts_provider = tts_res.provider if audio_b64 else None
            tts_model = tts_res.model if audio_b64 else None
            tts_speaker = tts_res.speaker if audio_b64 else None
        except SarvamError:
            audio_b64 = None

    saved_session_id = _persist_turn_messages(
        db=db,
        user_id=user_id,
        session_id=payload.session_id,
        utterance=payload.utterance,
        reply_text=chat_res.reply_text,
        language_code=payload.language_code,
        mode=payload.interaction_mode,
        model_tag=chat_res.model,
        a2ui_payload=a2ui_payload,
        prism_payload=prism_res.to_dict() if prism_res else None,
    )

    return VoiceTurnResponse(
        reply_text=chat_res.reply_text,
        language_code=payload.language_code,
        provider=chat_res.provider,
        model=chat_res.model,
        session_id=saved_session_id,
        matched_scheme_id=matched.scheme_id if matched else None,
        matched_scheme_name=matched.name if matched else None,
        eligibility_hint=eligibility_hint,
        prism=prism_res.to_dict() if prism_res else None,
        a2ui=a2ui_payload,
        audio_base64=audio_b64,
        audio_mime_type=audio_mime,
        tts_provider=tts_provider,
        tts_model=tts_model,
        tts_speaker=tts_speaker,
    )


@router.post("/turn/stream", dependencies=[Depends(enforce_rate_limit)])
async def voice_turn_stream(
    payload: VoiceTurnRequest,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
    service: SarvamService = Depends(get_sarvam_service),
) -> StreamingResponse:
    """SSE stream: prism -> a2ui -> meta -> Token Factory tokens -> Bulbul audio -> done."""
    import time

    grounded_dicts, relevant, matched, eligibility_snapshot, eligibility_hint, doc_status = _resolve_grounding(
        db, user_id, payload
    )

    async def event_gen():
        prism_res = await service.classify_intent(payload.utterance)
        if prism_res is not None:
            yield f"event: prism\ndata: {json.dumps(prism_res.to_dict(), ensure_ascii=False)}\n\n"

        a2ui_payload = build_a2ui_surface(
            surface_id=f"saarthi_{int(time.time() * 1000)}",
            relevant_schemes=relevant,
            matched_scheme=matched,
            user_doc_status_by_type=doc_status,
            eligibility_outcome=eligibility_snapshot.get("outcome") if eligibility_snapshot else None,
            state_name=payload.context.state,
            prism=prism_res,
            mode=payload.interaction_mode,
            utterance=payload.utterance,
        )
        yield f"event: a2ui\ndata: {json.dumps(a2ui_payload, ensure_ascii=False)}\n\n"

        meta = {
            "model": settings.SARVAM_CHAT_MODEL,
            "stt_model": settings.SARVAM_STT_MODEL,
            "tts_model": settings.SARVAM_TTS_MODEL,
            "tts_speaker": payload.tts_speaker or settings.SARVAM_TTS_SPEAKER,
            "prism_model": settings.SARVAM_PRISM_MODEL,
            "provider": "sarvam_token_factory",
            "agent_name": "Saarthi",
            "interaction_mode": payload.interaction_mode,
            "matched_scheme_id": matched.scheme_id if matched else None,
            "matched_scheme_name": matched.name if matched else None,
            "eligibility_hint": eligibility_hint,
        }
        yield f"event: meta\ndata: {json.dumps(meta, ensure_ascii=False)}\n\n"

        full_parts: list[str] = []
        sentence_buf = ""
        chunk_index = 0
        # Sentence/clause delimiters (including Hindi/Indic danda '।')
        hard_breaks = (".", "!", "?", "।", "॥", "\n")
        soft_breaks = (",", ";", ":")

        async def _flush_audio_chunk(chunk_text: str):
            nonlocal chunk_index
            clean = chunk_text.strip()
            if not clean or not payload.include_tts_audio:
                return None
            try:
                tts_res = await service.synthesize(
                    text=clean,
                    language_code=payload.language_code,
                    speaker=payload.tts_speaker,
                )
                if tts_res.audio_base64:
                    idx = chunk_index
                    chunk_index += 1
                    return (
                        "event: audio_chunk\ndata: "
                        + json.dumps(
                            {
                                "index": idx,
                                "text": clean,
                                "audio_base64": tts_res.audio_base64,
                                "mime_type": tts_res.mime_type,
                                "tts_model": tts_res.model,
                                "tts_speaker": tts_res.speaker,
                            },
                            ensure_ascii=False,
                        )
                        + "\n\n"
                    )
            except SarvamError:
                return None
            return None

        try:
            async for token in service.chat.stream_reply(
                utterance=payload.utterance,
                language_code=payload.language_code,
                history=[t.model_dump() for t in payload.history],
                minimal_context=payload.context.model_dump(),
                grounded_schemes=grounded_dicts,
                eligibility_snapshot=eligibility_snapshot,
                prism_intent=prism_res.intent if prism_res else None,
                interaction_mode=payload.interaction_mode,
            ):
                full_parts.append(token)
                sentence_buf += token
                yield f"event: token\ndata: {json.dumps({'delta': token}, ensure_ascii=False)}\n\n"

                # Real-time streaming TTS: flush first short clause fast for low-latency live voice
                if payload.include_tts_audio and payload.interaction_mode == "call":
                    stripped = sentence_buf.rstrip()
                    should_flush = (
                        (len(stripped) >= 12 and stripped.endswith(hard_breaks))
                        or (chunk_index == 0 and len(stripped) >= 22 and stripped.endswith(soft_breaks))
                        or (chunk_index > 0 and len(stripped) >= 42 and stripped.endswith(soft_breaks))
                    )
                    if should_flush:
                        ev = await _flush_audio_chunk(sentence_buf)
                        sentence_buf = ""
                        if ev:
                            yield ev
        except SarvamError as exc:
            yield f"event: error\ndata: {json.dumps({'message': exc.message}, ensure_ascii=False)}\n\n"
            return

        full_text = "".join(full_parts).strip()
        if payload.include_tts_audio and payload.interaction_mode == "call":
            if sentence_buf.strip():
                ev = await _flush_audio_chunk(sentence_buf)
                if ev:
                    yield ev
        elif payload.include_tts_audio and full_text:
            ev = await _flush_audio_chunk(full_text)
            if ev:
                yield ev

        saved_session_id: Optional[str] = None
        if full_text:
            try:
                saved_session_id = _persist_turn_messages(
                    db=db,
                    user_id=user_id,
                    session_id=payload.session_id,
                    utterance=payload.utterance,
                    reply_text=full_text,
                    language_code=payload.language_code,
                    mode=payload.interaction_mode,
                    model_tag=settings.SARVAM_CHAT_MODEL,
                    a2ui_payload=a2ui_payload,
                    prism_payload=prism_res.to_dict() if prism_res else None,
                )
            except Exception:
                saved_session_id = payload.session_id

        yield f"event: done\ndata: {json.dumps({'reply_text': full_text, 'model': settings.SARVAM_CHAT_MODEL, 'audio_chunks': chunk_index, 'session_id': saved_session_id}, ensure_ascii=False)}\n\n"

    return StreamingResponse(
        event_gen(),
        media_type="text/event-stream",
        headers={
            "Cache-Control": "no-cache",
            "Connection": "keep-alive",
            "X-Accel-Buffering": "no",
        },
    )

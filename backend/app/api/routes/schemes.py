"""Localized Central and State/District welfare scheme discovery endpoints."""

from __future__ import annotations

from collections import OrderedDict
import json
from pathlib import Path
import re
from typing import List, Optional

from fastapi import APIRouter, Depends, HTTPException, Query
from pydantic import BaseModel
from sqlalchemy.orm import Session

from app.core.config import get_settings
from app.core.database import get_db
from app.core.security import enforce_rate_limit
from app.integrations.sarvam.exceptions import SarvamError
from app.integrations.sarvam.languages import resolve_language
from app.services.sarvam_service import SarvamService
from app.services.scheme_catalog import get_scheme_definition, list_scheme_definitions

router = APIRouter(prefix="/api/v1/schemes", tags=["Schemes"])


class SchemeSummary(BaseModel):
    scheme_id: str
    name: str
    department: str
    jurisdiction: str
    state_name: Optional[str] = None
    district_names: List[str] = []
    district_scope: Optional[str] = None
    category: str
    benefit_summary: str
    eligibility_summary: str
    required_documents: List[str] = []
    application_url: Optional[str] = None
    last_verified_date: Optional[str] = None


class SchemeDetail(BaseModel):
    scheme_id: str
    name: str
    department: str
    jurisdiction: str
    state_name: Optional[str] = None
    district_name: Optional[str] = None
    category: str
    description: str
    benefits: List[str] = []
    eligibility_conditions: List[str] = []
    required_documents: List[str] = []
    application_procedure: List[str] = []
    official_source_url: Optional[str] = None
    last_verified_date: Optional[str] = None
    freshness_status: str = "VERIFIED"


_STATIC_TR_DIR = Path(__file__).resolve().parents[2] / "static" / "scheme_translations"
_STATIC_TR_CACHE: dict[str, dict[str, str]] = {}


def _load_static_translations(lang_iso: str) -> dict[str, str]:
    iso = (lang_iso or "en").strip().lower()
    if iso == "en":
        return {}
    if iso in _STATIC_TR_CACHE:
        return _STATIC_TR_CACHE[iso]
    bundle_path = _STATIC_TR_DIR / f"{iso}.json"
    data: dict[str, str] = {}
    if bundle_path.is_file():
        try:
            loaded = json.loads(bundle_path.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                data = {str(k): str(v) for k, v in loaded.items() if str(v).strip()}
        except ValueError:
            data = {}
    _STATIC_TR_CACHE[iso] = data
    return data


def _tr_from_static(lang_iso: str, fields: dict[str, object]) -> tuple[dict[str, object], bool]:
    """Translate scheme fields using pre-generated static bundle (zero DB/API cost).
    Returns (translated_fields, all_resolved).
    """
    table = _load_static_translations(lang_iso)
    if not table:
        return fields, False
    out: dict[str, object] = {}
    all_ok = True
    for k, v in fields.items():
        if isinstance(v, str):
            stripped = v.strip()
            if not stripped:
                out[k] = v
            elif stripped in table:
                out[k] = table[stripped]
            else:
                out[k] = v
                all_ok = False
        elif isinstance(v, list):
            new_list: list[str] = []
            for item in v:
                s_item = str(item).strip()
                if s_item in table:
                    new_list.append(table[s_item])
                else:
                    new_list.append(str(item))
                    all_ok = False
            out[k] = new_list
        else:
            out[k] = v
    return out, all_ok


@router.get("", response_model=List[SchemeSummary])
async def list_schemes(
    state: Optional[str] = Query(default=None),
    district: Optional[str] = Query(default=None),
    language: str = Query(default="en"),
    db: Session = Depends(get_db),
) -> List[SchemeSummary]:
    spec = resolve_language(language)
    lang_iso = spec.iso_code
    sarvam: Optional[SarvamService] = None
    results: List[SchemeSummary] = []
    norm_state = (state or "").strip().lower()
    for scheme in list_scheme_definitions():
        if norm_state and scheme.state_name and scheme.state_name.strip().lower() != norm_state:
            continue
        scope_key = (
            f"All districts in {scheme.state_name}"
            if scheme.state_name
            else "All India · Active in your district"
        )
        scope = (
            scope_key
            if scheme.state_name or not district
            else f"All India · Active in {district}"
        )
        raw_fields = {
            "name": scheme.name,
            "department": scheme.department,
            "benefit_summary": scheme.benefit_summary,
            "eligibility_summary": scheme.eligibility_summary,
            "district_scope": scope_key,
            "required_documents": list(scheme.required_documents),
        }
        if lang_iso == "en":
            localized = {**raw_fields, "district_scope": scope}
        else:
            localized, all_hit = _tr_from_static(lang_iso, raw_fields)
            if not all_hit:
                if sarvam is None:
                    sarvam = SarvamService(get_settings(), db)
                static_only_missing = {
                    k: v
                    for k, v in raw_fields.items()
                    if (isinstance(v, str) and localized[k] == v)
                    or (isinstance(v, list) and localized[k] == v)
                }
                if static_only_missing:
                    fallback = await sarvam.translate_scheme_payload(
                        scheme_id=f"{scheme.scheme_id}:summary:v2",
                        language_code=lang_iso,
                        fields=static_only_missing,
                    )
                    localized = {**localized, **fallback}
        results.append(
            SchemeSummary(
                scheme_id=scheme.scheme_id,
                name=str(localized["name"]),
                department=str(localized["department"]),
                jurisdiction=scheme.jurisdiction,
                state_name=scheme.state_name,
                district_names=[district] if district else [],
                district_scope=str(localized["district_scope"]),
                category=scheme.category,
                benefit_summary=str(localized["benefit_summary"]),
                eligibility_summary=str(localized["eligibility_summary"]),
                required_documents=list(localized["required_documents"]),  # type: ignore[arg-type]
                application_url=scheme.application_url,
                last_verified_date=scheme.last_verified_date,
            )
        )
    return results


@router.get("/{scheme_id}", response_model=SchemeDetail)
async def get_scheme_detail(
    scheme_id: str,
    district: Optional[str] = Query(default=None),
    language: str = Query(default="en"),
    db: Session = Depends(get_db),
) -> SchemeDetail:
    scheme = get_scheme_definition(scheme_id)
    if scheme is None:
        raise HTTPException(status_code=404, detail="Scheme not found")
    spec = resolve_language(language)
    lang_iso = spec.iso_code
    base_steps = [
        "Review scheme document requirements and DigiLocker availability.",
        "Connect DigiLocker for supported IDs (Aadhaar, PAN, Driving Licence) or upload remaining certificates manually.",
        "Review unified verification status, readiness, and deterministic eligibility report.",
        f"Complete final application on the official portal ({scheme.application_url}).",
    ]
    raw_fields = {
        "name": scheme.name,
        "department": scheme.department,
        "description": scheme.benefit_summary,
        "benefits": [scheme.benefit_summary],
        "eligibility_conditions": [rule.requirement for rule in scheme.rules],
        "application_procedure": base_steps,
        "required_documents": list(scheme.required_documents),
    }
    if lang_iso == "en":
        localized = raw_fields
    else:
        localized, all_hit = _tr_from_static(lang_iso, raw_fields)
        if not all_hit:
            sarvam = SarvamService(get_settings(), db)
            fallback = await sarvam.translate_scheme_payload(
                scheme_id=f"{scheme.scheme_id}:detail:v2",
                language_code=lang_iso,
                fields=raw_fields,
            )
            localized = {**localized, **fallback}
    return SchemeDetail(
        scheme_id=scheme.scheme_id,
        name=str(localized["name"]),
        department=str(localized["department"]),
        jurisdiction=scheme.jurisdiction,
        state_name=scheme.state_name,
        district_name=district,
        category=scheme.category,
        description=str(localized["description"]),
        benefits=list(localized["benefits"]),  # type: ignore[arg-type]
        eligibility_conditions=list(localized["eligibility_conditions"]),  # type: ignore[arg-type]
        required_documents=list(localized["required_documents"]),  # type: ignore[arg-type]
        application_procedure=list(localized["application_procedure"]),  # type: ignore[arg-type]
        official_source_url=scheme.application_url,
        last_verified_date=scheme.last_verified_date,
        freshness_status="VERIFIED",
    )


class ExplainerCue(BaseModel):
    start_ms: int
    end_ms: int
    text: str


class SchemeExplainerResponse(BaseModel):
    scheme_id: str
    language_code: str
    bcp47_code: str
    script_text: str
    audio_base64: Optional[str] = None
    mime_type: str = "audio/wav"
    duration_estimate_seconds: int = 0
    captions: List[ExplainerCue] = []
    provider: str = "sarvam_content_studio_live"
    model: str = "bulbul:v3"


_EXPLAINER_DIR = Path(__file__).resolve().parents[2] / "static" / "explainers"
_EXPLAINER_CACHE: OrderedDict[tuple[str, str], SchemeExplainerResponse] = OrderedDict()
_EXPLAINER_CACHE_MAX = 40
_SRT_TIME_RE = re.compile(r"(\d{2}):(\d{2}):(\d{2})[,.](\d{3})")


def _srt_ts_to_ms(raw: str) -> int:
    m = _SRT_TIME_RE.search(raw)
    if not m:
        return 0
    h, mn, s, ms = (int(x) for x in m.groups())
    return ((h * 3600 + mn * 60 + s) * 1000) + ms


def _parse_srt(srt_text: str) -> List[ExplainerCue]:
    cues: List[ExplainerCue] = []
    for block in re.split(r"\r?\n\r?\n+", srt_text.strip()):
        lines = [ln.strip() for ln in block.splitlines() if ln.strip()]
        if len(lines) < 2:
            continue
        ts_line = next((ln for ln in lines if "-->" in ln), None)
        if not ts_line:
            continue
        ts_idx = lines.index(ts_line)
        parts = ts_line.split("-->")
        text = " ".join(lines[ts_idx + 1 :]).strip()
        if not text:
            continue
        cues.append(
            ExplainerCue(
                start_ms=_srt_ts_to_ms(parts[0]),
                end_ms=max(_srt_ts_to_ms(parts[0]) + 500, _srt_ts_to_ms(parts[1])),
                text=text,
            )
        )
    return cues


def _estimate_cues(script_text: str) -> tuple[List[ExplainerCue], int]:
    parts = [p.strip() for p in re.split(r"(?<=[.!?।॥])\s+", script_text.strip()) if p.strip()]
    if not parts:
        return [], 0
    words_total = sum(max(1, len(p.split())) for p in parts)
    total_ms = max(4000, int(words_total * 430))
    cursor = 0
    cues: List[ExplainerCue] = []
    for p in parts:
        w = max(1, len(p.split()))
        dur = max(1500, int((w / words_total) * total_ms))
        cues.append(ExplainerCue(start_ms=cursor, end_ms=cursor + dur, text=p))
        cursor += dur
    return cues, max(1, round(cursor / 1000))


@router.get(
    "/{scheme_id}/explainer",
    response_model=SchemeExplainerResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def get_scheme_explainer(
    scheme_id: str,
    language: str = Query(default="en"),
    db: Session = Depends(get_db),
) -> SchemeExplainerResponse:
    """Return a localized spoken scheme brief (Content Studio dubbed asset or live bulbul:v3 fallback)."""
    import base64

    scheme = get_scheme_definition(scheme_id)
    if scheme is None:
        raise HTTPException(status_code=404, detail="Scheme not found")

    spec = resolve_language(language)
    lang_short = spec.iso_code
    cache_key = (scheme_id, lang_short)
    cached = _EXPLAINER_CACHE.get(cache_key)
    if cached is not None:
        _EXPLAINER_CACHE.move_to_end(cache_key)
        return cached

    docs_preview = ", ".join(scheme.required_documents[:3])
    base_script = (
        f"{scheme.name}, offered by {scheme.department}. "
        f"{scheme.benefit_summary} "
        f"Who can apply: {scheme.eligibility_summary} "
        f"Keep these documents ready: {docs_preview}."
    )
    if lang_short == "en":
        script_text = base_script
    else:
        tr_table = _load_static_translations(lang_short)
        t_name = tr_table.get(scheme.name.strip())
        t_dept = tr_table.get(scheme.department.strip())
        t_ben = tr_table.get(scheme.benefit_summary.strip())
        t_elig = tr_table.get(scheme.eligibility_summary.strip())
        t_docs = [tr_table.get(d.strip(), d) for d in scheme.required_documents[:3]]
        if t_name and t_dept and t_ben and t_elig:
            script_text = f"{t_name} ({t_dept}). {t_ben} {t_elig} {', '.join(t_docs)}."
        else:
            localized = await SarvamService(get_settings(), db).translate_scheme_payload(
                scheme_id=f"{scheme.scheme_id}:explainer:v1",
                language_code=lang_short,
                fields={"script": base_script},
            )
            script_text = str(localized.get("script") or base_script).strip()

    # 1. Prefer pre-dubbed Content Studio asset if present on disk
    scheme_dir = _EXPLAINER_DIR / scheme.scheme_id
    for ext, mime in (("mp3", "audio/mpeg"), ("wav", "audio/wav")):
        asset_path = scheme_dir / f"{lang_short}.{ext}"
        if asset_path.is_file():
            audio_b64 = base64.b64encode(asset_path.read_bytes()).decode("ascii")
            srt_path = scheme_dir / f"{lang_short}.srt"
            cues = _parse_srt(srt_path.read_text(encoding="utf-8")) if srt_path.is_file() else []
            if not cues:
                cues, est_s = _estimate_cues(script_text)
            else:
                est_s = max(1, round(cues[-1].end_ms / 1000))
            res = SchemeExplainerResponse(
                scheme_id=scheme.scheme_id,
                language_code=lang_short,
                bcp47_code=spec.bcp47_code,
                script_text=script_text,
                audio_base64=audio_b64,
                mime_type=mime,
                duration_estimate_seconds=est_s,
                captions=cues,
                provider="sarvam_content_studio",
                model="content-studio-dub",
            )
            _EXPLAINER_CACHE[cache_key] = res
            if len(_EXPLAINER_CACHE) > _EXPLAINER_CACHE_MAX:
                _EXPLAINER_CACHE.popitem(last=False)
            return res

    # 2. Fallback to live bulbul:v3 synthesis for all 73 schemes x 23 languages
    cues, est_s = _estimate_cues(script_text)
    audio_b64: Optional[str] = None
    mime_type = "audio/wav"
    model_used = get_settings().SARVAM_TTS_MODEL
    try:
        tts_res = await SarvamService(get_settings(), db).synthesize(
            text=script_text[:490],
            language_code=spec.bcp47_code,
        )
        audio_b64 = tts_res.audio_base64 or None
        mime_type = tts_res.mime_type or "audio/wav"
        model_used = tts_res.model or model_used
    except SarvamError:
        audio_b64 = None

    res = SchemeExplainerResponse(
        scheme_id=scheme.scheme_id,
        language_code=lang_short,
        bcp47_code=spec.bcp47_code,
        script_text=script_text,
        audio_base64=audio_b64,
        mime_type=mime_type,
        duration_estimate_seconds=est_s,
        captions=cues,
        provider="sarvam_content_studio_live",
        model=model_used,
    )
    if audio_b64:
        _EXPLAINER_CACHE[cache_key] = res
        if len(_EXPLAINER_CACHE) > _EXPLAINER_CACHE_MAX:
            _EXPLAINER_CACHE.popitem(last=False)
    return res

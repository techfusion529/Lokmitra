"""Sandbox.co.in DigiLocker session, webhook, consent, and consented document retrieval service."""

from __future__ import annotations

import re
from datetime import datetime, timedelta, timezone
from typing import Any, Optional

from sqlalchemy.orm import Session

from app.core.audit import log_audit_event
from app.core.config import Settings
from app.core.security import verify_sandbox_webhook_signature
from app.integrations.sandbox_digilocker.capabilities import (
    get_sandbox_doc_type,
    normalize_document_type,
)
from app.integrations.sandbox_digilocker.client import SandboxDigiLockerClient
from app.integrations.sandbox_digilocker.exceptions import (
    ConsentRequiredError,
    DocumentNotFoundError,
    InvalidWebhookSignatureError,
    OwnershipViolationError,
    SandboxUpstreamError,
    SessionNotFoundError,
)
from app.integrations.sandbox_digilocker.schemas import (
    CreateDigiLockerSessionRequest,
    DigiLockerSessionResponse,
    RetrieveDigiLockerDocumentsResponse,
    SdkInitPayload,
    UserDocumentResponse,
)
from app.models.digilocker_session import DigiLockerSession
from app.models.document_consent import DocumentConsent
from app.models.user_document import UserDocument
from app.repositories.hybrid_document_repository import (
    ConsentRepository,
    DigiLockerSessionRepository,
    UserDocumentRepository,
)
from app.services.document_processor import DefaultDocumentProcessor


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


_ALLOWED_REDIRECT_PREFIXES = (
    "lokmitra://",
    "https://lokmitra-app-20261221.web.app",
    "https://lokmitra-app-20261221.firebaseapp.com",
    "http://localhost:5173",
)


def _validate_redirect_url(requested: Optional[str], default_url: str) -> str:
    candidate = (requested or "").strip()
    if not candidate:
        return default_url
    if any(candidate.startswith(prefix) for prefix in _ALLOWED_REDIRECT_PREFIXES):
        return candidate
    return default_url


def _mask_aadhaar_digits(val: str) -> str:
    digits = re.sub(r"\D", "", str(val))
    if len(digits) >= 4:
        return f"XXXX-XXXX-{digits[-4:]}"
    return "XXXX-XXXX-XXXX"


class DigiLockerService:
    """Handles Sandbox.co.in DigiLocker lifecycle cleanly without leaking credentials."""

    def __init__(
        self,
        db: Session,
        settings: Settings,
        sandbox_client: Optional[SandboxDigiLockerClient] = None,
    ) -> None:
        self._db = db
        self._settings = settings
        self._client = sandbox_client or SandboxDigiLockerClient(settings)
        self._processor = DefaultDocumentProcessor(settings)
        self._sessions = DigiLockerSessionRepository(db)
        self._docs = UserDocumentRepository(db)
        self._consents = ConsentRepository(db)

    def _to_session_response(
        self,
        session: DigiLockerSession,
        unsupported: Optional[list[str]] = None,
    ) -> DigiLockerSessionResponse:
        sdk = SdkInitPayload.model_validate(session.sdk_init_payload or {"session_id": session.sandbox_session_id})
        return DigiLockerSessionResponse(
            id=session.id,
            sandbox_session_id=session.sandbox_session_id,
            scheme_id=session.scheme_id,
            status=session.status,
            requested_doc_types=list(session.requested_doc_types or []),
            unsupported_doc_types=list(unsupported or []),
            consented_doc_types=list(session.consented_doc_types or []),
            retrieved_doc_types=list(session.retrieved_doc_types or []),
            sdk_init=sdk,
            error_code=session.error_code,
            error_message=session.error_message,
            created_at=session.created_at,
            completed_at=session.completed_at,
            expires_at=session.expires_at,
        )

    async def create_session(
        self,
        user_id: str,
        payload: CreateDigiLockerSessionRequest,
    ) -> DigiLockerSessionResponse:
        if not payload.consent_given:
            raise ConsentRequiredError("Explicit user consent is required to connect DigiLocker.")

        supported: list[str] = []
        unsupported: list[str] = []
        sandbox_doc_types: list[str] = []
        for raw in payload.doc_types:
            canonical = normalize_document_type(raw)
            mapped = get_sandbox_doc_type(canonical, self._settings)
            if mapped:
                if canonical not in supported:
                    supported.append(canonical)
                    sandbox_doc_types.append(mapped)
            elif canonical not in unsupported:
                unsupported.append(canonical)

        if not sandbox_doc_types:
            sandbox_doc_types = ["aadhaar"]
            supported = ["aadhaar"]

        redirect_url = _validate_redirect_url(payload.redirect_url, self._settings.SANDBOX_REDIRECT_URL)
        upstream = await self._client.create_session(
            doc_types=sandbox_doc_types,
            flow=payload.flow,
            redirect_url=redirect_url,
        )
        sandbox_id = str(upstream.get("session_id") or upstream.get("id") or "")
        if not sandbox_id:
            raise SandboxUpstreamError("Sandbox DigiLocker did not return a session ID.")

        # Never leak API secret or webhook secret into sdk_init_payload
        init_payload = {
            "session_id": sandbox_id,
            "api_key": self._settings.SANDBOX_API_KEY,
            "environment": self._settings.SANDBOX_ENVIRONMENT,
            "flow": payload.flow,
            "doc_types": sandbox_doc_types,
            "redirect_url": redirect_url,
            "hosted_url": upstream.get("authorization_url") or upstream.get("url") or upstream.get("hosted_url"),
        }

        self._consents.create(
            DocumentConsent(
                citizen_id=user_id,
                scheme_id=payload.scheme_id,
                document_types=supported,
                purpose=payload.purpose,
                consent_given=True,
                file_retention_consented=False,
            )
        )
        session = self._sessions.create(
            DigiLockerSession(
                user_id=user_id,
                scheme_id=payload.scheme_id,
                sandbox_session_id=sandbox_id,
                flow=payload.flow,
                requested_doc_types=supported,
                consented_doc_types=[],
                retrieved_doc_types=[],
                status="created",
                sdk_init_payload=init_payload,
                redirect_url=redirect_url,
                expires_at=_utcnow() + timedelta(minutes=self._settings.SANDBOX_SESSION_TTL_MINUTES),
            )
        )
        log_audit_event("sandbox_digilocker.create_session", user_id, "created", request_id=session.id)
        return self._to_session_response(session, unsupported=unsupported)

    def get_latest_session(self, user_id: str) -> Optional[DigiLockerSessionResponse]:
        session = self._sessions.get_latest_succeeded_for_user(user_id) or self._sessions.get_latest_for_user(user_id)
        if session is None:
            return None
        return self._to_session_response(session)

    async def get_session_status(self, user_id: str, session_id: str) -> DigiLockerSessionResponse:
        session = self._sessions.get_by_any_id(session_id)
        if session is None:
            raise SessionNotFoundError()
        if session.user_id != user_id:
            raise OwnershipViolationError()

        if session.status in {"created", "pending"}:
            upstream = await self._client.get_session_status(session.sandbox_session_id)
            raw_status = str(upstream.get("status") or "").lower()
            if raw_status in {"succeeded", "success", "authenticated", "completed"}:
                session.status = "succeeded"
                session.completed_at = session.completed_at or _utcnow()
            elif raw_status in {"failed", "error", "cancelled", "declined", "revoked", "expired"}:
                session.status = raw_status if raw_status in {"failed", "expired"} else "failed"
            consented_raw = (
                upstream.get("documents_consented")
                or upstream.get("consented_doc_types")
                or upstream.get("doc_types")
                or []
            )
            if isinstance(consented_raw, list) and consented_raw:
                norm_consented: set[str] = set()
                for item in consented_raw:
                    if isinstance(item, str):
                        norm_consented.add(normalize_document_type(item))
                    elif isinstance(item, dict):
                        dt = item.get("doc_type") or item.get("type") or item.get("document_type")
                        if dt:
                            norm_consented.add(normalize_document_type(str(dt)))
                if norm_consented:
                    session.consented_doc_types = sorted(norm_consented)
            self._sessions.update(session)

        return self._to_session_response(session)

    def handle_webhook(self, raw_body: bytes, signature: Optional[str], payload: dict[str, Any]) -> dict[str, Any]:
        if not verify_sandbox_webhook_signature(raw_body, signature, self._settings.SANDBOX_WEBHOOK_SECRET):
            raise InvalidWebhookSignatureError()

        event_id = str(payload.get("event_id") or payload.get("id") or "")
        sandbox_id = str(payload.get("session_id") or payload.get("data", {}).get("session_id") or "")
        session = self._sessions.get_by_sandbox_session_id(sandbox_id)
        if session is None:
            return {"processed": False, "reason": "unknown_session"}

        if event_id and session.last_webhook_event_id == event_id:
            return {"processed": True, "idempotent_duplicate": True, "status": session.status}

        event_type = str(payload.get("event") or payload.get("status") or "").lower()
        if any(tok in event_type for tok in ("succeeded", "authenticated", "completed")):
            session.status = "succeeded"
            session.completed_at = session.completed_at or _utcnow()
        elif any(tok in event_type for tok in ("failed", "revoked", "expired")):
            session.status = "failed"

        consented = payload.get("data", {}).get("doc_types") or payload.get("doc_types") or []
        if isinstance(consented, list) and consented:
            session.consented_doc_types = sorted({normalize_document_type(str(c)) for c in consented})

        session.last_webhook_event_id = event_id or session.last_webhook_event_id
        session.webhook_processed_at = _utcnow()
        self._sessions.update(session)
        return {"processed": True, "status": session.status}

    async def retrieve_documents(
        self,
        user_id: str,
        session_id: str,
        requested_types: Optional[list[str]] = None,
    ) -> RetrieveDigiLockerDocumentsResponse:
        session = self._sessions.get_by_any_id(session_id)
        if session is None:
            raise SessionNotFoundError()
        if session.user_id != user_id:
            raise OwnershipViolationError()

        consented = set(session.consented_doc_types or session.requested_doc_types or [])
        targets = (
            [normalize_document_type(t) for t in requested_types]
            if requested_types
            else list(session.consented_doc_types or session.requested_doc_types or [])
        )

        retrieved: list[UserDocumentResponse] = []
        skipped_dup: list[str] = []
        skipped_invalid: list[str] = []

        for doc_type in targets:
            sandbox_dt = get_sandbox_doc_type(doc_type, self._settings)
            if not sandbox_dt or doc_type not in consented:
                skipped_invalid.append(doc_type)
                continue
            existing = self._docs.find_by_session_and_type(user_id, session.sandbox_session_id, doc_type)
            if existing is not None and existing.extracted_data:
                skipped_dup.append(doc_type)
                continue

            raw = await self._client.retrieve_document(session.sandbox_session_id, sandbox_dt)
            extracted = await self._extract_from_digilocker_payload(raw, doc_type)
            mime_type = extracted.pop("_mime_type", "application/json")
            issuer = str((raw or {}).get("issuer") or "DigiLocker Issuer") if isinstance(raw, dict) else "DigiLocker Issuer"

            if existing is not None:
                existing.mime_type = mime_type
                existing.extracted_data = extracted
                existing.status = "verified" if extracted else "manual_review"
                existing.verification_status = "authenticity_verified" if extracted else "received"
                if extracted:
                    existing.verified_at = _utcnow()
                updated = self._docs.update(existing)
                if doc_type == "aadhaar" and extracted:
                    from app.services.profile_service import sync_from_aadhaar_data
                    sync_from_aadhaar_data(self._db, user_id, extracted)
                retrieved.append(UserDocumentResponse.model_validate(updated))
                continue

            now = _utcnow()
            # Keep only the latest DigiLocker copy per (user_id, document_type) so reconnecting
            # DigiLocker replaces stale copies instead of creating duplicate cards.
            for prev in self._docs.list_for_user(user_id, document_type=doc_type):
                if prev.source == "digilocker" and prev.deleted_at is None:
                    self._docs.soft_delete(prev)
            doc = self._docs.create(
                UserDocument(
                    user_id=user_id,
                    scheme_id=session.scheme_id,
                    document_type=doc_type,
                    source="digilocker",
                    mime_type=mime_type,
                    digilocker_session_id=session.sandbox_session_id,
                    digilocker_document_reference=f"{session.sandbox_session_id}:{sandbox_dt}",
                    issuer_name=issuer,
                    status="verified" if extracted else "manual_review",
                    verification_status="authenticity_verified" if extracted else "received",
                    extracted_data=extracted,
                    retrieved_at=now,
                    verified_at=now if extracted else None,
                )
            )
            if doc_type == "aadhaar" and extracted:
                from app.services.profile_service import sync_from_aadhaar_data
                sync_from_aadhaar_data(self._db, user_id, extracted)
            session.retrieved_doc_types = sorted({*(session.retrieved_doc_types or []), doc_type})
            self._sessions.update(session)
            retrieved.append(UserDocumentResponse.model_validate(doc))

        return RetrieveDigiLockerDocumentsResponse(
            session_id=session.id,
            sandbox_session_id=session.sandbox_session_id,
            retrieved=retrieved,
            skipped_already_retrieved=skipped_dup,
            skipped_unconsented_or_unsupported=skipped_invalid,
        )

    async def _extract_from_digilocker_payload(self, raw_doc: Any, doc_type: str) -> dict[str, Any]:
        """Download Sandbox `files[].url` (SSRF-guarded) and merge XML/PDF/JSON fields cleanly."""
        if not isinstance(raw_doc, dict):
            return {}

        files = raw_doc.get("files")
        if isinstance(files, list) and files:
            import httpx
            from app.core.security import validate_safe_download_url

            downloaded: list[tuple[str, str, bytes]] = []
            for entry in files:
                if not isinstance(entry, dict):
                    continue
                file_url = str(entry.get("url") or "").strip()
                if not file_url:
                    continue
                try:
                    safe_url = validate_safe_download_url(
                        file_url,
                        allowed_hosts=self._settings.allowed_download_host_list,
                        require_https=True,
                    )
                    async with httpx.AsyncClient(timeout=self._settings.SANDBOX_TIMEOUT_SECONDS) as client:
                        resp = await client.get(safe_url)
                        if resp.status_code == 200 and resp.content:
                            ctype = resp.headers.get("content-type", "application/octet-stream").split(";")[0]
                            downloaded.append((str(entry.get("name") or doc_type), ctype, resp.content))
                except Exception:
                    continue

            if downloaded:
                downloaded.sort(
                    key=lambda item: (
                        0 if ("xml" in item[1].lower() or item[0].lower().endswith(".xml"))
                        else 1 if ("json" in item[1].lower() or item[0].lower().endswith(".json"))
                        else 2
                    )
                )
                primary_name, primary_ctype, primary_bytes = downloaded[0]
                primary_res = await self._processor.process_bytes(
                    data=primary_bytes,
                    filename=primary_name,
                    declared_content_type=primary_ctype,
                    expected_document_type=doc_type,
                    source_reference="digilocker",
                )
                merged = dict(primary_res.extracted_data)
                for sec_name, sec_ctype, sec_bytes in downloaded[1:]:
                    try:
                        sec_res = await self._processor.process_bytes(
                            data=sec_bytes,
                            filename=sec_name,
                            declared_content_type=sec_ctype,
                            expected_document_type=doc_type,
                            source_reference="digilocker",
                        )
                        for k, v in sec_res.extracted_data.items():
                            if v not in (None, "") and merged.get(k) in (None, ""):
                                merged[k] = v
                    except Exception:
                        continue
                if "aadhaar" in doc_type and merged.get("aadhaar_masked"):
                    merged.setdefault("masked_aadhaar", merged["aadhaar_masked"])
                merged["_mime_type"] = primary_res.detected_mime_type
                return merged

        extracted: dict[str, Any] = {}
        for key in ("name", "holder_name", "dob", "date_of_birth", "gender", "state", "pan_number", "pan", "dl_number", "issued_at", "expiry_date", "valid_upto", "certificate_number"):
            if raw_doc.get(key):
                out_key = (
                    "holder_name" if key == "name"
                    else "domicile_state" if key == "state"
                    else "pan_number" if key == "pan"
                    else "expiry_date" if key == "valid_upto"
                    else key
                )
                extracted[out_key] = str(raw_doc[key]).strip()
        if raw_doc.get("uid") or raw_doc.get("aadhaar"):
            extracted["masked_aadhaar"] = _mask_aadhaar_digits(raw_doc.get("uid") or raw_doc.get("aadhaar"))
        return extracted

    def list_documents(self, user_id: str, scheme_id: Optional[str] = None) -> list[UserDocumentResponse]:
        return [
            UserDocumentResponse.model_validate(d)
            for d in self._docs.list_for_user(user_id, scheme_id=scheme_id)
        ]

    def delete_document(self, user_id: str, document_id: str) -> None:
        doc = self._docs.get_by_id(document_id)
        if doc is None:
            raise DocumentNotFoundError()
        if doc.user_id != user_id:
            raise OwnershipViolationError()
        self._docs.soft_delete(doc)

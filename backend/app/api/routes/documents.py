"""FastAPI routes for Sandbox.co.in DigiLocker SDK sessions, manual uploads, and user documents."""

from __future__ import annotations

import json
import logging
from functools import lru_cache
from typing import Optional

from fastapi import APIRouter, Depends, File, Form, Header, HTTPException, Query, Request, UploadFile, status
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.core.security import enforce_rate_limit, get_current_user_id
from app.integrations.sandbox_digilocker.client import SandboxDigiLockerClient
from app.integrations.sandbox_digilocker.exceptions import HybridDocumentError
from app.integrations.sandbox_digilocker.schemas import (
    CreateDigiLockerSessionRequest,
    DigiLockerSessionResponse,
    EligibilityReportResponse,
    RetrieveDigiLockerDocumentsRequest,
    RetrieveDigiLockerDocumentsResponse,
    SchemeDocumentChecklistResponse,
    SchemeDocumentReadinessResponse,
    UserDocumentResponse,
)
from app.repositories.hybrid_document_repository import UserDocumentRepository
from app.services.digilocker_service import DigiLockerService
from app.services.document_readiness import SchemeReadinessService
from app.services.document_upload_service import ManualDocumentService
from app.services.eligibility_service import DeterministicEligibilityService

router = APIRouter(tags=["DigiLocker & Documents"])
logger = logging.getLogger("lokmitra.documents")


@lru_cache(maxsize=1)
def _shared_sandbox_client() -> SandboxDigiLockerClient:
    return SandboxDigiLockerClient(settings=get_settings())


def get_digilocker_service(
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> DigiLockerService:
    return DigiLockerService(
        db=db,
        settings=settings,
        sandbox_client=_shared_sandbox_client(),
    )


def get_manual_document_service(
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> ManualDocumentService:
    return ManualDocumentService(db=db, settings=settings)


def _to_http_exception(exc: HybridDocumentError) -> HTTPException:
    logger.warning(
        "Document endpoint error status=%s code=%s message=%s",
        exc.status_code,
        exc.error_code,
        exc.message,
    )
    return HTTPException(
        status_code=exc.status_code,
        detail={"error_code": exc.error_code, "message": exc.message},
    )


@router.post(
    "/api/v1/documents/digilocker/session",
    response_model=DigiLockerSessionResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def create_digilocker_session(
    payload: CreateDigiLockerSessionRequest,
    user_id: str = Depends(get_current_user_id),
    service: DigiLockerService = Depends(get_digilocker_service),
):
    try:
        return await service.create_session(user_id=user_id, payload=payload)
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.get(
    "/api/v1/documents/digilocker/session/latest",
    response_model=Optional[DigiLockerSessionResponse],
    dependencies=[Depends(enforce_rate_limit)],
)
def get_latest_digilocker_session(
    user_id: str = Depends(get_current_user_id),
    service: DigiLockerService = Depends(get_digilocker_service),
):
    return service.get_latest_session(user_id=user_id)


@router.get(
    "/api/v1/documents/digilocker/session/{session_id}",
    response_model=DigiLockerSessionResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def get_digilocker_session_status(
    session_id: str,
    user_id: str = Depends(get_current_user_id),
    service: DigiLockerService = Depends(get_digilocker_service),
):
    try:
        return await service.get_session_status(user_id=user_id, session_id=session_id)
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.post("/api/v1/documents/digilocker/webhook")
async def digilocker_webhook(
    request: Request,
    x_sandbox_signature: Optional[str] = Header(default=None),
    service: DigiLockerService = Depends(get_digilocker_service),
):
    raw_body = await request.body()
    try:
        payload = json.loads(raw_body.decode("utf-8")) if raw_body else {}
    except ValueError as exc:
        raise HTTPException(status_code=status.HTTP_400_BAD_REQUEST, detail="Invalid JSON webhook body.") from exc
    try:
        return service.handle_webhook(raw_body=raw_body, signature=x_sandbox_signature, payload=payload)
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.post(
    "/api/v1/documents/digilocker/session/{session_id}/retrieve",
    response_model=RetrieveDigiLockerDocumentsResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def retrieve_digilocker_documents(
    session_id: str,
    payload: RetrieveDigiLockerDocumentsRequest,
    user_id: str = Depends(get_current_user_id),
    service: DigiLockerService = Depends(get_digilocker_service),
):
    try:
        return await service.retrieve_documents(
            user_id=user_id,
            session_id=session_id,
            requested_types=payload.doc_types,
        )
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.post(
    "/api/v1/documents/upload",
    response_model=UserDocumentResponse,
    status_code=status.HTTP_201_CREATED,
    dependencies=[Depends(enforce_rate_limit)],
)
async def upload_manual_document(
    document_type: str = Form(...),
    scheme_id: Optional[str] = Form(default=None),
    file: UploadFile = File(...),
    user_id: str = Depends(get_current_user_id),
    service: ManualDocumentService = Depends(get_manual_document_service),
):
    data = await file.read()
    try:
        return await service.upload_document(
            user_id=user_id,
            document_type=document_type,
            filename=file.filename or "document",
            content_type=file.content_type or "application/octet-stream",
            data=data,
            scheme_id=scheme_id,
        )
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.post(
    "/api/v1/documents/{document_id}/reupload",
    response_model=UserDocumentResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def reupload_manual_document(
    document_id: str,
    file: UploadFile = File(...),
    user_id: str = Depends(get_current_user_id),
    service: ManualDocumentService = Depends(get_manual_document_service),
):
    data = await file.read()
    try:
        return await service.reupload_document(
            user_id=user_id,
            document_id=document_id,
            filename=file.filename or "document",
            content_type=file.content_type or "application/octet-stream",
            data=data,
        )
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.get(
    "/api/v1/documents",
    response_model=list[UserDocumentResponse],
    dependencies=[Depends(enforce_rate_limit)],
)
def list_documents(
    scheme_id: Optional[str] = Query(default=None),
    user_id: str = Depends(get_current_user_id),
    service: DigiLockerService = Depends(get_digilocker_service),
):
    return service.list_documents(user_id=user_id, scheme_id=scheme_id)


@router.get(
    "/api/v1/documents/{document_id}",
    response_model=UserDocumentResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
def get_document(
    document_id: str,
    user_id: str = Depends(get_current_user_id),
    service: ManualDocumentService = Depends(get_manual_document_service),
):
    try:
        return service.get_document(user_id=user_id, document_id=document_id)
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.delete(
    "/api/v1/documents/{document_id}",
    dependencies=[Depends(enforce_rate_limit)],
)
def delete_document(
    document_id: str,
    user_id: str = Depends(get_current_user_id),
    service: ManualDocumentService = Depends(get_manual_document_service),
):
    try:
        service.delete_document(user_id=user_id, document_id=document_id)
        return {"deleted": True, "document_id": document_id}
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc


@router.get(
    "/api/v1/schemes/{scheme_id}/document-checklist",
    response_model=SchemeDocumentChecklistResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def get_scheme_document_checklist(
    scheme_id: str,
    language: str = Query(default="en"),
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
):
    docs = UserDocumentRepository(db).list_for_user(user_id, scheme_id=scheme_id)
    try:
        resp = SchemeReadinessService(settings).build_checklist(scheme_id, docs)
    except KeyError as exc:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Scheme not found: {scheme_id}") from exc
    if language.strip().lower() not in {"", "en", "en-in"}:
        from app.services.sarvam_service import SarvamService
        sarvam = SarvamService(settings, db)
        loc = await sarvam.translate_scheme_payload(
            scheme_id=f"{scheme_id}:checklist:v1",
            language_code=language,
            fields={
                "scheme_name": resp.scheme_name,
                "display_names": [i.display_name for i in resp.items],
                "descriptions": [i.description for i in resp.items],
            },
        )
        resp.scheme_name = loc.get("scheme_name", resp.scheme_name)
        names = loc.get("display_names") or []
        descs = loc.get("descriptions") or []
        for idx, item in enumerate(resp.items):
            if idx < len(names) and names[idx]:
                item.display_name = names[idx]
            if idx < len(descs) and descs[idx]:
                item.description = descs[idx]
    return resp


@router.get(
    "/api/v1/schemes/{scheme_id}/document-readiness",
    response_model=SchemeDocumentReadinessResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def get_scheme_document_readiness(
    scheme_id: str,
    language: str = Query(default="en"),
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
):
    docs = UserDocumentRepository(db).list_for_user(user_id, scheme_id=scheme_id)
    try:
        resp = SchemeReadinessService(settings).evaluate_readiness(scheme_id, docs)
    except KeyError as exc:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Scheme not found: {scheme_id}") from exc
    if language.strip().lower() not in {"", "en", "en-in"}:
        from app.services.sarvam_service import SarvamService
        sarvam = SarvamService(settings, db)
        loc = await sarvam.translate_scheme_payload(
            scheme_id=f"{scheme_id}:readiness:v1",
            language_code=language,
            fields={
                "display_names": [i.display_name for i in resp.items],
            },
        )
        names = loc.get("display_names") or []
        for idx, item in enumerate(resp.items):
            if idx < len(names) and names[idx]:
                item.display_name = names[idx]
    return resp


@router.get(
    "/api/v1/schemes/{scheme_id}/eligibility-report",
    response_model=EligibilityReportResponse,
    dependencies=[Depends(enforce_rate_limit)],
)
async def get_scheme_eligibility_report(
    scheme_id: str,
    language: str = Query(default="en"),
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
):
    docs = UserDocumentRepository(db).list_for_user(user_id, scheme_id=scheme_id)
    try:
        resp = DeterministicEligibilityService().evaluate(scheme_id, docs)
    except KeyError as exc:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail=f"Scheme not found: {scheme_id}") from exc
    if language.strip().lower() not in {"", "en", "en-in"}:
        import hashlib
        from app.services.sarvam_service import SarvamService
        sarvam = SarvamService(settings, db)
        raw_sig = "|".join([*(c.explanation for c in resp.criteria), *resp.contradictions]).encode("utf-8")
        cache_key = f"{scheme_id}:elig:{hashlib.sha1(raw_sig).hexdigest()[:12]}"
        loc = await sarvam.translate_scheme_payload(
            scheme_id=cache_key,
            language_code=language,
            fields={
                "scheme_name": resp.scheme_name,
                "requirements": [c.requirement for c in resp.criteria],
                "explanations": [c.explanation for c in resp.criteria],
                "contradictions": list(resp.contradictions),
            },
        )
        resp.scheme_name = loc.get("scheme_name", resp.scheme_name)
        reqs = loc.get("requirements") or []
        exps = loc.get("explanations") or []
        for idx, crit in enumerate(resp.criteria):
            if idx < len(reqs) and reqs[idx]:
                crit.requirement = reqs[idx]
            if idx < len(exps) and exps[idx]:
                crit.explanation = exps[idx]
        if loc.get("contradictions"):
            resp.contradictions = list(loc["contradictions"])
    return resp

"""FastAPI routes for Sandbox.co.in DigiLocker SDK sessions, webhooks, and retrieved documents."""

from __future__ import annotations

import json
import logging
from functools import lru_cache
from typing import Optional

from fastapi import APIRouter, Depends, Header, HTTPException, Query, Request, status
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.core.security import enforce_rate_limit, get_current_user_id
from app.integrations.sandbox_digilocker.client import SandboxDigiLockerClient
from app.integrations.sandbox_digilocker.exceptions import HybridDocumentError
from app.integrations.sandbox_digilocker.schemas import (
    CreateDigiLockerSessionRequest,
    DigiLockerSessionResponse,
    RetrieveDigiLockerDocumentsRequest,
    RetrieveDigiLockerDocumentsResponse,
    UserDocumentResponse,
)
from app.services.digilocker_service import DigiLockerService

router = APIRouter(tags=["DigiLocker"])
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


@router.delete(
    "/api/v1/documents/{document_id}",
    dependencies=[Depends(enforce_rate_limit)],
)
def delete_document(
    document_id: str,
    user_id: str = Depends(get_current_user_id),
    service: DigiLockerService = Depends(get_digilocker_service),
):
    try:
        service.delete_document(user_id=user_id, document_id=document_id)
        return {"deleted": True, "document_id": document_id}
    except HybridDocumentError as exc:
        raise _to_http_exception(exc) from exc

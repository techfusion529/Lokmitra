"""Persistent Benefit Applications CRUD routes (resume, never duplicate)."""

from __future__ import annotations

import secrets
from datetime import datetime, timezone
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException, Query, Response, status
from pydantic import BaseModel, Field
from sqlalchemy import desc, select
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.core.security import enforce_rate_limit, get_current_user_id
from app.models.benefit_application import BenefitApplication
from app.repositories.hybrid_document_repository import UserDocumentRepository
from app.services.document_readiness import SchemeReadinessService
from app.services.sarvam_service import SarvamService
from app.services.scheme_catalog import get_scheme_definition

router = APIRouter(prefix="/api/v1/applications", tags=["Benefit Applications"])

VALID_STATUS_TRANSITIONS = {"draft", "in_progress", "submitted", "withdrawn"}


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _generate_reference_number() -> str:
    stamp = _utcnow().strftime("%Y%m%d")
    code = secrets.token_hex(3).upper()
    return f"LM-{stamp}-{code}"


class StartApplicationRequest(BaseModel):
    scheme_id: str = Field(..., min_length=1, max_length=128)
    notes: Optional[str] = Field(default=None, max_length=1000)


class UpdateApplicationRequest(BaseModel):
    status: Optional[str] = Field(default=None, max_length=32)
    notes: Optional[str] = Field(default=None, max_length=1000)


class ApplicationReadinessSummary(BaseModel):
    required_documents: int = 0
    verified_documents: int = 0
    is_ready_for_application: bool = False
    missing_documents: list[str] = Field(default_factory=list)


class BenefitApplicationDto(BaseModel):
    id: str
    scheme_id: str
    scheme_name: str
    status: str
    reference_number: Optional[str] = None
    notes: Optional[str] = None
    submitted_at: Optional[str] = None
    created_at: str
    updated_at: str
    resumed: bool = False
    readiness: ApplicationReadinessSummary = Field(default_factory=ApplicationReadinessSummary)


def _serialize(
    app_row: BenefitApplication,
    readiness_service: SchemeReadinessService,
    user_docs: list,
    resumed: bool = False,
    localized_name: Optional[str] = None,
) -> BenefitApplicationDto:
    try:
        r = readiness_service.evaluate_readiness(app_row.scheme_id, user_docs)
        summary = ApplicationReadinessSummary(
            required_documents=r.required_documents,
            verified_documents=r.verified_documents,
            is_ready_for_application=r.is_ready_for_application,
            missing_documents=list(r.missing_documents),
        )
    except KeyError:
        summary = ApplicationReadinessSummary()

    return BenefitApplicationDto(
        id=app_row.id,
        scheme_id=app_row.scheme_id,
        scheme_name=localized_name or app_row.scheme_name,
        status=app_row.status,
        reference_number=app_row.reference_number,
        notes=app_row.notes,
        submitted_at=app_row.submitted_at.isoformat() if app_row.submitted_at else None,
        created_at=app_row.created_at.isoformat(),
        updated_at=app_row.updated_at.isoformat(),
        resumed=resumed,
        readiness=summary,
    )


async def _localize_scheme_names(
    rows: list[BenefitApplication],
    language: str,
    sarvam: SarvamService,
) -> dict[str, str]:
    lang = (language or "en").strip().lower()
    if lang == "en" or not rows or not sarvam.is_configured:
        return {}
    strings = {f"app_scheme_{row.scheme_id}": row.scheme_name for row in rows}
    try:
        translated = await sarvam.translate_ui_strings(language_code=lang, strings=strings)
        return {
            row.scheme_id: translated.get(f"app_scheme_{row.scheme_id}", row.scheme_name)
            for row in rows
        }
    except Exception:
        return {}


@router.get("", response_model=list[BenefitApplicationDto])
async def list_applications(
    language: str = Query(default="en", max_length=16),
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> list[BenefitApplicationDto]:
    rows = db.execute(
        select(BenefitApplication)
        .where(BenefitApplication.user_id == user_id)
        .order_by(desc(BenefitApplication.updated_at))
    ).scalars().all()
    user_docs = UserDocumentRepository(db).list_for_user(user_id=user_id)
    readiness_service = SchemeReadinessService(settings)
    localized = await _localize_scheme_names(rows, language, SarvamService(settings, db))
    return [
        _serialize(row, readiness_service, user_docs, localized_name=localized.get(row.scheme_id))
        for row in rows
    ]


@router.post(
    "",
    response_model=BenefitApplicationDto,
    dependencies=[Depends(enforce_rate_limit)],
)
async def start_or_resume_application(
    payload: StartApplicationRequest,
    response: Response,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> BenefitApplicationDto:
    scheme_id = payload.scheme_id.strip()
    scheme = get_scheme_definition(scheme_id)
    if scheme is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail={"error_code": "SCHEME_NOT_FOUND", "message": f"Unknown scheme: {scheme_id}"},
        )

    existing = db.execute(
        select(BenefitApplication).where(
            BenefitApplication.user_id == user_id,
            BenefitApplication.scheme_id == scheme_id,
        )
    ).scalar_one_or_none()

    user_docs = UserDocumentRepository(db).list_for_user(user_id=user_id)
    readiness_service = SchemeReadinessService(settings)

    if existing is not None:
        changed = False
        if existing.status == "withdrawn":
            existing.status = "draft"
            existing.submitted_at = None
            changed = True
        if payload.notes is not None:
            existing.notes = payload.notes.strip() or None
            changed = True
        if changed:
            existing.updated_at = _utcnow()
            db.commit()
            db.refresh(existing)
        response.status_code = status.HTTP_200_OK
        return _serialize(existing, readiness_service, user_docs, resumed=True)

    now = _utcnow()
    row = BenefitApplication(
        user_id=user_id,
        scheme_id=scheme.scheme_id,
        scheme_name=scheme.name,
        status="draft",
        notes=(payload.notes.strip() or None) if payload.notes else None,
        created_at=now,
        updated_at=now,
    )
    db.add(row)
    db.commit()
    db.refresh(row)
    response.status_code = status.HTTP_201_CREATED
    return _serialize(row, readiness_service, user_docs, resumed=False)


def _get_owned_application(db: Session, application_id: str, user_id: str) -> BenefitApplication:
    row = db.get(BenefitApplication, application_id)
    if row is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail={"error_code": "APPLICATION_NOT_FOUND", "message": "Application not found."},
        )
    if row.user_id != user_id:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail={"error_code": "FORBIDDEN", "message": "You do not have access to this application."},
        )
    return row


@router.get("/{application_id}", response_model=BenefitApplicationDto)
async def get_application(
    application_id: str,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> BenefitApplicationDto:
    row = _get_owned_application(db, application_id, user_id)
    user_docs = UserDocumentRepository(db).list_for_user(user_id=user_id)
    return _serialize(row, SchemeReadinessService(settings), user_docs)


@router.patch("/{application_id}", response_model=BenefitApplicationDto)
async def update_application(
    application_id: str,
    payload: UpdateApplicationRequest,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> BenefitApplicationDto:
    row = _get_owned_application(db, application_id, user_id)
    if payload.status is not None:
        next_status = payload.status.strip().lower()
        if next_status not in VALID_STATUS_TRANSITIONS:
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                detail={
                    "error_code": "INVALID_STATUS",
                    "message": f"Status must be one of: {', '.join(sorted(VALID_STATUS_TRANSITIONS))}",
                },
            )
        row.status = next_status
        if next_status == "submitted":
            if not row.reference_number:
                row.reference_number = _generate_reference_number()
            row.submitted_at = _utcnow()
        elif next_status == "withdrawn":
            row.submitted_at = None

    if payload.notes is not None:
        row.notes = payload.notes.strip() or None

    row.updated_at = _utcnow()
    db.commit()
    db.refresh(row)

    user_docs = UserDocumentRepository(db).list_for_user(user_id=user_id)
    return _serialize(row, SchemeReadinessService(settings), user_docs)


@router.delete("/{application_id}", status_code=status.HTTP_204_NO_CONTENT)
async def delete_application(
    application_id: str,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
) -> Response:
    row = _get_owned_application(db, application_id, user_id)
    if row.status in {"submitted", "under_review", "approved"}:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail={
                "error_code": "CANNOT_DELETE_SUBMITTED",
                "message": "Submitted applications cannot be deleted; withdraw first.",
            },
        )
    db.delete(row)
    db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)

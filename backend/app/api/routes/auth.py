"""Authenticated identity endpoint for verifying Firebase/dev user context."""

from __future__ import annotations

from datetime import datetime
from typing import Optional

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.core.security import (
    enforce_rate_limit,
    get_current_user_id,
    get_optional_profile_name,
)
from app.services.profile_service import (
    compute_age,
    get_or_sync_profile,
    update_profile_fields,
)

router = APIRouter(prefix="/api/v1/users", tags=["Auth & Profile"])


class CurrentUserResponse(BaseModel):
    user_id: str
    profile_name: Optional[str] = None
    auth_mode: str


class CitizenProfileResponse(BaseModel):
    user_id: str
    full_name: Optional[str] = None
    date_of_birth: Optional[str] = None
    age: Optional[int] = None
    gender: Optional[str] = None
    father_name: Optional[str] = None
    domicile_state: Optional[str] = None
    district: Optional[str] = None
    employment_status: Optional[str] = None
    photo_data_url: Optional[str] = None
    onboarding_completed: bool = False
    aadhaar_synced_at: Optional[datetime] = None


class CitizenProfileUpdateRequest(BaseModel):
    full_name: Optional[str] = None
    date_of_birth: Optional[str] = None
    gender: Optional[str] = None
    father_name: Optional[str] = None
    domicile_state: Optional[str] = None
    district: Optional[str] = None
    employment_status: Optional[str] = None
    photo_data_url: Optional[str] = None
    onboarding_completed: Optional[bool] = None


def _to_profile_response(profile) -> CitizenProfileResponse:
    is_returning = bool(profile.onboarding_completed_at or profile.aadhaar_synced_at or profile.full_name)
    return CitizenProfileResponse(
        user_id=profile.user_id,
        full_name=profile.full_name,
        date_of_birth=profile.date_of_birth,
        age=compute_age(profile.date_of_birth),
        gender=profile.gender,
        father_name=profile.father_name,
        domicile_state=profile.domicile_state,
        district=profile.district,
        employment_status=profile.employment_status,
        photo_data_url=profile.photo_data_url,
        onboarding_completed=is_returning,
        aadhaar_synced_at=profile.aadhaar_synced_at,
    )


@router.get("/me", response_model=CurrentUserResponse, dependencies=[Depends(enforce_rate_limit)])
def get_me(
    user_id: str = Depends(get_current_user_id),
    profile_name: Optional[str] = Depends(get_optional_profile_name),
    settings: Settings = Depends(get_settings),
) -> CurrentUserResponse:
    return CurrentUserResponse(
        user_id=user_id,
        profile_name=profile_name,
        auth_mode=settings.AUTH_MODE,
    )


@router.get("/profile", response_model=CitizenProfileResponse, dependencies=[Depends(enforce_rate_limit)])
def get_profile(
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
) -> CitizenProfileResponse:
    profile = get_or_sync_profile(db, user_id)
    return _to_profile_response(profile)


@router.put("/profile", response_model=CitizenProfileResponse, dependencies=[Depends(enforce_rate_limit)])
def put_profile(
    body: CitizenProfileUpdateRequest,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
) -> CitizenProfileResponse:
    try:
        profile = update_profile_fields(
            db,
            user_id,
            full_name=body.full_name,
            date_of_birth=body.date_of_birth,
            gender=body.gender,
            father_name=body.father_name,
            domicile_state=body.domicile_state,
            district=body.district,
            employment_status=body.employment_status,
            photo_data_url=body.photo_data_url,
            onboarding_completed=body.onboarding_completed,
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    return _to_profile_response(profile)

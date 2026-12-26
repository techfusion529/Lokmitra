"""Authenticated identity endpoint for verifying Firebase/dev user context."""

from __future__ import annotations

from typing import Optional

from fastapi import APIRouter, Depends
from pydantic import BaseModel

from app.core.config import Settings, get_settings
from app.core.security import (
    enforce_rate_limit,
    get_current_user_id,
    get_optional_profile_name,
)

router = APIRouter(prefix="/api/v1/users", tags=["Auth & Profile"])


class CurrentUserResponse(BaseModel):
    user_id: str
    profile_name: Optional[str] = None
    auth_mode: str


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

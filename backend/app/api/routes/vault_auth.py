"""Routes for web Docs Vault 6-digit Email OTP verification."""

from __future__ import annotations

from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.core.security import (
    enforce_rate_limit,
    get_current_user_email,
    get_current_user_id,
)
from app.services.vault_otp_service import (
    VaultOtpError,
    issue_otp_challenge,
    mask_email,
    verify_otp_challenge,
)

router = APIRouter(prefix="/api/v1/vault", tags=["Vault Security"])


class VaultStatusResponse(BaseModel):
    otp_configured: bool
    email_masked: str
    otp_ttl_seconds: int
    session_ttl_seconds: int


class SendOtpResponse(BaseModel):
    sent: bool
    email_masked: str
    expires_in_seconds: int
    resend_after_seconds: int


class VerifyOtpRequest(BaseModel):
    code: str = Field(..., min_length=6, max_length=6)


class VerifyOtpResponse(BaseModel):
    unlocked: bool
    vault_token: str
    expires_at: int
    expires_in_seconds: int


@router.get("/status", response_model=VaultStatusResponse, dependencies=[Depends(enforce_rate_limit)])
def vault_status(
    email: str = Depends(get_current_user_email),
    settings: Settings = Depends(get_settings),
) -> VaultStatusResponse:
    return VaultStatusResponse(
        otp_configured=settings.is_email_otp_configured,
        email_masked=mask_email(email),
        otp_ttl_seconds=settings.VAULT_OTP_TTL_SECONDS,
        session_ttl_seconds=settings.VAULT_SESSION_TTL_SECONDS,
    )


@router.post("/otp/send", response_model=SendOtpResponse, dependencies=[Depends(enforce_rate_limit)])
def send_vault_otp(
    user_id: str = Depends(get_current_user_id),
    email: str = Depends(get_current_user_email),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> SendOtpResponse:
    try:
        data = issue_otp_challenge(db, settings, user_id, email)
        return SendOtpResponse(**data)
    except VaultOtpError as exc:
        headers = {"Retry-After": str(exc.retry_after_seconds)} if exc.retry_after_seconds > 0 else None
        raise HTTPException(status_code=exc.status_code, detail=exc.message, headers=headers) from exc


@router.post("/otp/verify", response_model=VerifyOtpResponse, dependencies=[Depends(enforce_rate_limit)])
def verify_vault_otp(
    body: VerifyOtpRequest,
    user_id: str = Depends(get_current_user_id),
    db: Session = Depends(get_db),
    settings: Settings = Depends(get_settings),
) -> VerifyOtpResponse:
    try:
        data = verify_otp_challenge(db, settings, user_id, body.code)
        return VerifyOtpResponse(**data)
    except VaultOtpError as exc:
        raise HTTPException(status_code=exc.status_code, detail=exc.message) from exc

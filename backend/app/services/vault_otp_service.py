"""Docs Vault 6-digit Email OTP generation, SMTP delivery, verification, and signed session tokens."""

from __future__ import annotations

import hashlib
import hmac
import logging
import secrets
import smtplib
import ssl
import time
from datetime import datetime, timedelta, timezone
from email.message import EmailMessage
from typing import Callable, Optional

from sqlalchemy import desc, select
from sqlalchemy.orm import Session

from app.core.config import Settings
from app.models.vault_otp_challenge import VaultOtpChallenge

logger = logging.getLogger("lokmitra.vault_otp")


class VaultOtpError(Exception):
    """Domain error mapped cleanly to HTTP responses."""

    def __init__(self, status_code: int, message: str, retry_after_seconds: int = 0) -> None:
        super().__init__(message)
        self.status_code = status_code
        self.message = message
        self.retry_after_seconds = retry_after_seconds


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _as_utc(dt: datetime) -> datetime:
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def mask_email(email: str) -> str:
    clean = (email or "").strip()
    if "@" not in clean:
        return "***"
    local, domain = clean.split("@", 1)
    if len(local) <= 2:
        masked_local = local[:1] + "***"
    else:
        masked_local = local[:2] + "***"
    return f"{masked_local}@{domain}"


def hash_otp(user_id: str, code: str, settings: Settings) -> str:
    msg = f"{user_id}:{code.strip()}".encode("utf-8")
    return hmac.new(settings.SESSION_SIGNING_SECRET.encode("utf-8"), msg, hashlib.sha256).hexdigest()


def create_vault_token(user_id: str, settings: Settings) -> tuple[str, int]:
    expires_at = int(time.time()) + settings.VAULT_SESSION_TTL_SECONDS
    payload = f"vault:{user_id}:{expires_at}".encode("utf-8")
    sig = hmac.new(settings.SESSION_SIGNING_SECRET.encode("utf-8"), payload, hashlib.sha256).hexdigest()
    return f"{expires_at}.{sig}", expires_at


def verify_vault_token(user_id: str, token: str, settings: Settings) -> bool:
    parts = (token or "").split(".")
    if len(parts) != 2:
        return False
    exp_str, provided_sig = parts
    try:
        expires_at = int(exp_str)
    except ValueError:
        return False
    if expires_at < int(time.time()):
        return False
    payload = f"vault:{user_id}:{expires_at}".encode("utf-8")
    expected_sig = hmac.new(settings.SESSION_SIGNING_SECRET.encode("utf-8"), payload, hashlib.sha256).hexdigest()
    return hmac.compare_digest(provided_sig, expected_sig)


def send_otp_email_smtp(settings: Settings, to_email: str, code: str) -> None:
    """Send a clean branded 6-digit OTP email via configured SMTP server."""
    if not settings.is_email_otp_configured:
        raise VaultOtpError(
            503,
            "Email OTP delivery is not configured on the server yet. Please configure SMTP settings.",
        )

    from_addr = settings.SMTP_FROM_EMAIL.strip() or settings.SMTP_USERNAME.strip()
    from_header = f"{settings.SMTP_FROM_NAME} <{from_addr}>" if settings.SMTP_FROM_NAME else from_addr
    minutes = max(1, settings.VAULT_OTP_TTL_SECONDS // 60)

    msg = EmailMessage()
    msg["Subject"] = f"{code} is your LokMitra Docs Vault verification code"
    msg["From"] = from_header
    msg["To"] = to_email
    msg.set_content(
        f"Your LokMitra Docs Vault verification code is: {code}\n\n"
        f"This code expires in {minutes} minutes. Do not share it with anyone.\n"
        "If you did not request to unlock your Documents Vault, you can safely ignore this email."
    )
    msg.add_alternative(
        f"""
        <div style="font-family:Roboto,Arial,sans-serif;max-width:480px;margin:0 auto;padding:24px;background:#0b1429;color:#f1f5f9;border-radius:16px;border:1px solid #2a4275;">
          <h2 style="margin:0 0 8px;font-size:20px;color:#60a5fa;">LokMitra Docs Vault</h2>
          <p style="margin:0 0 18px;font-size:14px;color:#cbd5e1;">
            Use the verification code below to unlock your protected Documents Vault:
          </p>
          <div style="text-align:center;font-size:32px;font-weight:700;letter-spacing:8px;padding:16px;background:#101d38;border-radius:12px;border:1px solid #2a4275;color:#ffffff;">
            {code}
          </div>
          <p style="margin:18px 0 0;font-size:12px;color:#94a3b8;">
            This code expires in <strong>{minutes} minutes</strong> and can only be used once.
            Never share this code with anyone.
          </p>
        </div>
        """,
        subtype="html",
    )

    smtp_host = settings.SMTP_HOST.strip()
    smtp_user = settings.SMTP_USERNAME.strip()
    smtp_pass = settings.SMTP_PASSWORD.strip().replace(" ", "")
    timeout = 15
    try:
        if settings.SMTP_PORT == 465:
            context = ssl.create_default_context()
            with smtplib.SMTP_SSL(smtp_host, settings.SMTP_PORT, timeout=timeout, context=context) as smtp:
                if smtp_user and smtp_pass:
                    smtp.login(smtp_user, smtp_pass)
                smtp.send_message(msg)
        else:
            with smtplib.SMTP(smtp_host, settings.SMTP_PORT, timeout=timeout) as smtp:
                if settings.SMTP_USE_TLS:
                    smtp.starttls(context=ssl.create_default_context())
                if smtp_user and smtp_pass:
                    smtp.login(smtp_user, smtp_pass)
                smtp.send_message(msg)
    except Exception as exc:
        logger.exception("Failed to deliver Vault OTP email to %s", mask_email(to_email))
        raise VaultOtpError(502, "Unable to deliver verification email right now. Please try again.") from exc


EmailSender = Callable[[Settings, str, str], None]


def issue_otp_challenge(
    db: Session,
    settings: Settings,
    user_id: str,
    email: str,
    mailer: Optional[EmailSender] = None,
) -> dict:
    """Rate-limit, persist hashed 6-digit OTP, and deliver to the authenticated user's email."""
    now = _utcnow()
    sender = mailer or send_otp_email_smtp

    if mailer is None and not settings.is_email_otp_configured:
        raise VaultOtpError(
            503,
            "Email OTP delivery is not configured yet. Please ask the administrator to enable SMTP.",
        )

    # Check resend cooldown against latest challenge
    latest = db.execute(
        select(VaultOtpChallenge)
        .where(VaultOtpChallenge.user_id == user_id)
        .order_by(desc(VaultOtpChallenge.created_at))
        .limit(1)
    ).scalar_one_or_none()
    if latest is not None:
        elapsed = (now - _as_utc(latest.created_at)).total_seconds()
        if elapsed < settings.VAULT_OTP_RESEND_COOLDOWN_SECONDS:
            wait = max(1, int(settings.VAULT_OTP_RESEND_COOLDOWN_SECONDS - elapsed))
            raise VaultOtpError(
                429,
                f"Please wait {wait}s before requesting another verification code.",
                retry_after_seconds=wait,
            )

    # Max 5 OTP sends in 15 minutes
    window_start = now - timedelta(minutes=15)
    recent_sends = db.execute(
        select(VaultOtpChallenge).where(
            VaultOtpChallenge.user_id == user_id,
            VaultOtpChallenge.created_at >= window_start,
        )
    ).scalars().all()
    if len(recent_sends) >= 5:
        raise VaultOtpError(
            429,
            "Too many verification codes requested. Please try again in 15 minutes.",
            retry_after_seconds=900,
        )

    # Invalidate any previously unconsumed challenges
    active_prev = db.execute(
        select(VaultOtpChallenge).where(
            VaultOtpChallenge.user_id == user_id,
            VaultOtpChallenge.consumed_at.is_(None),
        )
    ).scalars().all()
    for ch in active_prev:
        ch.consumed_at = now

    code = f"{secrets.randbelow(1_000_000):06d}"
    masked = mask_email(email)
    challenge = VaultOtpChallenge(
        user_id=user_id,
        email_masked=masked,
        otp_hash=hash_otp(user_id, code, settings),
        attempts=0,
        max_attempts=settings.VAULT_OTP_MAX_ATTEMPTS,
        expires_at=now + timedelta(seconds=settings.VAULT_OTP_TTL_SECONDS),
        created_at=now,
    )
    db.add(challenge)
    db.flush()

    try:
        sender(settings, email, code)
    except Exception:
        db.rollback()
        raise

    db.commit()
    return {
        "sent": True,
        "email_masked": masked,
        "expires_in_seconds": settings.VAULT_OTP_TTL_SECONDS,
        "resend_after_seconds": settings.VAULT_OTP_RESEND_COOLDOWN_SECONDS,
    }


def verify_otp_challenge(
    db: Session,
    settings: Settings,
    user_id: str,
    code: str,
) -> dict:
    clean = (code or "").strip()
    if len(clean) != 6 or not clean.isdigit():
        raise VaultOtpError(400, "Please enter a valid 6-digit verification code.")

    now = _utcnow()
    challenge = db.execute(
        select(VaultOtpChallenge)
        .where(
            VaultOtpChallenge.user_id == user_id,
            VaultOtpChallenge.consumed_at.is_(None),
        )
        .order_by(desc(VaultOtpChallenge.created_at))
        .limit(1)
    ).scalar_one_or_none()

    if challenge is None:
        raise VaultOtpError(400, "No active verification code. Please request a new code.")

    if _as_utc(challenge.expires_at) < now:
        challenge.consumed_at = now
        db.commit()
        raise VaultOtpError(400, "Verification code has expired. Please request a new code.")

    if challenge.attempts >= challenge.max_attempts:
        challenge.consumed_at = now
        db.commit()
        raise VaultOtpError(429, "Too many incorrect attempts. Please request a new code.")

    expected_hash = hash_otp(user_id, clean, settings)
    if not hmac.compare_digest(challenge.otp_hash, expected_hash):
        challenge.attempts += 1
        remaining = max(0, challenge.max_attempts - challenge.attempts)
        if remaining == 0:
            challenge.consumed_at = now
        db.commit()
        if remaining == 0:
            raise VaultOtpError(429, "Too many incorrect attempts. Please request a new code.")
        raise VaultOtpError(400, f"Incorrect code. {remaining} attempt(s) remaining.")

    challenge.consumed_at = now
    db.commit()

    token, expires_at = create_vault_token(user_id, settings)
    return {
        "unlocked": True,
        "vault_token": token,
        "expires_at": expires_at,
        "expires_in_seconds": settings.VAULT_SESSION_TTL_SECONDS,
    }

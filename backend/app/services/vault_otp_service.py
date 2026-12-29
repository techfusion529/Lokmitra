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
        f"LokMitra — Docs Vault Verification\n"
        f"===================================\n\n"
        f"Your 6-digit verification code is: {code}\n\n"
        f"This code expires in {minutes} minutes and can only be used once.\n"
        f"Once verified, your Docs Vault stays unlocked for your current browser session.\n\n"
        f"Never share this code with anyone.\n"
        f"If you did not request this, you can safely ignore this email.\n\n"
        f"Open LokMitra: https://lokmitra-app-20261221.web.app"
    )
    logo_url = "https://lokmitra-app-20261221.web.app/assets/lokmitra_banner_logo_on_dark.png"
    msg.add_alternative(
        f"""<!DOCTYPE html>
<html lang="en">
<body style="margin:0;padding:24px 12px;background-color:#eef4ff;font-family:'Roboto','Segoe UI',Arial,sans-serif;">
  <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0">
    <tr>
      <td align="center">
        <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="max-width:480px;background-color:#0b1429;border-radius:20px;overflow:hidden;border:1px solid #2a4275;box-shadow:0 12px 32px rgba(6,12,26,0.28);">
          <!-- Indian Tricolor Top Accent Bar -->
          <tr>
            <td style="height:6px;background:linear-gradient(90deg,#FF9933 0%,#FF9933 33%,#FFFFFF 33%,#FFFFFF 66%,#138808 66%,#138808 100%);font-size:0;line-height:0;">&nbsp;</td>
          </tr>
          <!-- Brand Header with Logo -->
          <tr>
            <td align="center" style="padding:26px 28px 12px;background:radial-gradient(circle at 18% 0%,rgba(255,153,51,0.20),transparent 52%),radial-gradient(circle at 86% 100%,rgba(34,197,94,0.18),transparent 55%);">
              <img src="{logo_url}" alt="LokMitra" width="180" style="display:block;max-width:180px;height:auto;margin:0 auto 10px;border:0;" />
              <div style="font-size:11px;font-weight:600;letter-spacing:1.2px;text-transform:uppercase;color:#FF9933;">
                Protected Documents Vault
              </div>
            </td>
          </tr>
          <!-- Body -->
          <tr>
            <td style="padding:12px 28px 26px;color:#f1f5f9;">
              <p style="margin:0 0 18px;font-size:14px;line-height:1.55;color:#cbd5e1;text-align:center;">
                Use the one-time verification code below to unlock your Documents Vault for this browser session:
              </p>
              <!-- One-Click Selectable OTP Code Box -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="background:linear-gradient(135deg,rgba(255,153,51,0.14),rgba(29,78,216,0.16),rgba(19,136,8,0.14));border:1px solid #3b5998;border-radius:14px;">
                <tr>
                  <td align="center" style="padding:20px 14px 12px;">
                    <span style="display:inline-block;font-family:'SFMono-Regular',Consolas,'Liberation Mono',Menlo,monospace;font-size:34px;font-weight:800;letter-spacing:10px;color:#ffffff;padding-left:10px;user-select:all;-webkit-user-select:all;-moz-user-select:all;">{code}</span>
                  </td>
                </tr>
                <tr>
                  <td align="center" style="padding:0 14px 14px;font-size:11px;color:#93c5fd;">
                    Tap or double-click the code above to select &amp; copy all 6 digits
                  </td>
                </tr>
              </table>
              <!-- Copy OTP Button (uses #fragment so OTP is never sent to server or logs) -->
              <table role="presentation" width="100%" cellspacing="0" cellpadding="0" border="0" style="margin-top:20px;">
                <tr>
                  <td align="center">
                    <a href="https://lokmitra-app-20261221.web.app/copy-otp.html#{code}" style="display:inline-block;padding:12px 28px;border-radius:999px;background:linear-gradient(90deg,#FF9933 0%,#138808 100%);color:#ffffff;font-size:13px;font-weight:700;text-decoration:none;letter-spacing:0.3px;">
                      Copy OTP
                    </a>
                  </td>
                </tr>
              </table>
              <p style="margin:20px 0 0;font-size:12px;line-height:1.5;color:#94a3b8;text-align:center;">
                This code expires in <strong style="color:#f8fafc;">{minutes} minutes</strong> and works once.<br />
                Never share this OTP with anyone — LokMitra will never call or ask for it.
              </p>
            </td>
          </tr>
          <!-- Footer -->
          <tr>
            <td align="center" style="padding:14px 20px;background-color:#070f24;border-top:1px solid #1d2c50;font-size:11px;color:#64748b;">
              Speak in your language &middot; Know what you qualify for &middot; Apply with confidence
            </td>
          </tr>
          <!-- Indian Tricolor Bottom Bar -->
          <tr>
            <td style="height:4px;background:linear-gradient(90deg,#FF9933 0%,#FFFFFF 50%,#138808 100%);font-size:0;line-height:0;">&nbsp;</td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>""",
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

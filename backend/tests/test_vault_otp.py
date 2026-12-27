"""Unit tests for Docs Vault 6-digit Email OTP flow."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone

import pytest
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker

from app.core.config import Settings
from app.core.database import Base
from app.models.vault_otp_challenge import VaultOtpChallenge
from app.services.vault_otp_service import (
    VaultOtpError,
    issue_otp_challenge,
    mask_email,
    verify_otp_challenge,
    verify_vault_token,
)


def _make_session():
    engine = create_engine("sqlite:///:memory:", future=True)
    Base.metadata.create_all(bind=engine)
    return sessionmaker(bind=engine, autoflush=False, autocommit=False)()


def _settings(**overrides) -> Settings:
    defaults = dict(
        APP_ENV="test",
        AUTH_MODE="dev_header",
        SESSION_SIGNING_SECRET="test-secret-for-vault-otp-1234567890",
        SMTP_HOST="smtp.example.com",
        SMTP_FROM_EMAIL="noreply@lokmitra.in",
        VAULT_OTP_TTL_SECONDS=300,
        VAULT_OTP_RESEND_COOLDOWN_SECONDS=60,
        VAULT_OTP_MAX_ATTEMPTS=5,
        VAULT_SESSION_TTL_SECONDS=900,
    )
    defaults.update(overrides)
    return Settings(**defaults)


def test_mask_email():
    assert mask_email("sudhaneg8321@gmail.com") == "su***@gmail.com"
    assert mask_email("a@example.com") == "a***@example.com"


def test_send_and_verify_otp_success_and_single_use():
    db = _make_session()
    settings = _settings()
    sent_codes: list[str] = []

    res = issue_otp_challenge(
        db,
        settings,
        user_id="user-1",
        email="citizen@example.com",
        mailer=lambda _s, _to, code: sent_codes.append(code),
    )
    assert res["sent"] is True
    assert res["email_masked"] == "ci***@example.com"
    assert len(sent_codes) == 1
    assert len(sent_codes[0]) == 6 and sent_codes[0].isdigit()

    verified = verify_otp_challenge(db, settings, "user-1", sent_codes[0])
    assert verified["unlocked"] is True
    assert verify_vault_token("user-1", verified["vault_token"], settings) is True
    assert verify_vault_token("other-user", verified["vault_token"], settings) is False

    # Replaying the same OTP must fail
    with pytest.raises(VaultOtpError) as exc:
        verify_otp_challenge(db, settings, "user-1", sent_codes[0])
    assert exc.value.status_code == 400


def test_resend_cooldown_enforced():
    db = _make_session()
    settings = _settings(VAULT_OTP_RESEND_COOLDOWN_SECONDS=60)
    issue_otp_challenge(db, settings, "user-2", "u2@example.com", mailer=lambda *_: None)

    with pytest.raises(VaultOtpError) as exc:
        issue_otp_challenge(db, settings, "user-2", "u2@example.com", mailer=lambda *_: None)
    assert exc.value.status_code == 429
    assert exc.value.retry_after_seconds > 0


def test_wrong_code_locks_out_after_max_attempts():
    db = _make_session()
    settings = _settings(VAULT_OTP_MAX_ATTEMPTS=3)
    sent: list[str] = []
    issue_otp_challenge(db, settings, "user-3", "u3@example.com", mailer=lambda _s, _t, c: sent.append(c))

    wrong = "000000" if sent[0] != "000000" else "999999"
    with pytest.raises(VaultOtpError) as e1:
        verify_otp_challenge(db, settings, "user-3", wrong)
    assert "2 attempt(s) remaining" in e1.value.message

    with pytest.raises(VaultOtpError) as e2:
        verify_otp_challenge(db, settings, "user-3", wrong)
    assert "1 attempt(s) remaining" in e2.value.message

    with pytest.raises(VaultOtpError) as e3:
        verify_otp_challenge(db, settings, "user-3", wrong)
    assert e3.value.status_code == 429

    # Even the correct code is rejected once locked out
    with pytest.raises(VaultOtpError):
        verify_otp_challenge(db, settings, "user-3", sent[0])


def test_expired_otp_rejected():
    db = _make_session()
    settings = _settings()
    sent: list[str] = []
    issue_otp_challenge(db, settings, "user-4", "u4@example.com", mailer=lambda _s, _t, c: sent.append(c))

    ch = db.query(VaultOtpChallenge).filter_by(user_id="user-4").one()
    ch.expires_at = datetime.now(timezone.utc) - timedelta(seconds=1)
    db.commit()

    with pytest.raises(VaultOtpError) as exc:
        verify_otp_challenge(db, settings, "user-4", sent[0])
    assert "expired" in exc.value.message.lower()


def test_unconfigured_smtp_returns_503():
    db = _make_session()
    settings = _settings(SMTP_HOST="", SMTP_FROM_EMAIL="")

    with pytest.raises(VaultOtpError) as exc:
        issue_otp_challenge(db, settings, "user-5", "u5@example.com")
    assert exc.value.status_code == 503

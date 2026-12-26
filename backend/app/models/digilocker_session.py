"""Sandbox.co.in DigiLocker SDK session persistence model."""

from __future__ import annotations

import uuid
from datetime import datetime, timezone
from typing import Any, Optional

from sqlalchemy import JSON, DateTime, Index, String
from sqlalchemy.orm import Mapped, mapped_column

from app.core.database import Base


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _uuid() -> str:
    return str(uuid.uuid4())


class DigiLockerSession(Base):
    """Tracks Sandbox.co.in DigiLocker SDK sessions, consented doc types, and webhook idempotency."""

    __tablename__ = "digilocker_sessions"
    __table_args__ = (
        Index("ix_dl_sessions_user_status", "user_id", "status"),
    )

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str] = mapped_column(String(128), index=True, nullable=False)
    scheme_id: Mapped[Optional[str]] = mapped_column(String(128), index=True, nullable=True)

    sandbox_session_id: Mapped[str] = mapped_column(String(128), unique=True, index=True, nullable=False)
    flow: Mapped[str] = mapped_column(String(32), default="signin", nullable=False)

    requested_doc_types: Mapped[list[str]] = mapped_column(JSON, default=list, nullable=False)
    consented_doc_types: Mapped[list[str]] = mapped_column(JSON, default=list, nullable=False)
    retrieved_doc_types: Mapped[list[str]] = mapped_column(JSON, default=list, nullable=False)

    # created | pending | succeeded | failed | expired
    status: Mapped[str] = mapped_column(String(32), default="created", index=True, nullable=False)

    # Client-safe SDK initialization payload (NEVER contains secrets)
    sdk_init_payload: Mapped[dict[str, Any]] = mapped_column(JSON, default=dict, nullable=False)
    redirect_url: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)

    # Webhook idempotency tracking
    last_webhook_event_id: Mapped[Optional[str]] = mapped_column(String(128), nullable=True)
    webhook_processed_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)

    error_code: Mapped[Optional[str]] = mapped_column(String(64), nullable=True)
    error_message: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)

    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_utcnow, nullable=False)
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )
    completed_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)
    expires_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)

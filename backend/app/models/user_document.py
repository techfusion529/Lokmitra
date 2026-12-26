"""Unified UserDocument ORM model supporting both Sandbox DigiLocker and manual uploads."""

from __future__ import annotations

import uuid
from datetime import datetime, timezone
from typing import Any, Optional

from sqlalchemy import JSON, DateTime, Index, Integer, String
from sqlalchemy.orm import Mapped, mapped_column

from app.core.database import Base


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def _uuid() -> str:
    return str(uuid.uuid4())


class UserDocument(Base):
    """Single source of truth for all collected documents regardless of source."""

    __tablename__ = "user_documents"
    __table_args__ = (
        Index("ix_user_docs_user_scheme_type", "user_id", "scheme_id", "document_type"),
        Index("ix_user_docs_session_type", "digilocker_session_id", "document_type"),
    )

    id: Mapped[str] = mapped_column(String(36), primary_key=True, default=_uuid)
    user_id: Mapped[str] = mapped_column(String(128), index=True, nullable=False)
    scheme_id: Mapped[Optional[str]] = mapped_column(String(128), index=True, nullable=True)

    document_type: Mapped[str] = mapped_column(String(64), index=True, nullable=False)
    # digilocker | manual_upload
    source: Mapped[str] = mapped_column(String(32), nullable=False)

    original_filename: Mapped[Optional[str]] = mapped_column(String(256), nullable=True)
    mime_type: Mapped[Optional[str]] = mapped_column(String(128), nullable=True)
    storage_key: Mapped[Optional[str]] = mapped_column(String(512), nullable=True)
    file_size_bytes: Mapped[Optional[int]] = mapped_column(Integer, nullable=True)

    digilocker_session_id: Mapped[Optional[str]] = mapped_column(String(128), index=True, nullable=True)
    digilocker_document_reference: Mapped[Optional[str]] = mapped_column(String(256), nullable=True)
    issuer_name: Mapped[Optional[str]] = mapped_column(String(256), nullable=True)

    # Collection / lifecycle status:
    # pending | retrieval_in_progress | upload_in_progress | uploaded | processing |
    # verified | rejected | needs_correction | manual_review
    status: Mapped[str] = mapped_column(String(32), default="pending", index=True, nullable=False)

    # Separate verification stage status:
    # not_started | received | type_identified | extracted | validated |
    # authenticity_verified | manual_review | failed | expired
    verification_status: Mapped[str] = mapped_column(
        String(32), default="not_started", index=True, nullable=False
    )

    extracted_data: Mapped[Optional[dict[str, Any]]] = mapped_column(JSON, nullable=True)
    validation_errors: Mapped[Optional[list[str]]] = mapped_column(JSON, nullable=True)
    verification_details: Mapped[Optional[dict[str, Any]]] = mapped_column(JSON, nullable=True)

    uploaded_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)
    retrieved_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)
    verified_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)
    expires_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)
    deleted_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)

    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_utcnow, nullable=False)
    updated_at: Mapped[datetime] = mapped_column(
        DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False
    )

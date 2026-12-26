"""SQLAlchemy ORM models for Sarvam AI credit-saving caches and non-PII usage telemetry."""

from __future__ import annotations

from datetime import datetime, timezone

from sqlalchemy import DateTime, Integer, String, Text, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from app.core.database import Base


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


class SchemeTranslationCache(Base):
    """Caches translated scheme content per (scheme_id, language_code) to conserve Sarvam credits."""

    __tablename__ = "scheme_translations"
    __table_args__ = (
        UniqueConstraint("scheme_id", "language_code", name="uq_scheme_translation_lang"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    scheme_id: Mapped[str] = mapped_column(String(128), nullable=False, index=True)
    language_code: Mapped[str] = mapped_column(String(16), nullable=False, index=True)
    payload_json: Mapped[str] = mapped_column(Text, nullable=False)
    provider: Mapped[str] = mapped_column(String(64), nullable=False, default="sarvam_translate")
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=_utcnow)


class TransliterationCache(Base):
    """Caches Indic-to-Latin transliterations keyed by SHA-256 hash (never stores raw personal names)."""

    __tablename__ = "transliteration_cache"

    input_hash: Mapped[str] = mapped_column(String(64), primary_key=True)
    source_language_code: Mapped[str] = mapped_column(String(16), nullable=False)
    transliterated_text: Mapped[str] = mapped_column(String(256), nullable=False)
    provider: Mapped[str] = mapped_column(String(64), nullable=False, default="sarvam_mayura")
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=_utcnow)


class SarvamUsageLog(Base):
    """Non-PII telemetry tracking per-product Sarvam AI API usage and latency."""

    __tablename__ = "sarvam_usage_log"

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    product: Mapped[str] = mapped_column(String(64), nullable=False, index=True)
    model: Mapped[str] = mapped_column(String(128), nullable=False, default="")
    language_code: Mapped[str] = mapped_column(String(16), nullable=False, default="en-IN")
    outcome: Mapped[str] = mapped_column(String(32), nullable=False, default="success")
    latency_ms: Mapped[int] = mapped_column(Integer, nullable=False, default=0)
    created_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=_utcnow)


class UiStringTranslationCache(Base):
    """One-time cached translations of static app UI labels per (language_code, string_key)."""

    __tablename__ = "ui_string_translations"
    __table_args__ = (
        UniqueConstraint("language_code", "string_key", name="uq_ui_string_lang_key"),
    )

    id: Mapped[int] = mapped_column(Integer, primary_key=True, autoincrement=True)
    language_code: Mapped[str] = mapped_column(String(16), nullable=False, index=True)
    string_key: Mapped[str] = mapped_column(String(128), nullable=False)
    translated_text: Mapped[str] = mapped_column(Text, nullable=False)
    provider: Mapped[str] = mapped_column(String(64), nullable=False, default="sarvam_translate")
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), nullable=False, default=_utcnow)

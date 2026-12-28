"""Persistent citizen profile model storing Aadhaar-derived and user-entered eligibility details.

Never stores raw Aadhaar numbers, UIDs, or OTPs. Age is derived dynamically from date_of_birth.
"""

from __future__ import annotations

from datetime import datetime, timezone
from typing import Optional

from sqlalchemy import DateTime, String, Text
from sqlalchemy.orm import Mapped, mapped_column

from app.core.database import Base


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


class CitizenProfile(Base):
    __tablename__ = "citizen_profiles"

    user_id: Mapped[str] = mapped_column(String(128), primary_key=True)
    full_name: Mapped[Optional[str]] = mapped_column(String(160), nullable=True)
    date_of_birth: Mapped[Optional[str]] = mapped_column(String(32), nullable=True)
    gender: Mapped[Optional[str]] = mapped_column(String(24), nullable=True)
    father_name: Mapped[Optional[str]] = mapped_column(String(160), nullable=True)
    domicile_state: Mapped[Optional[str]] = mapped_column(String(80), nullable=True)
    district: Mapped[Optional[str]] = mapped_column(String(80), nullable=True)
    employment_status: Mapped[Optional[str]] = mapped_column(String(40), nullable=True)
    photo_data_url: Mapped[Optional[str]] = mapped_column(Text, nullable=True)
    onboarding_completed_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)
    aadhaar_synced_at: Mapped[Optional[datetime]] = mapped_column(DateTime(timezone=True), nullable=True)
    updated_at: Mapped[datetime] = mapped_column(DateTime(timezone=True), default=_utcnow, onupdate=_utcnow, nullable=False)

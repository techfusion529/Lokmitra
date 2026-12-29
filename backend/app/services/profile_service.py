"""Persistence and Aadhaar auto-sync service for citizen eligibility profiles."""

from __future__ import annotations

import re
from datetime import date, datetime, timezone
from typing import Any, Optional

from sqlalchemy.orm import Session

from app.models.citizen_profile import CitizenProfile
from app.models.user_document import UserDocument

ALLOWED_EMPLOYMENT_STATUSES = {
    "student",
    "employed",
    "self_employed",
    "unemployed",
    "farmer",
    "homemaker",
    "retired",
}


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


def compute_age(date_of_birth: Optional[str], today: Optional[date] = None) -> Optional[int]:
    if not date_of_birth:
        return None
    text = date_of_birth.strip()
    parsed: Optional[date] = None
    for fmt in ("%d-%m-%Y", "%d/%m/%Y", "%Y-%m-%d", "%Y/%m/%d"):
        try:
            parsed = datetime.strptime(text[:10], fmt).date()
            break
        except ValueError:
            continue
    if parsed is None:
        return None
    ref = today or datetime.now(timezone.utc).date()
    years = ref.year - parsed.year - ((ref.month, ref.day) < (parsed.month, parsed.day))
    if years < 0 or years > 130:
        return None
    return years


def normalize_gender(raw: Optional[str]) -> Optional[str]:
    if not raw:
        return None
    cleaned = raw.strip().lower()
    if cleaned in {"m", "male"}:
        return "Male"
    if cleaned in {"f", "female"}:
        return "Female"
    if cleaned in {"t", "o", "other", "transgender"}:
        return "Other"
    return raw.strip().title()


def clean_father_name(raw: Optional[str]) -> Optional[str]:
    if not raw:
        return None
    text = re.sub(r"^(?:S/O|D/O|W/O|C/O|S/D/W)[:\s.-]*", "", raw.strip(), flags=re.IGNORECASE)
    text = re.sub(r"\s+", " ", text).strip(" ,.-")
    return text or None


def normalize_employment_status(raw: Optional[str]) -> Optional[str]:
    if not raw:
        return None
    key = re.sub(r"[\s-]+", "_", raw.strip().lower())
    return key if key in ALLOWED_EMPLOYMENT_STATUSES else None


def get_or_sync_profile(db: Session, user_id: str) -> CitizenProfile:
    profile = db.get(CitizenProfile, user_id)
    if profile is None:
        profile = CitizenProfile(user_id=user_id, updated_at=_utcnow())
        db.add(profile)
        db.flush()

    # Auto-hydrate Aadhaar-derived fields (including portrait photo) whenever missing from the profile.
    if not all(
        [
            profile.full_name,
            profile.date_of_birth,
            profile.gender,
            profile.father_name,
            profile.domicile_state,
            profile.photo_data_url,
        ]
    ):
        aadhaar_doc = (
            db.query(UserDocument)
            .filter(
                UserDocument.user_id == user_id,
                UserDocument.document_type == "aadhaar",
                UserDocument.deleted_at.is_(None),
            )
            .order_by(UserDocument.updated_at.desc())
            .first()
        )
        if aadhaar_doc and aadhaar_doc.extracted_data:
            _apply_aadhaar_fields(profile, aadhaar_doc.extracted_data, overwrite=False)
            profile.updated_at = _utcnow()
            db.commit()
            db.refresh(profile)
            return profile

    db.commit()
    db.refresh(profile)
    return profile


def sync_from_aadhaar_data(
    db: Session,
    user_id: str,
    extracted_data: dict[str, Any],
) -> CitizenProfile:
    profile = db.get(CitizenProfile, user_id)
    if profile is None:
        profile = CitizenProfile(user_id=user_id, updated_at=_utcnow())
        db.add(profile)
        db.flush()
    _apply_aadhaar_fields(profile, extracted_data, overwrite=True)
    profile.aadhaar_synced_at = _utcnow()
    profile.updated_at = _utcnow()
    db.commit()
    db.refresh(profile)
    return profile


_ALLOWED_PHOTO_PREFIXES = (
    "data:image/jpeg;base64,",
    "data:image/png;base64,",
    "data:image/webp;base64,",
)
_MAX_PHOTO_DATA_URL_LEN = 450_000


def _validate_photo_data_url(raw: str) -> Optional[str]:
    clean = raw.strip()
    if not clean:
        return None
    if len(clean) > _MAX_PHOTO_DATA_URL_LEN:
        raise ValueError("Profile photo is too large. Please choose a smaller image.")
    if not any(clean.startswith(prefix) for prefix in _ALLOWED_PHOTO_PREFIXES):
        raise ValueError("Profile photo must be a JPEG, PNG, or WebP image.")
    return clean


def update_profile_fields(
    db: Session,
    user_id: str,
    *,
    full_name: Optional[str] = None,
    date_of_birth: Optional[str] = None,
    gender: Optional[str] = None,
    father_name: Optional[str] = None,
    domicile_state: Optional[str] = None,
    district: Optional[str] = None,
    employment_status: Optional[str] = None,
    photo_data_url: Optional[str] = None,
    onboarding_completed: Optional[bool] = None,
) -> CitizenProfile:
    profile = get_or_sync_profile(db, user_id)
    if full_name is not None and full_name.strip():
        profile.full_name = full_name.strip()[:160]
    if date_of_birth is not None:
        profile.date_of_birth = date_of_birth.strip()[:32] or None
    if gender is not None:
        profile.gender = normalize_gender(gender)
    if father_name is not None:
        profile.father_name = clean_father_name(father_name)
    if domicile_state is not None and domicile_state.strip():
        profile.domicile_state = domicile_state.strip()[:80]
    if district is not None and district.strip():
        profile.district = district.strip()[:80]
    if employment_status is not None:
        norm_emp = normalize_employment_status(employment_status)
        profile.employment_status = norm_emp if employment_status.strip() else None
    if photo_data_url is not None:
        profile.photo_data_url = _validate_photo_data_url(photo_data_url)
    if onboarding_completed:
        profile.onboarding_completed_at = profile.onboarding_completed_at or _utcnow()
    profile.updated_at = _utcnow()
    db.commit()
    db.refresh(profile)
    return profile


def _apply_aadhaar_fields(
    profile: CitizenProfile,
    extracted_data: dict[str, Any],
    *,
    overwrite: bool,
) -> None:
    def _set(attr: str, value: Optional[str]) -> None:
        if not value:
            return
        if overwrite or not getattr(profile, attr):
            setattr(profile, attr, value)

    _set("full_name", str(extracted_data.get("holder_name") or "").strip()[:160] or None)
    _set("date_of_birth", str(extracted_data.get("date_of_birth") or "").strip()[:32] or None)
    _set("gender", normalize_gender(extracted_data.get("gender")))
    _set("father_name", clean_father_name(extracted_data.get("father_name")))
    _set("domicile_state", str(extracted_data.get("domicile_state") or "").strip()[:80] or None)
    _set("district", str(extracted_data.get("district") or "").strip()[:80] or None)
    raw_photo = str(extracted_data.get("photo_data_url") or "").strip()
    if raw_photo.startswith("data:image/") and len(raw_photo) <= 380_000 and not profile.photo_data_url:
        profile.photo_data_url = raw_photo

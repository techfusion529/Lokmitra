"""Configurable document-type capability registry for Sandbox.co.in DigiLocker SDK.

IMPORTANT:
The published Sandbox.co.in DigiLocker SDK schema currently lists:
- aadhaar
- pan
- driving_licence

Do NOT assume income_certificate, caste_certificate, domicile_certificate, or
academic_marksheet can be retrieved via this SDK. Any unsupported document must
immediately offer manual upload fallback.
"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Optional

from app.core.config import Settings


@dataclass(frozen=True)
class DocumentCapability:
    document_type: str
    display_name: str
    sandbox_doc_type: Optional[str]
    default_formats: tuple[str, ...]
    expected_fields: tuple[str, ...]
    notes: str = ""


DOCUMENT_CAPABILITIES: dict[str, DocumentCapability] = {
    "aadhaar": DocumentCapability(
        document_type="aadhaar",
        display_name="Aadhaar Card",
        sandbox_doc_type="aadhaar",
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Supported by Sandbox DigiLocker SDK schema. Full Aadhaar numbers are masked and never logged.",
    ),
    "pan": DocumentCapability(
        document_type="pan",
        display_name="PAN Card",
        sandbox_doc_type="pan",
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "pan_number"),
        notes="Supported by Sandbox DigiLocker SDK schema.",
    ),
    "driving_licence": DocumentCapability(
        document_type="driving_licence",
        display_name="Driving Licence",
        sandbox_doc_type="driving_license",  # Sandbox enum uses US spelling
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Supported by Sandbox DigiLocker SDK schema (enum value: driving_license).",
    ),
    "income_certificate": DocumentCapability(
        document_type="income_certificate",
        display_name="Income Certificate",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "annual_family_income"),
        notes="Not listed in Sandbox DigiLocker SDK schema; collect via manual upload.",
    ),
    "caste_certificate": DocumentCapability(
        document_type="caste_certificate",
        display_name="Caste Certificate",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "category"),
        notes="Not listed in Sandbox DigiLocker SDK schema; collect via manual upload.",
    ),
    "domicile_certificate": DocumentCapability(
        document_type="domicile_certificate",
        display_name="Domicile Certificate",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "domicile_state"),
        notes="Not listed in Sandbox DigiLocker SDK schema; collect via manual upload.",
    ),
    "academic_marksheet": DocumentCapability(
        document_type="academic_marksheet",
        display_name="Academic Marksheet",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "academic_percentage"),
        notes="Not listed in Sandbox DigiLocker SDK schema; collect via manual upload.",
    ),
    "enrollment_proof": DocumentCapability(
        document_type="enrollment_proof",
        display_name="School / College Enrollment Proof",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "bank_proof": DocumentCapability(
        document_type="bank_proof",
        display_name="Bank Account Proof",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "land_record": DocumentCapability(
        document_type="land_record",
        display_name="Land Ownership Record (Khatauni)",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "ration_card": DocumentCapability(
        document_type="ration_card",
        display_name="Digital Ration Card (NFSA)",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "domicile_state"),
        notes="Collect via manual upload.",
    ),
    "voter_id": DocumentCapability(
        document_type="voter_id",
        display_name="Voter ID (EPIC)",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "passport": DocumentCapability(
        document_type="passport",
        display_name="Passport",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "date_of_birth"),
        notes="Collect via manual upload.",
    ),
    "birth_certificate": DocumentCapability(
        document_type="birth_certificate",
        display_name="Birth Certificate",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name", "date_of_birth"),
        notes="Collect via manual upload.",
    ),
    "disability_certificate": DocumentCapability(
        document_type="disability_certificate",
        display_name="Disability Certificate (UDID)",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "marriage_certificate": DocumentCapability(
        document_type="marriage_certificate",
        display_name="Marriage Certificate",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "health_card": DocumentCapability(
        document_type="health_card",
        display_name="Ayushman / Health Card (ABHA)",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "bpl_card": DocumentCapability(
        document_type="bpl_card",
        display_name="BPL / Antyodaya Card",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Collect via manual upload.",
    ),
    "other_document": DocumentCapability(
        document_type="other_document",
        display_name="Other Supporting Document",
        sandbox_doc_type=None,
        default_formats=("pdf", "jpg", "jpeg", "png"),
        expected_fields=("holder_name",),
        notes="Generic supporting document via manual upload.",
    ),
}

_ALIASES: dict[str, str] = {
    "driving_license": "driving_licence",
    "dl": "driving_licence",
    "adhr": "aadhaar",
    "aadhar": "aadhaar",
    "pan_card": "pan",
    "epic": "voter_id",
    "udid": "disability_certificate",
    "abha": "health_card",
    "other": "other_document",
}


def normalize_document_type(raw: str) -> str:
    cleaned = (raw or "").strip().lower().replace("-", "_").replace(" ", "_")
    return _ALIASES.get(cleaned, cleaned)


def get_sandbox_doc_type(document_type: str, settings: Settings) -> Optional[str]:
    """Return the Sandbox SDK doc_type string iff both mapped and enabled in settings."""
    canonical = normalize_document_type(document_type)
    cap = DOCUMENT_CAPABILITIES.get(canonical)
    if cap is None or not cap.sandbox_doc_type:
        return None
    enabled = {normalize_document_type(dt) for dt in settings.supported_sandbox_doc_types}
    if normalize_document_type(cap.sandbox_doc_type) not in enabled:
        return None
    return cap.sandbox_doc_type


def is_digilocker_supported(document_type: str, settings: Settings) -> bool:
    return get_sandbox_doc_type(document_type, settings) is not None


def get_capability(document_type: str) -> Optional[DocumentCapability]:
    return DOCUMENT_CAPABILITIES.get(normalize_document_type(document_type))

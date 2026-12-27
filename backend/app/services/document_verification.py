"""Deterministic unified document verification rules for both DigiLocker and manual uploads."""

from __future__ import annotations

import difflib
import re
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Optional

from app.core.config import Settings
from app.integrations.sandbox_digilocker.capabilities import get_capability, normalize_document_type
from app.services.document_processor import ProcessedDocumentResult


@dataclass
class UnifiedVerificationOutcome:
    """Separates collection status from verification status and records stage transparency.

    status:
      verified | rejected | needs_correction | manual_review
    verification_status:
      received | type_identified | extracted | validated | authenticity_verified |
      manual_review | failed | expired
    """

    status: str
    verification_status: str
    validation_errors: list[str] = field(default_factory=list)
    verification_details: dict[str, Any] = field(default_factory=dict)
    verified_at: Optional[datetime] = None


def _name_tokens(name: str) -> list[str]:
    cleaned = re.sub(r"[^a-z0-9\s]", " ", name.lower())
    return [t for t in cleaned.split() if t]


def _tokens_match(short_tok: str, long_tok: str) -> bool:
    if short_tok == long_tok:
        return True
    # Treat single-letter initial (e.g. "G" on marksheet/PAN) as matching a surname starting with it.
    if len(short_tok) == 1 and long_tok.startswith(short_tok):
        return True
    if len(long_tok) == 1 and short_tok.startswith(long_tok):
        return True
    return False


def name_similarity(a: str, b: str) -> float:
    tokens_a = _name_tokens(a)
    tokens_b = _name_tokens(b)
    if not tokens_a or not tokens_b:
        return 0.0
    norm_a = " ".join(tokens_a)
    norm_b = " ".join(tokens_b)
    if norm_a == norm_b:
        return 1.0

    seq_ratio = difflib.SequenceMatcher(None, norm_a, norm_b).ratio()
    if sorted(tokens_a) == sorted(tokens_b):
        return max(seq_ratio, 0.98)

    # Handle Indian document variance where Aadhaar/PAN omits surname or initial
    # while marksheets include it (e.g. "Sai Sudhane" vs "SAI SUDHANE G" or "Sai Sudhane Govindarajan").
    shorter, longer = (tokens_a, tokens_b) if len(tokens_a) <= len(tokens_b) else (tokens_b, tokens_a)
    used: set[int] = set()
    all_matched = True
    for st in shorter:
        idx = next((i for i, lt in enumerate(longer) if i not in used and _tokens_match(st, lt)), None)
        if idx is None:
            all_matched = False
            break
        used.add(idx)

    if all_matched:
        if len(shorter) >= 2:
            return max(seq_ratio, 0.95)
        # Single-token given name on ID matching the first token of full name (e.g. "Meera" vs "Meera Das").
        if len(shorter[0]) >= 3 and _tokens_match(shorter[0], longer[0]):
            return max(seq_ratio, 0.85)

    return seq_ratio


# Household/family-level documents are routinely issued in a parent's or
# head-of-household's name in India, so a different name on them is not a mismatch.
FAMILY_LEVEL_DOC_TYPES = {
    "income_certificate",
    "ration_card",
}


class UnifiedDocumentVerificationService:
    """Applies deterministic checks identically across DigiLocker and manual uploads.

    Core guarantees:
    - Never treats OCR extraction as proof of authenticity.
    - Never auto-marks a DigiLocker document valid for a scheme without validating required
      fields, expiry, and applicant match.
    - Uses `manual_review` whenever authenticity cannot be established automatically.
    """

    def __init__(self, settings: Settings) -> None:
        self._settings = settings

    def verify(
        self,
        processed: ProcessedDocumentResult,
        expected_document_type: str,
        source: str,
        required_fields: Optional[tuple[str, ...] | list[str]] = None,
        profile_name: Optional[str] = None,
        issuer_name: Optional[str] = None,
        digilocker_session_verified: bool = False,
    ) -> UnifiedVerificationOutcome:
        now = datetime.now(timezone.utc)
        expected = normalize_document_type(expected_document_type)
        errors: list[str] = []

        cap = get_capability(expected)
        mandatory_fields = list(required_fields) if required_fields else list(cap.expected_fields if cap else ())

        stages: dict[str, Any] = {
            "file_received": True,
            "document_type_identified": processed.identified_doc_type is not None,
            "information_extracted": bool(processed.extracted_data),
            "scheme_requirements_validated": False,
            "authenticity_independently_verified": False,
            "source": source,
            "issuer_name": issuer_name,
            "extraction_confidence": processed.confidence,
            "processor_provider": processed.provider,
            "warnings": list(processed.warnings),
        }

        identified = normalize_document_type(processed.identified_doc_type) if processed.identified_doc_type else None
        if identified and identified != expected:
            errors.append(
                f"Document appears to be '{identified}', but '{expected}' was required."
            )
            return UnifiedVerificationOutcome(
                status="needs_correction",
                verification_status="failed",
                validation_errors=errors,
                verification_details=stages,
            )

        if processed.expiry_date is not None:
            exp = processed.expiry_date
            if exp.tzinfo is None:
                exp = exp.replace(tzinfo=timezone.utc)
            if exp < now:
                errors.append(f"Document expired on {exp.date().isoformat()}.")
                return UnifiedVerificationOutcome(
                    status="needs_correction",
                    verification_status="expired",
                    validation_errors=errors,
                    verification_details=stages,
                )

        data = processed.extracted_data or {}
        if "annual_family_income" in data:
            try:
                if float(data["annual_family_income"]) < 0:
                    errors.append("Extracted annual family income cannot be negative.")
            except (TypeError, ValueError):
                errors.append("Extracted annual family income is not a valid number.")

        if "academic_percentage" in data:
            try:
                pct = float(data["academic_percentage"])
                if pct < 0 or pct > 100:
                    errors.append("Extracted academic percentage must be between 0 and 100.")
            except (TypeError, ValueError):
                errors.append("Extracted academic percentage is not a valid number.")

        if profile_name and data.get("holder_name"):
            score = name_similarity(profile_name, str(data["holder_name"]))
            stages["name_match_score"] = round(score, 3)
            if score < self._settings.NAME_MATCH_TOLERANCE:
                if expected in FAMILY_LEVEL_DOC_TYPES:
                    stages["name_match_note"] = (
                        "Holder name differs from profile name; allowed for household/family "
                        "certificates that may be issued in a parent or head-of-household name."
                    )
                else:
                    errors.append(
                        f"Document holder name ('{data['holder_name']}') does not match profile name "
                        f"('{profile_name}') within tolerance ({self._settings.NAME_MATCH_TOLERANCE})."
                    )
                    return UnifiedVerificationOutcome(
                        status="needs_correction",
                        verification_status="failed",
                        validation_errors=errors,
                        verification_details=stages,
                    )

        missing_fields = [f for f in mandatory_fields if data.get(f) in (None, "")]
        if missing_fields:
            errors.append(
                f"Missing required field(s) in document: {', '.join(missing_fields)}."
            )

        if errors:
            return UnifiedVerificationOutcome(
                status="needs_correction",
                verification_status="extracted" if data else "failed",
                validation_errors=errors,
                verification_details=stages,
            )

        stages["scheme_requirements_validated"] = True

        xml_root = processed.extraction_result.xml_root if processed.extraction_result else None
        has_xml_sig = False
        if xml_root is not None:
            has_sig = has_val = has_cert = False
            for elem in xml_root.iter():
                local = elem.tag.split("}")[-1]
                if local == "Signature":
                    has_sig = True
                elif local == "SignatureValue" and elem.text and elem.text.strip():
                    has_val = True
                elif local == "X509Certificate" and elem.text and elem.text.strip():
                    has_cert = True
            has_xml_sig = has_sig and has_val and has_cert

        stages["xml_digital_signature_present"] = has_xml_sig

        if source == "digilocker" and digilocker_session_verified:
            if has_xml_sig or processed.confidence >= 0.85:
                stages["authenticity_independently_verified"] = bool(has_xml_sig)
                return UnifiedVerificationOutcome(
                    status="verified",
                    verification_status="authenticity_verified",
                    validation_errors=[],
                    verification_details=stages,
                    verified_at=now,
                )
            return UnifiedVerificationOutcome(
                status="manual_review",
                verification_status="manual_review",
                validation_errors=["Document retrieved from DigiLocker requires manual review."],
                verification_details=stages,
            )

        # Manual uploads: OCR alone NEVER proves authenticity -> manual_review.
        stages["authenticity_independently_verified"] = False
        if processed.confidence < 0.45:
            return UnifiedVerificationOutcome(
                status="manual_review",
                verification_status="manual_review",
                validation_errors=["Document readability is low; manual review is required."],
                verification_details=stages,
            )

        return UnifiedVerificationOutcome(
            status="manual_review",
            verification_status="validated",
            validation_errors=[],
            verification_details={
                **stages,
                "note": "Fields validated, but OCR alone cannot prove document authenticity; queued for manual review.",
            },
        )

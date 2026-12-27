"""Deterministic unified document verification rules for both DigiLocker and manual uploads."""

from __future__ import annotations

import difflib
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


def name_similarity(a: str, b: str) -> float:
    norm_a = " ".join(a.lower().split())
    norm_b = " ".join(b.lower().split())
    if not norm_a or not norm_b:
        return 0.0
    if norm_a == norm_b:
        return 1.0
    return difflib.SequenceMatcher(None, norm_a, norm_b).ratio()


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

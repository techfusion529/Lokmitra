"""Sarvam Document AI v1 (sarvam-vision) schema-driven extraction for PDFs and Indic scans."""

from __future__ import annotations

import asyncio
import json
import re
from dataclasses import dataclass, field
from typing import Any, Optional

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient

_TERMINAL_STATES = {"completed", "partially_completed", "failed", "rejected"}

_DOC_SCHEMAS: dict[str, dict[str, Any]] = {
    "income_certificate": {
        "type": "object",
        "properties": {
            "holder_name": {"type": "string", "description": "Full name of the applicant/citizen/beneficiary (not parent unless sole name)"},
            "annual_family_income": {"type": "number", "description": "Total annual family income amount in INR as a plain number"},
            "domicile_state": {"type": "string", "description": "Indian State or Union Territory"},
            "district": {"type": "string", "description": "District or taluk/commune name"},
            "certificate_number": {"type": "string", "description": "Official certificate number"},
            "issued_at": {"type": "string", "description": "Date of issue"},
            "expiry_date": {"type": "string", "description": "Valid upto or expiry date if mentioned"},
        },
    },
    "academic_marksheet": {
        "type": "object",
        "properties": {
            "holder_name": {"type": "string", "description": "Full name of the student / candidate"},
            "board_or_institution": {"type": "string", "description": "Exam board, school, or university name"},
            "exam_name": {"type": "string", "description": "Exam name (e.g. SSLC / Class 10 / Class 12 / Degree)"},
            "total_marks": {"type": "number", "description": "Total marks obtained"},
            "max_marks": {"type": "number", "description": "Maximum possible marks"},
            "academic_percentage": {"type": "number", "description": "Overall percentage (0-100); compute from total/max if not printed"},
            "result_status": {"type": "string", "description": "PASS or FAIL or grade/division"},
            "board_state": {"type": "string", "description": "State of the education board only (NOT the student's domicile state)"},
            "issued_at": {"type": "string", "description": "Date or year of issue/passing"},
        },
    },
    "caste_certificate": {
        "type": "object",
        "properties": {
            "holder_name": {"type": "string", "description": "Full name of the applicant"},
            "category": {"type": "string", "description": "Social category (SC/ST/OBC/MBC/EWS/General)"},
            "community": {"type": "string", "description": "Specific caste/community name if printed"},
            "domicile_state": {"type": "string", "description": "Indian State or Union Territory"},
            "district": {"type": "string", "description": "District name"},
            "certificate_number": {"type": "string", "description": "Official certificate number"},
            "issued_at": {"type": "string", "description": "Date of issue"},
        },
    },
    "domicile_certificate": {
        "type": "object",
        "properties": {
            "holder_name": {"type": "string", "description": "Full name of the resident"},
            "domicile_state": {"type": "string", "description": "Indian State or Union Territory"},
            "district": {"type": "string", "description": "District name"},
            "certificate_number": {"type": "string", "description": "Official certificate number"},
            "issued_at": {"type": "string", "description": "Date of issue"},
            "expiry_date": {"type": "string", "description": "Valid upto date if present"},
        },
    },
    "bank_proof": {
        "type": "object",
        "properties": {
            "holder_name": {"type": "string", "description": "Account holder full name"},
            "bank_name": {"type": "string", "description": "Name of the bank"},
            "ifsc_code": {"type": "string", "description": "11-character IFSC code"},
            "masked_account_number": {"type": "string", "description": "Last 4 digits of account number only, e.g. XXXX1234"},
        },
    },
    "pan": {
        "type": "object",
        "properties": {
            "holder_name": {"type": "string", "description": "Cardholder full name (not father's name)"},
            "pan_number": {"type": "string", "description": "10-character PAN number"},
            "date_of_birth": {"type": "string", "description": "Date of birth"},
        },
    },
    "driving_licence": {
        "type": "object",
        "properties": {
            "holder_name": {"type": "string", "description": "Licence holder full name"},
            "dl_number": {"type": "string", "description": "Driving Licence number"},
            "domicile_state": {"type": "string", "description": "Issuing Indian State/UT"},
            "date_of_birth": {"type": "string", "description": "Date of birth"},
            "issued_at": {"type": "string", "description": "Date of issue"},
            "expiry_date": {"type": "string", "description": "Valid upto / expiry date"},
        },
    },
}

_DEFAULT_SCHEMA: dict[str, Any] = {
    "type": "object",
    "properties": {
        "holder_name": {"type": "string", "description": "Full name of the applicant or document holder"},
        "domicile_state": {"type": "string", "description": "Indian State or Union Territory"},
        "district": {"type": "string", "description": "District name"},
        "annual_family_income": {"type": "number", "description": "Annual income amount in INR if present"},
        "academic_percentage": {"type": "number", "description": "Percentage score if present"},
        "certificate_number": {"type": "string", "description": "Certificate or ID number"},
        "issued_at": {"type": "string", "description": "Date of issue"},
        "expiry_date": {"type": "string", "description": "Expiry or valid upto date"},
    },
}


def schema_for_document_type(doc_type_code: str) -> dict[str, Any]:
    key = (doc_type_code or "").lower().strip()
    if key == "driving_license":
        key = "driving_licence"
    return _DOC_SCHEMAS.get(key, _DEFAULT_SCHEMA)


@dataclass
class VisionExtractResult:
    extracted_text: str = ""
    structured_fields: dict[str, Any] = field(default_factory=dict)
    provider: str = "sarvam_doc_ai_v1"


def _mask_sensitive_fields(fields: dict[str, Any]) -> dict[str, Any]:
    cleaned: dict[str, Any] = {}
    for k, v in fields.items():
        if v is None or v == "":
            continue
        kl = k.lower()
        if "aadhaar" in kl or kl == "uid":
            digits = re.sub(r"\D", "", str(v))
            if len(digits) >= 4:
                cleaned["aadhaar_masked"] = f"XXXX-XXXX-{digits[-4:]}"
            continue
        if kl in {"account_number", "masked_account_number"}:
            digits = re.sub(r"\D", "", str(v))
            if len(digits) >= 4:
                cleaned["masked_account_number"] = f"XXXX{digits[-4:]}"
            continue
        cleaned[k] = v.strip() if isinstance(v, str) else v
    # Compute percentage from total_marks / max_marks when Sarvam omitted it
    if (
        "academic_percentage" not in cleaned
        and isinstance(cleaned.get("total_marks"), (int, float))
        and isinstance(cleaned.get("max_marks"), (int, float))
        and cleaned["max_marks"] > 0
    ):
        cleaned["academic_percentage"] = round(
            (float(cleaned["total_marks"]) / float(cleaned["max_marks"])) * 100.0, 2
        )
    return cleaned


class SarvamVisionService:
    """Submits documents to Sarvam Document AI v1 (/doc-ai/v1/job/extract) and polls results."""

    def __init__(
        self,
        settings: Settings,
        client: SarvamClient,
        poll_interval_seconds: float = 1.5,
        max_poll_attempts: int = 18,
    ) -> None:
        self._settings = settings
        self._client = client
        self._poll_interval = poll_interval_seconds
        self._max_polls = max_poll_attempts

    async def extract_structured(
        self,
        file_bytes: bytes,
        filename: str,
        content_type: str,
        doc_type_code: str,
    ) -> Optional[VisionExtractResult]:
        if not self._settings.SARVAM_VISION_ENABLED or not self._client.is_configured or not file_bytes:
            return None

        schema = schema_for_document_type(doc_type_code)
        instructions = (
            "Read printed and handwritten text carefully. "
            "Never return form labels like 'OF THE CANDIDATE' as holder_name. "
            "For academic marksheets, never populate domicile_state from the education board or school location. "
            "Never return full 12-digit Aadhaar numbers. "
            "Normalize numbers as plain numeric values."
        )
        endpoint = self._settings.SARVAM_VISION_ENDPOINT.strip()
        if endpoint == "/document-intelligence/extract" or not endpoint:
            endpoint = "/doc-ai/v1/job/extract"
        submit = await self._client.post_multipart(
            path=endpoint,
            files={"file": (filename or "document.pdf", file_bytes, content_type or "application/pdf")},
            data={
                "schema": json.dumps(schema),
                "instructions": instructions,
            },
        )
        job_id = str(submit.get("job_id") or submit.get("id") or "").strip()
        if not job_id:
            return None

        terminal_status = str(submit.get("status") or "").lower()
        for _ in range(self._max_polls):
            if terminal_status in _TERMINAL_STATES:
                break
            await asyncio.sleep(self._poll_interval)
            st = await self._client.get_json(f"/doc-ai/v1/job/{job_id}/status")
            terminal_status = str(st.get("status") or "").lower()

        if terminal_status not in {"completed", "partially_completed"}:
            return None

        results = await self._client.get_json(f"/doc-ai/v1/job/{job_id}/results")
        raw_result = results.get("result")
        if not isinstance(raw_result, dict):
            return None

        fields = _mask_sensitive_fields(raw_result)
        if not fields:
            return None
        return VisionExtractResult(
            extracted_text="\n".join(f"{k}: {v}" for k, v in fields.items()),
            structured_fields=fields,
            provider="sarvam_doc_ai_v1",
        )

    async def extract_text(
        self,
        file_bytes: bytes,
        filename: str,
        content_type: str,
        language_code: Optional[str] = None,
    ) -> Optional[VisionExtractResult]:
        _ = language_code
        return await self.extract_structured(
            file_bytes=file_bytes,
            filename=filename,
            content_type=content_type,
            doc_type_code="generic",
        )

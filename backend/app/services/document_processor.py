"""Pluggable unified document processing service for manual uploads and DigiLocker documents."""

from __future__ import annotations

import io
import json
import re
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Optional, Protocol

from pypdf import PdfReader

from app.core.config import Settings
from app.integrations.sandbox_digilocker.capabilities import normalize_document_type
from app.integrations.sandbox_digilocker.exceptions import InvalidDocumentFileError
from app.services.document_extraction import (
    DocumentExtractionService,
    ExtractionResult,
    validate_file_safety,
)

_DOC_TYPE_KEYWORDS: dict[str, tuple[str, ...]] = {
    "aadhaar": ("aadhaar", "uidai", "unique identification", "offlinepaperlesskyc"),
    "pan": ("permanent account number", "income tax department", "e-pan", "incometaxindia", "pan verification"),
    "driving_licence": ("driving licence", "driving license", "transport department", "parivahan", "sarathi", "morth", "dl no"),
    "income_certificate": ("income certificate", "annual income", "annual family income"),
    "domicile_certificate": ("domicile", "residence certificate", "permanent resident"),
    "caste_certificate": ("caste certificate", "scheduled caste", "scheduled tribe", "obc"),
    "academic_marksheet": ("marksheet", "percentage", "marks", "board of secondary", "higher secondary"),
    "bank_proof": ("passbook", "ifsc", "account number", "cancelled cheque", "bank statement"),
    "enrollment_proof": ("bonafide", "enrollment", "admission certificate"),
    "land_record": ("khatauni", "khasra", "land record", "land ownership"),
    "ration_card": ("ration card", "nfsa", "bpl", "apl"),
}

_PAN_REGEX = re.compile(r"\b([A-Z]{5}[0-9]{4}[A-Z])\b")


@dataclass
class ProcessedDocumentResult:
    detected_format: str
    detected_mime_type: str
    identified_doc_type: Optional[str]
    extracted_data: dict[str, Any] = field(default_factory=dict)
    confidence: float = 0.0
    expiry_date: Optional[datetime] = None
    warnings: list[str] = field(default_factory=list)
    extraction_result: Optional[ExtractionResult] = None
    provider: str = "lokmitra_default_processor"


class DocumentProcessor(Protocol):
    async def process_bytes(
        self,
        data: bytes,
        filename: str,
        declared_content_type: str,
        expected_document_type: str,
        source_reference: str = "manual_upload",
    ) -> ProcessedDocumentResult:
        ...

    async def process_structured_payload(
        self,
        payload: dict[str, Any],
        expected_document_type: str,
    ) -> ProcessedDocumentResult:
        ...


def detect_magic_format(data: bytes) -> Optional[str]:
    """Identify actual file format using content magic bytes, NOT extension or MIME header."""
    if not data:
        return None
    if data.find(b"%PDF-", 0, 1024) >= 0:
        return "pdf"
    if data.startswith(b"\xff\xd8\xff"):
        return "jpg"
    if data.startswith(b"\x89PNG\r\n\x1a\n"):
        return "png"
    if len(data) >= 12 and data.startswith(b"RIFF") and data[8:12] == b"WEBP":
        return "webp"
    if len(data) >= 12 and data[4:8] == b"ftyp" and data[8:12] in {b"heic", b"heix", b"hevc", b"mif1", b"avif"}:
        return "heic"
    stripped = data.lstrip()
    if stripped.startswith(b"<") and (b"<?xml" in stripped[:64].lower() or b">" in stripped[:256]):
        return "xml"
    if stripped.startswith(b"{"):
        return "json"
    return None


_EXPECTED_STRONG_FIELDS: dict[str, tuple[str, ...]] = {
    "income_certificate": ("annual_family_income",),
    "academic_marksheet": ("academic_percentage", "total_marks", "exam_name"),
    "caste_certificate": ("category", "community"),
    "domicile_certificate": ("domicile_state",),
    "pan": ("pan_number",),
    "driving_licence": ("dl_number",),
    "aadhaar": ("masked_aadhaar", "aadhaar_masked"),
    "bank_proof": ("ifsc_code", "masked_account_number"),
}


def identify_document_type(text: str) -> Optional[str]:
    lower = (text or "").lower()
    if not lower.strip():
        return None
    for doc_type, keywords in _DOC_TYPE_KEYWORDS.items():
        for kw in keywords:
            if re.search(rf"\b{re.escape(kw)}\b", lower):
                return doc_type
    return None


def _extract_raw_text_for_classification(data: bytes, fmt: str) -> str:
    if fmt == "pdf":
        try:
            pdf_offset = data.find(b"%PDF-", 0, 1024)
            pdf_view = data[pdf_offset:] if pdf_offset > 0 else data
            reader = PdfReader(io.BytesIO(pdf_view), strict=False)
            return "\n".join((page.extract_text() or "") for page in reader.pages[:5])
        except Exception:
            return ""
    if fmt in {"xml", "json"}:
        return data[:16384].decode("utf-8", errors="ignore")
    return ""


class DefaultDocumentProcessor:
    """Validates actual file contents and extracts normalized fields using DocumentExtractionService."""

    def __init__(self, settings: Settings, vision_service: Optional[Any] = None) -> None:
        self._settings = settings
        self._extractor = DocumentExtractionService(
            sarvam_api_key=settings.SARVAM_API_KEY,
            sarvam_base_url=settings.SARVAM_BASE_URL,
            max_bytes=settings.MAX_DOCUMENT_BYTES,
            vision_service=vision_service,
        )

    async def process_bytes(
        self,
        data: bytes,
        filename: str,
        declared_content_type: str,
        expected_document_type: str,
        source_reference: str = "manual_upload",
    ) -> ProcessedDocumentResult:
        _ = filename
        _ = declared_content_type
        canonical_expected = normalize_document_type(expected_document_type)

        if not data:
            raise InvalidDocumentFileError("Uploaded file is empty.")
        if len(data) > self._settings.MAX_DOCUMENT_BYTES:
            limit_mb = self._settings.MAX_DOCUMENT_BYTES // (1024 * 1024)
            raise InvalidDocumentFileError(f"File exceeds the maximum allowed size ({limit_mb} MB).")

        detected_fmt = detect_magic_format(data)
        allowed = set(self._settings.allowed_upload_format_list)
        if detected_fmt is None:
            raise InvalidDocumentFileError(
                "Unsupported or corrupted file content. Upload a valid PDF, JPG, JPEG, or PNG."
            )
        if detected_fmt in {"webp", "heic"}:
            raise InvalidDocumentFileError(
                f"This image is in {detected_fmt.upper()} format, which is not supported yet. Please upload a PDF, JPG, or PNG."
            )
        if detected_fmt in {"jpg", "jpeg"} and not ({"jpg", "jpeg"} & allowed):
            raise InvalidDocumentFileError("JPEG images are not permitted by server configuration.")
        if detected_fmt not in {"jpg", "jpeg", "xml", "json"} and detected_fmt not in allowed:
            raise InvalidDocumentFileError(
                f"File format '{detected_fmt}' is not allowed. Accepted: {', '.join(sorted(allowed))}."
            )

        if detected_fmt == "pdf":
            pdf_offset = data.find(b"%PDF-", 0, 1024)
            if pdf_offset > 0:
                data = data[pdf_offset:]

        mime_map = {
            "pdf": "application/pdf",
            "jpg": "image/jpeg",
            "jpeg": "image/jpeg",
            "png": "image/png",
            "xml": "application/xml",
            "json": "application/json",
        }
        detected_mime = mime_map[detected_fmt]

        validated_fmt, validated_mime = validate_file_safety(
            file_bytes=data,
            declared_format=detected_fmt,
            mime_type=detected_mime,
            max_bytes=self._settings.MAX_DOCUMENT_BYTES,
        )

        extraction = await self._extractor.extract(
            file_bytes=data,
            declared_format=validated_fmt,
            mime_type=validated_mime,
            doc_type_code=canonical_expected,
            source_reference=source_reference,
        )

        raw_text = _extract_raw_text_for_classification(data, validated_fmt)
        identified = identify_document_type(raw_text)

        fields = dict(extraction.extracted_fields)
        if canonical_expected == "pan" and "pan_number" not in fields:
            pan_match = _PAN_REGEX.search(raw_text.upper())
            if pan_match:
                fields["pan_number"] = pan_match.group(1)

        if "aadhaar_number" in fields:
            digits = re.sub(r"\D", "", str(fields["aadhaar_number"]))
            if len(digits) == 12:
                fields["aadhaar_masked"] = f"XXXX-XXXX-{digits[-4:]}"
            fields.pop("aadhaar_number", None)

        # If structured extraction already recovered strong fields matching the expected
        # document type (e.g. annual_family_income on an Income Certificate that mentions
        # a supporting ration card), do not falsely reject it as a type mismatch.
        strong_keys = _EXPECTED_STRONG_FIELDS.get(canonical_expected, ())
        if identified and identified != canonical_expected and any(fields.get(k) not in (None, "") for k in strong_keys):
            identified = canonical_expected

        return ProcessedDocumentResult(
            detected_format=detected_fmt,
            detected_mime_type=detected_mime,
            identified_doc_type=identified,
            extracted_data=fields,
            confidence=extraction.confidence,
            expiry_date=extraction.expiry_date,
            warnings=list(extraction.warnings),
            extraction_result=extraction,
            provider="lokmitra_default_processor",
        )

    async def process_structured_payload(
        self,
        payload: dict[str, Any],
        expected_document_type: str,
    ) -> ProcessedDocumentResult:
        canonical_expected = normalize_document_type(expected_document_type)
        fields: dict[str, Any] = {}
        warnings: list[str] = []

        def _pick(*keys: str) -> Any:
            for k in keys:
                if k in payload and payload[k] not in (None, ""):
                    return payload[k]
            return None

        if (name := _pick("name", "holder_name", "full_name", "fullName")):
            fields["holder_name"] = str(name).strip()
        if (dob := _pick("dob", "date_of_birth", "dateOfBirth")):
            fields["dob"] = str(dob).strip()
        if (gender := _pick("gender")):
            fields["gender"] = str(gender).strip()
        if (state := _pick("state", "domicile_state")):
            fields["domicile_state"] = str(state).strip()
        if canonical_expected == "pan" and (pan := _pick("pan", "pan_number", "id_number")):
            fields["pan_number"] = str(pan).strip().upper()
        if (raw_aadhaar := _pick("uid", "aadhaar_number", "masked_aadhaar", "aadhaar")):
            digits = re.sub(r"\D", "", str(raw_aadhaar))
            if len(digits) >= 4:
                fields["aadhaar_masked"] = f"XXXX-XXXX-{digits[-4:]}"

        expiry_dt: Optional[datetime] = None
        if (exp_raw := _pick("expiry_date", "valid_upto", "validUpto", "expiryDate")):
            try:
                expiry_dt = datetime.fromisoformat(str(exp_raw).replace("Z", "+00:00"))
                if expiry_dt.tzinfo is None:
                    expiry_dt = expiry_dt.replace(tzinfo=timezone.utc)
            except ValueError:
                warnings.append(f"Unparseable expiry date: {exp_raw}")

        extraction_res: Optional[ExtractionResult] = None
        xml_content = _pick("xml", "xml_content")
        if isinstance(xml_content, str) and xml_content.strip().startswith("<"):
            extraction_res = await self._extractor.extract(
                file_bytes=xml_content.encode("utf-8"),
                declared_format="xml",
                mime_type="application/xml",
                doc_type_code=canonical_expected,
                source_reference="digilocker",
            )
            for k, v in extraction_res.extracted_fields.items():
                fields.setdefault(k, v)
            if expiry_dt is None and extraction_res.expiry_date is not None:
                expiry_dt = extraction_res.expiry_date
            warnings.extend(extraction_res.warnings)

        if not fields and isinstance(payload, dict):
            raw_json_bytes = json.dumps(payload).encode("utf-8")
            extraction_res = await self._extractor.extract(
                file_bytes=raw_json_bytes,
                declared_format="json",
                mime_type="application/json",
                doc_type_code=canonical_expected,
                source_reference="digilocker",
            )
            fields.update(extraction_res.extracted_fields)

        return ProcessedDocumentResult(
            detected_format="xml" if xml_content else "json",
            detected_mime_type="application/xml" if xml_content else "application/json",
            identified_doc_type=canonical_expected,
            extracted_data=fields,
            confidence=0.9 if fields else 0.25,
            expiry_date=expiry_dt,
            warnings=warnings or ([] if fields else ["No structured fields could be extracted from DigiLocker response."]),
            extraction_result=extraction_res,
            provider="sandbox_structured_processor",
        )

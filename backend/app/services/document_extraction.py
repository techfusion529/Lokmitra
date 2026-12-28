"""Stage 1 (File Validation) and Stage 2 (Information Extraction & Normalization) pipeline."""

from __future__ import annotations

import io
import json
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from datetime import datetime, timezone
from typing import Any, Optional

from pypdf import PdfReader

from app.core.security import mask_pii
from app.integrations.sandbox_digilocker.exceptions import InvalidDocumentFileError as FileValidationError

ALLOWED_MIME_TYPES = {
    "application/pdf",
    "application/xml",
    "text/xml",
    "application/json",
    "image/jpeg",
    "image/png",
}

_INDIAN_STATES = [
    "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh",
    "Delhi", "Goa", "Gujarat", "Haryana", "Himachal Pradesh", "Jharkhand",
    "Karnataka", "Kerala", "Madhya Pradesh", "Maharashtra", "Manipur",
    "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Puducherry", "Punjab",
    "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura",
    "Uttar Pradesh", "Uttarakhand", "West Bengal", "Jammu and Kashmir", "Ladakh",
]

# Documents whose issuing authority / board location must NOT be treated as the citizen's domicile_state.
NON_DOMICILE_DOC_TYPES = {
    "academic_marksheet",
    "marksheet",
    "pan",
    "bank_proof",
    "school_enrollment",
}

_DISALLOWED_XML_MARKERS = (b"<!DOCTYPE", b"<!ENTITY")


@dataclass
class ExtractionResult:
    validated_format: str
    mime_type: str
    extracted_fields: dict[str, Any] = field(default_factory=dict)
    raw_text_length: int = 0
    confidence: float = 0.0
    source_reference: str = ""
    warnings: list[str] = field(default_factory=list)
    xml_root: Optional[ET.Element] = None
    issued_at: Optional[datetime] = None
    expiry_date: Optional[datetime] = None


def validate_file_safety(
    file_bytes: bytes,
    declared_format: str,
    mime_type: str,
    max_bytes: int = 10 * 1024 * 1024,
) -> tuple[str, str]:
    """Validate file size, MIME type, magic bytes, and structural integrity."""
    if not file_bytes:
        raise FileValidationError("Document file is empty.")
    if len(file_bytes) > max_bytes:
        raise FileValidationError(f"Document exceeds maximum allowed size ({max_bytes} bytes).")

    fmt = declared_format.lower().strip()
    clean_mime = mime_type.split(";")[0].strip().lower()

    if clean_mime and clean_mime != "application/octet-stream" and clean_mime not in ALLOWED_MIME_TYPES:
        raise FileValidationError(f"Unsupported document MIME type: {clean_mime}.")

    if fmt == "pdf" or clean_mime == "application/pdf":
        pdf_offset = file_bytes.find(b"%PDF-", 0, 1024)
        if pdf_offset < 0:
            raise FileValidationError("File header does not match a valid PDF document.")
        pdf_view = file_bytes[pdf_offset:] if pdf_offset > 0 else file_bytes
        try:
            reader = PdfReader(io.BytesIO(pdf_view), strict=False)
            if reader.is_encrypted:
                raise FileValidationError(
                    "This PDF is password-protected. Please upload an unlocked PDF or a clear photo instead."
                )
            if len(reader.pages) == 0:
                raise FileValidationError("PDF document contains no pages.")
        except FileValidationError:
            raise
        except Exception as exc:
            raise FileValidationError("Malformed or unreadable PDF document.") from exc
        return "pdf", "application/pdf"

    if fmt == "xml" or clean_mime in {"application/xml", "text/xml"}:
        upper_head = file_bytes[:4096].upper()
        for marker in _DISALLOWED_XML_MARKERS:
            if marker.upper() in upper_head:
                raise FileValidationError("XML document contains disallowed DTD/ENTITY declarations.")
        try:
            ET.fromstring(file_bytes)
        except ET.ParseError as exc:
            raise FileValidationError("Malformed XML document.") from exc
        return "xml", "application/xml"

    if fmt == "json" or clean_mime == "application/json":
        try:
            parsed = json.loads(file_bytes.decode("utf-8"))
            if not isinstance(parsed, (dict, list)):
                raise FileValidationError("JSON document must be an object or array.")
        except FileValidationError:
            raise
        except Exception as exc:
            raise FileValidationError("Malformed JSON document.") from exc
        return "json", "application/json"

    if fmt in {"jpg", "jpeg"} or clean_mime == "image/jpeg":
        if not file_bytes.startswith(b"\xff\xd8\xff"):
            raise FileValidationError("File header does not match a valid JPEG image.")
        return "jpeg", "image/jpeg"

    if fmt == "png" or clean_mime == "image/png":
        if not file_bytes.startswith(b"\x89PNG\r\n\x1a\n"):
            raise FileValidationError("File header does not match a valid PNG image.")
        return "png", "image/png"

    raise FileValidationError(f"Unsupported document format: {declared_format}.")


class DocumentExtractionService:
    """Extracts and normalizes eligibility facts from PDF, XML, JSON, or Sarvam Vision OCR."""

    def __init__(
        self,
        sarvam_api_key: str = "",
        sarvam_base_url: str = "https://api.sarvam.ai",
        max_bytes: int = 10 * 1024 * 1024,
        vision_service: Optional[Any] = None,
    ) -> None:
        self.sarvam_api_key = sarvam_api_key.strip()
        self.sarvam_base_url = sarvam_base_url.rstrip("/")
        self.max_bytes = max_bytes
        self._vision_service = vision_service

    async def extract(
        self,
        file_bytes: bytes,
        declared_format: str,
        mime_type: str,
        doc_type_code: str,
        source_reference: str = "manual_upload",
    ) -> ExtractionResult:
        validated_fmt, validated_mime = validate_file_safety(
            file_bytes=file_bytes,
            declared_format=declared_format,
            mime_type=mime_type,
            max_bytes=self.max_bytes,
        )

        if validated_fmt == "xml":
            return self._extract_from_xml(file_bytes, validated_mime, doc_type_code, source_reference)

        if validated_fmt == "json":
            return self._extract_from_json(file_bytes, validated_mime, doc_type_code, source_reference)

        if validated_fmt == "pdf":
            return await self._extract_from_pdf(file_bytes, validated_mime, doc_type_code, source_reference)

        return await self._extract_from_image(file_bytes, validated_fmt, validated_mime, doc_type_code, source_reference)

    def _extract_from_xml(
        self,
        file_bytes: bytes,
        mime_type: str,
        doc_type_code: str,
        source_reference: str,
    ) -> ExtractionResult:
        root = ET.fromstring(file_bytes)
        text_chunks: list[str] = []
        fields: dict[str, Any] = {}
        person_name: Optional[str] = None
        address_state: Optional[str] = None
        skip_name_tags = {"certificate", "document", "issuedby", "organization", "org", "docdetails", "digilocker"}
        skip_name_markers = (
            "verification record", "driving license", "driving licence", "pan card",
            "aadhaar", "certificate", "ministry", "department", "income tax",
            "transport", "government of india", "unique identification",
        )

        # Track ancestor tag so IssuedBy/Organization addresses (e.g. "New Delhi" HQ)
        # are never mistaken for the citizen's domicile_state or holder_name.
        def _walk(elem: ET.Element, in_issuer: bool) -> None:
            nonlocal person_name, address_state
            tag = elem.tag.split("}")[-1].lower()
            now_issuer = in_issuer or tag in {"issuedby", "organization", "org"}

            for attr_key, attr_val in elem.attrib.items():
                val = attr_val.strip()
                if not val:
                    continue
                ak = attr_key.lower()
                if ak in {"name", "fullname"} and not now_issuer and tag not in skip_name_tags:
                    if not any(m in val.lower() for m in skip_name_markers):
                        if tag == "person" and not person_name:
                            person_name = _normalize_name(val)
                        elif "holder_name" not in fields:
                            fields["holder_name"] = _normalize_name(val)
                elif ak == "state" and not now_issuer:
                    if tag in {"address", "poa"} and not address_state:
                        address_state = _normalize_state(val)
                    elif "domicile_state" not in fields:
                        fields["domicile_state"] = _normalize_state(val)
                elif ak in {"dist", "district"} and not now_issuer and "district" not in fields:
                    fields["district"] = val.strip()
                elif ak in {"dob", "dateofbirth"} and "date_of_birth" not in fields:
                    fields["date_of_birth"] = val
                elif ak == "uid" and "masked_aadhaar" not in fields:
                    fields["masked_aadhaar"] = _mask_to_last4(val)
                elif ak == "gender" and "gender" not in fields:
                    fields["gender"] = val
                elif ak in {"co", "careof", "care_of", "c_o", "fathername", "father_name", "father", "relativename", "guardian", "so", "do", "wo"} and not now_issuer and "father_name" not in fields:
                    cleaned_co = re.sub(
                        r"^(?:S/O|D/O|W/O|C/O|S/D/W|Son\s+of|Daughter\s+of|Wife\s+of|Care\s+of)[:\s.-]*",
                        "",
                        val,
                        flags=re.IGNORECASE,
                    ).strip(" ,.-")
                    if cleaned_co:
                        fields["father_name"] = _normalize_name(cleaned_co)
                elif ak in {"income", "annualincome"}:
                    parsed = _parse_amount(val)
                    if parsed is not None:
                        fields["annual_family_income"] = parsed
                elif ak in {"percentage", "marks", "percent"}:
                    parsed_pct = _parse_percentage(val)
                    if parsed_pct is not None:
                        fields["academic_percentage"] = parsed_pct
                if not now_issuer:
                    text_chunks.append(f"{tag}:{attr_key}={val}")

            if elem.text and elem.text.strip():
                val = elem.text.strip()
                if not now_issuer:
                    text_chunks.append(f"{tag}={val}")
                if tag in {"income", "annualincome", "annual_family_income"}:
                    parsed = _parse_amount(val)
                    if parsed is not None:
                        fields["annual_family_income"] = parsed
                elif tag in {"domicilestate", "domicile_state", "state"} and not now_issuer:
                    fields["domicile_state"] = _normalize_state(val)
                elif tag in {"percentage", "academic_percentage", "academicpercentage", "markspercentage"}:
                    parsed_pct = _parse_percentage(val)
                    if parsed_pct is not None:
                        fields["academic_percentage"] = parsed_pct
                elif tag in {"category", "caste"}:
                    fields["category"] = val.upper()
                elif tag in {"expirydate", "validupto", "valid_upto"}:
                    fields["expiry_date"] = val
                elif tag in {"issuedate", "issued_at", "dateofissue"}:
                    fields["issued_at"] = val
                elif tag in {"number", "licencenumber", "licensenumber", "dlnumber"} and doc_type_code in {"driving_licence", "driving_license"}:
                    fields.setdefault("dl_number", re.sub(r"\s+", "", val).upper())
                elif tag in {"co", "careof", "care_of", "c_o", "fathername", "father_name", "father", "relativename", "guardian", "so", "do", "wo"} and not now_issuer and "father_name" not in fields:
                    cleaned_co = re.sub(
                        r"^(?:S/O|D/O|W/O|C/O|S/D/W|Son\s+of|Daughter\s+of|Wife\s+of|Care\s+of)[:\s.-]*",
                        "",
                        val,
                        flags=re.IGNORECASE,
                    ).strip(" ,.-")
                    if cleaned_co:
                        fields["father_name"] = _normalize_name(cleaned_co)
                elif tag in {"pht", "photo"} and doc_type_code == "aadhaar" and not now_issuer and "photo_data_url" not in fields:
                    # Extract UIDAI e-Aadhaar embedded base64 JPEG/PNG portrait safely (size-capped, never logged)
                    b64_clean = re.sub(r"\s+", "", val)
                    if 200 <= len(b64_clean) <= 350_000:
                        mime_img = "image/png" if b64_clean.startswith("iVBOR") else "image/jpeg"
                        fields["photo_data_url"] = f"data:{mime_img};base64,{b64_clean}"

            for child in elem:
                _walk(child, now_issuer)

        _walk(root, False)
        if person_name:
            fields["holder_name"] = person_name
        if address_state:
            fields["domicile_state"] = address_state

        joined = "\n".join(text_chunks)
        if doc_type_code == "aadhaar" and "father_name" not in fields:
            co_match = re.search(
                r"\b(?:S/O|D/O|W/O|C/O|Son\s+of|Daughter\s+of|Wife\s+of|Care\s+of)[:\s.-]+([A-Za-z][A-Za-z .]{1,60})",
                joined,
                re.IGNORECASE,
            )
            if co_match:
                cleaned_co = _clean_extracted_name(co_match.group(1))
                if cleaned_co:
                    fields["father_name"] = cleaned_co
        # Never infer domicile_state from issuer HQ text on DigiLocker PAN/DL XMLs;
        # instead derive DL issuing state from the standard 2-letter Indian RTO code prefix.
        skip_state_scan = doc_type_code in {"pan", "driving_licence", "driving_license"}
        fields = _merge_text_heuristics(fields, joined, doc_type_code, scan_state_from_text=not skip_state_scan)
        if doc_type_code in {"driving_licence", "driving_license"} and "domicile_state" not in fields:
            dl_num = str(fields.get("dl_number") or root.attrib.get("number") or "").strip().upper()
            rto_state = _RTO_STATE_MAP.get(dl_num[:2])
            if rto_state:
                fields["domicile_state"] = rto_state
        return ExtractionResult(
            validated_format="xml",
            mime_type=mime_type,
            extracted_fields=fields,
            raw_text_length=len(joined),
            confidence=0.92 if fields else 0.35,
            source_reference=source_reference,
            xml_root=root,
            issued_at=_parse_iso_or_indian_date(fields.get("issued_at")),
            expiry_date=_parse_iso_or_indian_date(fields.get("expiry_date")),
        )

    def _extract_from_json(
        self,
        file_bytes: bytes,
        mime_type: str,
        doc_type_code: str,
        source_reference: str,
    ) -> ExtractionResult:
        raw = json.loads(file_bytes.decode("utf-8"))
        fields: dict[str, Any] = {}
        flat_parts: list[str] = []
        if isinstance(raw, dict):
            for k, v in raw.items():
                if v is None:
                    continue
                flat_parts.append(str(v))
        flat_text = "\n".join(flat_parts) if flat_parts else json.dumps(raw, ensure_ascii=False)
        if isinstance(raw, dict):
            for k, v in raw.items():
                if v is None:
                    continue
                kl = k.lower()
                if kl in {"name", "holder_name", "full_name"}:
                    fields["holder_name"] = _normalize_name(str(v))
                elif kl in {"domicile_state", "state"}:
                    if doc_type_code.lower().strip() in NON_DOMICILE_DOC_TYPES:
                        fields["board_state" if "marksheet" in doc_type_code.lower() else "issuing_state"] = _normalize_state(str(v))
                    else:
                        fields["domicile_state"] = _normalize_state(str(v))
                elif kl in {"annual_family_income", "annual_income", "income"}:
                    amt = _parse_amount(str(v))
                    if amt is not None:
                        fields["annual_family_income"] = amt
                elif kl in {"academic_percentage", "percentage", "marks_percentage"}:
                    pct = _parse_percentage(str(v))
                    if pct is not None:
                        fields["academic_percentage"] = pct
                elif kl in {"category", "caste_category"}:
                    fields["category"] = str(v).strip().upper()
                elif kl == "district":
                    fields["district"] = str(v).strip()
                elif kl in {"expiry_date", "valid_upto"}:
                    fields["expiry_date"] = str(v).strip()
                elif kl in {"issued_at", "issue_date"}:
                    fields["issued_at"] = str(v).strip()
        skip_state_scan = doc_type_code.lower().strip() in (NON_DOMICILE_DOC_TYPES | {"driving_licence", "driving_license"})
        fields = _merge_text_heuristics(fields, flat_text, doc_type_code, scan_state_from_text=not skip_state_scan)
        return ExtractionResult(
            validated_format="json",
            mime_type=mime_type,
            extracted_fields=fields,
            raw_text_length=len(flat_text),
            confidence=0.90 if fields else 0.30,
            source_reference=source_reference,
            issued_at=_parse_iso_or_indian_date(fields.get("issued_at")),
            expiry_date=_parse_iso_or_indian_date(fields.get("expiry_date")),
        )

    async def _extract_from_pdf(
        self,
        file_bytes: bytes,
        mime_type: str,
        doc_type_code: str,
        source_reference: str,
    ) -> ExtractionResult:
        warnings: list[str] = []
        text_parts: list[str] = []
        try:
            pdf_offset = file_bytes.find(b"%PDF-", 0, 1024)
            pdf_view = file_bytes[pdf_offset:] if pdf_offset > 0 else file_bytes
            reader = PdfReader(io.BytesIO(pdf_view), strict=False)
            for page in reader.pages[:10]:
                extracted = page.extract_text() or ""
                if extracted.strip():
                    text_parts.append(extracted)
        except Exception:
            warnings.append("PDF text layer extraction failed; OCR may be required.")

        raw_text = "\n".join(text_parts).strip()
        is_non_domicile = doc_type_code.lower().strip() in NON_DOMICILE_DOC_TYPES
        fields = _merge_text_heuristics({}, raw_text, doc_type_code, scan_state_from_text=not is_non_domicile)

        # Always run Sarvam Document AI v1 for PDFs so handwritten/scanned PDFs with partial
        # embedded OCR layers (e.g. Adobe Scan) get complete structured field extraction.
        if self._vision_service or self.sarvam_api_key:
            ai_res = await self._call_sarvam_doc_ai(file_bytes, "document.pdf", "application/pdf", doc_type_code)
            if ai_res is not None:
                if ai_res.structured_fields:
                    for k, v in ai_res.structured_fields.items():
                        if v not in (None, ""):
                            if k == "domicile_state" and is_non_domicile:
                                target_key = "board_state" if "marksheet" in doc_type_code.lower() else "issuing_state"
                                fields[target_key] = v
                            else:
                                fields[k] = v
                    warnings.append("Extracted via Sarvam Document AI v1 (sarvam-vision).")
                elif ai_res.extracted_text and not raw_text:
                    raw_text = ai_res.extracted_text
                    fields = _merge_text_heuristics(fields, raw_text, doc_type_code, scan_state_from_text=not is_non_domicile)
                    warnings.append("Extracted via Sarvam Document AI v1 (sarvam-vision).")

        if not raw_text and not fields:
            warnings.append("No selectable text found in PDF; manual review recommended.")
            confidence = 0.0
        elif fields:
            confidence = 0.90 if _has_strong_doc_match(doc_type_code, fields) else 0.78
        else:
            confidence = 0.40
            warnings.append("Text extracted but no structured eligibility fields matched.")

        return ExtractionResult(
            validated_format="pdf",
            mime_type=mime_type,
            extracted_fields=fields,
            raw_text_length=len(raw_text),
            confidence=confidence,
            source_reference=source_reference,
            warnings=warnings,
            issued_at=_parse_iso_or_indian_date(fields.get("issued_at")),
            expiry_date=_parse_iso_or_indian_date(fields.get("expiry_date")),
        )

    async def _extract_from_image(
        self,
        file_bytes: bytes,
        fmt: str,
        mime_type: str,
        doc_type_code: str,
        source_reference: str,
    ) -> ExtractionResult:
        raw_text = ""
        fields: dict[str, Any] = {}
        if self._vision_service or self.sarvam_api_key:
            ai_res = await self._call_sarvam_doc_ai(file_bytes, f"upload.{fmt}", mime_type, doc_type_code)
            if ai_res is not None:
                if ai_res.structured_fields:
                    fields.update(ai_res.structured_fields)
                raw_text = ai_res.extracted_text or ""

        if not raw_text and not fields:
            return ExtractionResult(
                validated_format=fmt,
                mime_type=mime_type,
                extracted_fields={},
                raw_text_length=0,
                confidence=0.0,
                source_reference=source_reference,
                warnings=["Image uploaded without OCR text; manual review required."],
            )

        is_non_domicile = doc_type_code.lower().strip() in NON_DOMICILE_DOC_TYPES
        if raw_text:
            fields = _merge_text_heuristics(fields, raw_text, doc_type_code, scan_state_from_text=not is_non_domicile)
        if is_non_domicile and "domicile_state" in fields:
            board_val = fields.pop("domicile_state")
            fields.setdefault("board_state" if "marksheet" in doc_type_code.lower() else "issuing_state", board_val)
        return ExtractionResult(
            validated_format=fmt,
            mime_type=mime_type,
            extracted_fields=fields,
            raw_text_length=len(raw_text),
            confidence=0.82 if fields else 0.35,
            source_reference=source_reference,
            warnings=["Extracted via Sarvam Document AI v1; authenticity requires independent verification."],
            issued_at=_parse_iso_or_indian_date(fields.get("issued_at")),
            expiry_date=_parse_iso_or_indian_date(fields.get("expiry_date")),
        )

    async def _call_sarvam_doc_ai(
        self, file_bytes: bytes, filename: str, content_type: str, doc_type_code: str
    ) -> Optional[Any]:
        if self._vision_service is not None:
            try:
                if hasattr(self._vision_service, "extract_structured"):
                    return await self._vision_service.extract_structured(file_bytes, filename, content_type, doc_type_code)
                return await self._vision_service.extract_text(file_bytes, filename, content_type)
            except Exception:
                return None
        if not self.sarvam_api_key:
            return None
        try:
            from app.core.config import get_settings
            from app.integrations.sarvam.client import SarvamClient
            from app.integrations.sarvam.vision import SarvamVisionService

            base_settings = get_settings().model_copy(
                update={
                    "SARVAM_API_KEY": self.sarvam_api_key,
                    "SARVAM_BASE_URL": self.sarvam_base_url,
                }
            )
            vision = SarvamVisionService(base_settings, SarvamClient(base_settings))
            return await vision.extract_structured(file_bytes, filename, content_type, doc_type_code)
        except Exception:
            return None


def _normalize_name(name: str) -> str:
    return re.sub(r"\s+", " ", mask_pii(name)).strip()


def _normalize_state(raw: str) -> str:
    cleaned = raw.strip()
    for state in _INDIAN_STATES:
        if state.lower() == cleaned.lower():
            return state
    return cleaned


def _mask_to_last4(value: str) -> str:
    digits = re.sub(r"\D", "", value)
    if len(digits) >= 4:
        return f"XXXX-XXXX-{digits[-4:]}"
    return "XXXX-XXXX-XXXX"


def _parse_amount(raw: str) -> Optional[int]:
    cleaned = raw.replace(",", "").replace("₹", "").replace("Rs.", "").replace("Rs", "").strip()
    match = re.search(r"(\d{3,9})", cleaned)
    if not match:
        return None
    try:
        return int(match.group(1))
    except ValueError:
        return None


def _parse_percentage(raw: str) -> Optional[float]:
    match = re.search(r"(\d{1,3}(?:\.\d{1,2})?)", raw)
    if not match:
        return None
    try:
        value = float(match.group(1))
        return value if 0.0 <= value <= 100.0 else None
    except ValueError:
        return None


def _parse_iso_or_indian_date(raw: Optional[Any]) -> Optional[datetime]:
    if not raw:
        return None
    text = str(raw).strip()
    for fmt in ("%Y-%m-%d", "%d-%m-%Y", "%d/%m/%Y", "%Y/%m/%d"):
        try:
            return datetime.strptime(text[:10], fmt).replace(tzinfo=timezone.utc)
        except ValueError:
            continue
    try:
        dt = datetime.fromisoformat(text.replace("Z", "+00:00"))
        return dt if dt.tzinfo else dt.replace(tzinfo=timezone.utc)
    except ValueError:
        return None


_PAN_RE = re.compile(r"\b([A-Z]{5}[0-9]{4}[A-Z])\b")
_DL_NO_RE = re.compile(
    r"(?:dl\s*no\.?|driving\s*licen[cs]e\s*no\.?|licen[cs]e\s*no\.?)[\s:.-]*([A-Z]{2}[-\s]?\d{2}[-\s]?\d{4}[-\s]?\d{7}|[A-Z]{2}[A-Z0-9\s/-]{8,18})",
    re.IGNORECASE,
)
_INDIAN_DL_STANDALONE_RE = re.compile(r"\b([A-Z]{2}[-\s]?\d{2}[-\s]?(?:19|20)\d{2}[-\s]?\d{7})\b")
_NAME_STOP_WORDS = re.compile(
    r"\b(?:S/O|D/O|W/O|S/D/W|C/O|Father(?:'s)?|Mother(?:'s)?|Husband(?:'s)?|Spouse|Guardian|DOB|Date\s+of\s+Birth|Address|Valid(?:ity)?|Issue|Issued|Signature|Permanent|Income|Annual|State|District|Pin|PAN|DL\s*No|Licence|License|Blood|Gender|Male|Female)\b",
    re.IGNORECASE,
)
_SKIP_NAME_PREFIX = re.compile(
    r"(?:father(?:'s)?|mother(?:'s)?|husband(?:'s)?|spouse|guardian|son\s+of|daughter\s+of|wife\s+of|care\s+of|issuing|authority|department|government|ministry|state|district|bank|branch|school|college|board|university)\s*$",
    re.IGNORECASE,
)


def _clean_extracted_name(raw: str) -> Optional[str]:
    text = raw.strip()
    text = _NAME_STOP_WORDS.split(text, maxsplit=1)[0]
    text = re.sub(r"[^A-Za-z .]", " ", text)
    text = re.sub(r"\s+", " ", text).strip(" .-")
    if len(text) < 2:
        return None
    if text.lower() in {
        "name", "full name", "of", "holder", "applicant", "candidate",
        "of the candidate", "of the applicant", "card", "india", "govt", "government", "pan", "dl",
    }:
        return None
    return _normalize_name(text)


def _extract_holder_name(raw_text: str, doc_type_code: str) -> Optional[str]:
    """Extract applicant/holder name from single-line or multi-line Indian document PDFs.

    Explicitly avoids matching Father's / Mother's / Husband's / Guardian's Name lines.
    """
    lines = [re.sub(r"\s+", " ", ln).strip() for ln in raw_text.splitlines()]
    lines = [ln for ln in lines if ln]

    label_re = re.compile(
        r"^(?P<prefix>.*?\b)?(?:name\s+of\s+(?:the\s+)?(?:applicant|holder|student|citizen|card\s*holder)|full\s*name|holder(?:'s)?\s*name|applicant(?:'s)?\s*name|name)\b[\s:.-]*(?P<rest>.*)$",
        re.IGNORECASE,
    )

    for idx, line in enumerate(lines):
        m = label_re.match(line)
        if not m:
            continue
        prefix = (m.group("prefix") or "").strip()
        if prefix and _SKIP_NAME_PREFIX.search(prefix):
            continue
        if re.search(r"\b(?:father|mother|husband|spouse|guardian|issuing|authority|bank|school|college)\b", prefix, re.IGNORECASE):
            continue

        rest = (m.group("rest") or "").strip()
        if rest:
            cleaned = _clean_extracted_name(rest)
            if cleaned:
                return cleaned

        if idx + 1 < len(lines):
            next_line = lines[idx + 1]
            if not re.search(r"(?:father|mother|dob|date\s+of|permanent|account|signature|address|valid|issue|dl\s*no|gender)", next_line, re.IGNORECASE):
                cleaned = _clean_extracted_name(next_line)
                if cleaned:
                    return cleaned

    if doc_type_code == "pan":
        for idx, line in enumerate(lines):
            if re.search(r"\bfather(?:'s)?\s*name\b", line, re.IGNORECASE) and idx > 0:
                prev_line = lines[idx - 1]
                if not re.search(r"(?:income\s*tax|government|india|permanent|account|number|card|signature|dob|date)", prev_line, re.IGNORECASE):
                    cleaned = _clean_extracted_name(prev_line)
                    if cleaned and not _PAN_RE.search(prev_line.upper()):
                        return cleaned

    for m in re.finditer(
        r"(?:name\s*of\s*(?:applicant|holder|student|citizen)|holder(?:'s)?\s*name|name)[: \t-]+([A-Za-z][A-Za-z .]{2,60})",
        raw_text,
        re.IGNORECASE,
    ):
        before = raw_text[max(0, m.start() - 20):m.start()]
        if re.search(r"(?:father|mother|husband|spouse|guardian|s/o|d/o|w/o|issuing|bank|school|college)[\s'’]*$", before, re.IGNORECASE):
            continue
        cleaned = _clean_extracted_name(m.group(1))
        if cleaned:
            return cleaned
    return None


def _has_strong_doc_match(doc_type_code: str, fields: dict[str, Any]) -> bool:
    code = (doc_type_code or "").lower().strip()
    if code == "pan":
        return bool(fields.get("pan_number") and fields.get("holder_name"))
    if code in {"driving_licence", "driving_license"}:
        return bool(
            fields.get("holder_name")
            and (fields.get("dl_number") or fields.get("issued_at") or fields.get("expiry_date") or fields.get("domicile_state"))
        )
    if code == "aadhaar":
        return bool(fields.get("holder_name") and (fields.get("masked_aadhaar") or fields.get("date_of_birth")))
    return bool(fields.get("holder_name") and len(fields) >= 2)


_RTO_STATE_MAP: dict[str, str] = {
    "AN": "Andaman and Nicobar Islands", "AP": "Andhra Pradesh", "AR": "Arunachal Pradesh",
    "AS": "Assam", "BR": "Bihar", "CG": "Chhattisgarh", "CH": "Chandigarh",
    "DD": "Dadra and Nagar Haveli and Daman and Diu", "DL": "Delhi", "GA": "Goa",
    "GJ": "Gujarat", "HP": "Himachal Pradesh", "HR": "Haryana", "JH": "Jharkhand",
    "JK": "Jammu and Kashmir", "KA": "Karnataka", "KL": "Kerala", "LA": "Ladakh",
    "LD": "Lakshadweep", "MH": "Maharashtra", "ML": "Meghalaya", "MN": "Manipur",
    "MP": "Madhya Pradesh", "MZ": "Mizoram", "NL": "Nagaland", "OD": "Odisha",
    "OR": "Odisha", "PB": "Punjab", "PY": "Puducherry", "RJ": "Rajasthan",
    "SK": "Sikkim", "TN": "Tamil Nadu", "TR": "Tripura", "TS": "Telangana",
    "UK": "Uttarakhand", "UP": "Uttar Pradesh", "WB": "West Bengal",
}


def _merge_text_heuristics(
    existing: dict[str, Any],
    raw_text: str,
    doc_type_code: str,
    scan_state_from_text: bool = True,
) -> dict[str, Any]:
    fields = dict(existing)
    if not raw_text:
        return fields

    if doc_type_code == "pan" and "pan_number" not in fields:
        pan_match = _PAN_RE.search(raw_text.upper())
        if pan_match:
            fields["pan_number"] = pan_match.group(1)

    if doc_type_code in {"driving_licence", "driving_license"} and "dl_number" not in fields:
        dl_match = _DL_NO_RE.search(raw_text) or _INDIAN_DL_STANDALONE_RE.search(raw_text.upper())
        if dl_match:
            fields["dl_number"] = re.sub(r"\s+", "", dl_match.group(1)).upper()

    if "date_of_birth" not in fields:
        dob_match = re.search(
            r"(?:date\s*of\s*birth|d\.?\s*o\.?\s*b\.?)[\s:.-]*(\d{2,4}[-/]\d{2}[-/]\d{2,4})",
            raw_text,
            re.IGNORECASE,
        )
        if dob_match:
            fields["date_of_birth"] = dob_match.group(1)

    if "annual_family_income" not in fields:
        income_match = re.search(
            r"(?:annual\s*(?:family\s*)?income|total\s*income|income)[:\s-]*(?:rs\.?|inr|₹)?\s*([\d,]{4,12})",
            raw_text,
            re.IGNORECASE,
        )
        if income_match:
            amt = _parse_amount(income_match.group(1))
            if amt is not None:
                fields["annual_family_income"] = amt

    if scan_state_from_text and "domicile_state" not in fields:
        for state in _INDIAN_STATES:
            if re.search(rf"\b{re.escape(state)}\b", raw_text, re.IGNORECASE):
                fields["domicile_state"] = state
                break

    if "academic_percentage" not in fields:
        pct_match = re.search(
            r"(?:percentage|marks|aggregate|score)[:\s-]*(\d{2}(?:\.\d{1,2})?)\s*%?",
            raw_text,
            re.IGNORECASE,
        )
        if pct_match:
            pct = _parse_percentage(pct_match.group(1))
            if pct is not None:
                fields["academic_percentage"] = pct

    if "expiry_date" not in fields:
        exp_match = re.search(
            r"(?:valid\s*(?:upto|until|till)|validity(?:\s*\((?:nt|tr)\))?|expiry\s*date)[\s:.-]*(\d{2,4}[-/]\d{2}[-/]\d{2,4})",
            raw_text,
            re.IGNORECASE,
        )
        if exp_match:
            fields["expiry_date"] = exp_match.group(1)

    if "issued_at" not in fields:
        iss_match = re.search(
            r"(?:date\s*of\s*issue|issued\s*on|issue\s*date|d\.?\s*o\.?\s*i\.?)[\s:.-]*(\d{2,4}[-/]\d{2}[-/]\d{2,4})",
            raw_text,
            re.IGNORECASE,
        )
        if iss_match:
            fields["issued_at"] = iss_match.group(1)

    if doc_type_code and "holder_name" not in fields:
        extracted_name = _extract_holder_name(raw_text, doc_type_code)
        if extracted_name:
            fields["holder_name"] = extracted_name

    return fields

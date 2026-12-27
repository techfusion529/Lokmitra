"""Tests for manual document upload, magic-byte validation, PAN/DL extraction & Sarvam Vision OCR."""

from __future__ import annotations

import io
from pathlib import Path

import pytest
from fastapi.testclient import TestClient
from pypdf import PdfWriter
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.api.routes.documents import get_digilocker_service, get_manual_document_service
from app.core.config import Settings, get_settings
from app.core.database import Base, get_db
from app.integrations.sarvam.vision import VisionExtractResult
from app.main import create_app
from app.services.digilocker_service import DigiLockerService
from app.services.document_extraction import DocumentExtractionService
from app.services.document_processor import DefaultDocumentProcessor
from app.services.document_upload_service import ManualDocumentService


class _FakeVisionService:
    async def extract_structured(self, file_bytes: bytes, filename: str, content_type: str, doc_type_code: str = "generic"):
        return VisionExtractResult(
            extracted_text="Income Certificate\nMeera Das\nWest Bengal\n180000",
            structured_fields={
                "holder_name": "Meera Das",
                "domicile_state": "West Bengal",
                "annual_family_income": 180000,
            },
        )

    async def extract_text(self, file_bytes: bytes, filename: str, content_type: str, language_code=None):
        return await self.extract_structured(file_bytes, filename, content_type)


def _make_blank_pdf() -> bytes:
    writer = PdfWriter()
    writer.add_blank_page(width=200, height=200)
    buf = io.BytesIO()
    writer.write(buf)
    return buf.getvalue()


def _make_encrypted_pdf() -> bytes:
    writer = PdfWriter()
    writer.add_blank_page(width=200, height=200)
    writer.encrypt("secret123")
    buf = io.BytesIO()
    writer.write(buf)
    return buf.getvalue()


def _make_png() -> bytes:
    return b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01"


@pytest.fixture()
def upload_env(tmp_path: Path):
    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    TestingSession = sessionmaker(bind=engine, autocommit=False, autoflush=False)
    Base.metadata.create_all(bind=engine)
    settings = Settings(LOCAL_UPLOAD_STORAGE_DIR=str(tmp_path / "uploads"), SARVAM_API_KEY="sk_test_fake")
    processor = DefaultDocumentProcessor(settings, vision_service=_FakeVisionService())

    app = create_app()

    def override_db():
        db = TestingSession()
        try:
            yield db
        finally:
            db.close()

    def override_manual():
        db = TestingSession()
        try:
            yield ManualDocumentService(db=db, settings=settings, processor=processor)
        finally:
            db.close()

    def override_dl():
        db = TestingSession()
        try:
            yield DigiLockerService(db=db, settings=settings)
        finally:
            db.close()

    app.dependency_overrides[get_db] = override_db
    app.dependency_overrides[get_settings] = lambda: settings
    app.dependency_overrides[get_manual_document_service] = override_manual
    app.dependency_overrides[get_digilocker_service] = override_dl

    with TestClient(app) as client:
        yield client


def test_upload_rejects_spoofed_bytes_webp_and_encrypted_pdf(upload_env: TestClient):
    spoofed = upload_env.post(
        "/api/v1/documents/upload",
        headers={"X-User-Id": "u1"},
        data={"document_type": "income_certificate"},
        files={"file": ("fake.pdf", b"not-actually-a-pdf", "application/pdf")},
    )
    assert spoofed.status_code == 400
    assert spoofed.json()["detail"]["error_code"] == "invalid_document_file"

    webp = upload_env.post(
        "/api/v1/documents/upload",
        headers={"X-User-Id": "u1"},
        data={"document_type": "income_certificate"},
        files={"file": ("scan.webp", b"RIFF\x24\x00\x00\x00WEBPfake", "image/webp")},
    )
    assert webp.status_code == 400
    assert "WEBP" in webp.json()["detail"]["message"]

    encrypted = upload_env.post(
        "/api/v1/documents/upload",
        headers={"X-User-Id": "u1"},
        data={"document_type": "income_certificate"},
        files={"file": ("locked.pdf", _make_encrypted_pdf(), "application/pdf")},
    )
    assert encrypted.status_code == 400
    assert "password-protected" in encrypted.json()["detail"]["message"]


def test_upload_bom_pdf_sarvam_vision_reupload_and_delete(upload_env: TestClient):
    bom_pdf = b"\xef\xbb\xbf" + _make_blank_pdf()
    created = upload_env.post(
        "/api/v1/documents/upload",
        headers={"X-User-Id": "u1"},
        data={"document_type": "income_certificate", "scheme_id": "wb-student-scholarship"},
        files={"file": ("income.pdf", bom_pdf, "application/pdf")},
    )
    assert created.status_code == 201
    doc = created.json()
    assert doc["source"] == "manual_upload"
    assert doc["extracted_data"]["holder_name"] == "Meera Das"
    assert doc["extracted_data"]["domicile_state"] == "West Bengal"
    assert doc["extracted_data"]["annual_family_income"] == 180000
    assert doc["status"] == "manual_review"  # OCR alone never auto-verifies

    # Cross-user ownership blocked
    other_get = upload_env.get(f"/api/v1/documents/{doc['id']}", headers={"X-User-Id": "u2"})
    assert other_get.status_code == 403

    # Reupload PNG via Sarvam Vision OCR
    reup = upload_env.post(
        f"/api/v1/documents/{doc['id']}/reupload",
        headers={"X-User-Id": "u1"},
        files={"file": ("income.png", _make_png(), "image/png")},
    )
    assert reup.status_code == 200
    assert reup.json()["mime_type"] == "image/png"

    deleted = upload_env.delete(f"/api/v1/documents/{doc['id']}", headers={"X-User-Id": "u1"})
    assert deleted.status_code == 200
    assert upload_env.get(f"/api/v1/documents/{doc['id']}", headers={"X-User-Id": "u1"}).status_code == 404


@pytest.mark.asyncio
async def test_pan_and_dl_multiline_name_extraction():
    svc = DocumentExtractionService()
    import json
    pan_json = {
        "raw": "Permanent Account Number Card\nABCDE1234F\nSAI SUDHANE G\nFather's Name\nGANESH R\nDOB: 12/05/1999"
    }
    res_pan = await svc.extract(
        file_bytes=json.dumps(pan_json).encode("utf-8"),
        declared_format="json",
        mime_type="application/json",
        doc_type_code="pan",
    )
    assert res_pan.extracted_fields["pan_number"] == "ABCDE1234F"

    from app.services.document_extraction import _extract_holder_name
    pan_text = "Income Tax Department\nName\nSAI SUDHANE G\nFather's Name\nGANESH R\nABCDE1234F"
    assert _extract_holder_name(pan_text, "pan") == "SAI SUDHANE G"
    dl_text = "Driving Licence\nDL No: PY0120200012345\nName : PRIYA SEN\nValid Upto: 15/08/2035"
    assert _extract_holder_name(dl_text, "driving_licence") == "PRIYA SEN"


@pytest.mark.asyncio
async def test_digilocker_xml_ignores_issuer_hq_delhi_and_doc_title():
    svc = DocumentExtractionService()
    dl_xml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<Certificate name="Driving License" number="PY0520260000543">'
        '<IssuedBy><Organization name="Ministry of Road Transport and Highways, New Delhi"/></IssuedBy>'
        '<IssuedTo><Person name="Sai Sudhane G" dob="29-01-2004" gender="Male"/></IssuedTo>'
        '</Certificate>'
    ).encode("utf-8")
    res_dl = await svc.extract(dl_xml, "xml", "application/xml", "driving_licence", "digilocker")
    assert res_dl.extracted_fields["holder_name"] == "Sai Sudhane G"
    assert res_dl.extracted_fields["domicile_state"] == "Puducherry"

    pan_xml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<Certificate name="PAN Verification Record" number="ABCDE1234F">'
        '<IssuedBy><Organization name="Income Tax Department, New Delhi"/></IssuedBy>'
        '<IssuedTo><Person name="Sai Sudhane G" dob="29-01-2004" gender="MALE"/></IssuedTo>'
        '</Certificate>'
    ).encode("utf-8")
    res_pan = await svc.extract(pan_xml, "xml", "application/xml", "pan", "digilocker")
    assert res_pan.extracted_fields["holder_name"] == "Sai Sudhane G"
    assert "domicile_state" not in res_pan.extracted_fields


@pytest.mark.asyncio
async def test_academic_marksheet_does_not_map_board_state_to_domicile_state():
    import json
    from app.integrations.sarvam.vision import schema_for_document_type

    schema_props = schema_for_document_type("academic_marksheet")["properties"]
    assert "domicile_state" not in schema_props
    assert "board_state" in schema_props

    svc = DocumentExtractionService()
    ms_json = {
        "holder_name": "SAI SUDHANE G",
        "board_or_institution": "STATE BOARD OF SCHOOL EXAMINATIONS, TAMILNADU",
        "domicile_state": "TAMILNADU",
        "academic_percentage": 93.4,
    }
    res = await svc.extract(
        file_bytes=json.dumps(ms_json).encode("utf-8"),
        declared_format="json",
        mime_type="application/json",
        doc_type_code="academic_marksheet",
    )
    assert "domicile_state" not in res.extracted_fields
    assert res.extracted_fields["board_state"] == "TAMILNADU"


def test_identify_document_type_uses_word_boundaries():
    from app.services.document_processor import identify_document_type

    assert identify_document_type("Standard staple application form") is None
    assert identify_document_type("Government of Puducherry Income Certificate Annual Income Rs 100000") == "income_certificate"

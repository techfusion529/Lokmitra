"""Unit & integration tests for deterministic document verification, readiness, and eligibility engine."""

from __future__ import annotations

from datetime import datetime, timedelta, timezone

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.core.config import Settings, get_settings
from app.core.database import Base, get_db
from app.main import create_app
from app.models.user_document import UserDocument
from app.services.document_processor import ProcessedDocumentResult
from app.services.document_readiness import SchemeReadinessService
from app.services.document_verification import UnifiedDocumentVerificationService
from app.services.eligibility_service import DeterministicEligibilityService


def _make_doc(
    user_id: str,
    doc_type: str,
    source: str,
    status: str,
    ver_status: str,
    extracted: dict,
    scheme_id: str | None = "wb-student-scholarship",
) -> UserDocument:
    now = datetime.now(timezone.utc)
    return UserDocument(
        user_id=user_id,
        scheme_id=scheme_id,
        document_type=doc_type,
        source=source,
        status=status,
        verification_status=ver_status,
        extracted_data=extracted,
        created_at=now,
        updated_at=now,
    )


def test_verification_never_auto_verifies_manual_ocr_and_catches_expiry_and_name_mismatch():
    settings = Settings(NAME_MATCH_TOLERANCE=0.8)
    verifier = UnifiedDocumentVerificationService(settings)

    manual_ok = ProcessedDocumentResult(
        detected_format="pdf",
        detected_mime_type="application/pdf",
        identified_doc_type="income_certificate",
        extracted_data={"holder_name": "Priya Sen", "annual_family_income": 180000},
        confidence=0.92,
    )
    out = verifier.verify(manual_ok, "income_certificate", source="manual_upload", profile_name="Priya Sen")
    assert out.status == "manual_review"
    assert out.verification_status == "validated"
    assert out.verification_details["authenticity_independently_verified"] is False

    expired = ProcessedDocumentResult(
        detected_format="pdf",
        detected_mime_type="application/pdf",
        identified_doc_type="income_certificate",
        extracted_data={"holder_name": "Priya Sen", "annual_family_income": 180000},
        expiry_date=datetime.now(timezone.utc) - timedelta(days=5),
        confidence=0.9,
    )
    out_exp = verifier.verify(expired, "income_certificate", source="manual_upload")
    assert out_exp.status == "needs_correction"
    assert out_exp.verification_status == "expired"

    personal_doc = ProcessedDocumentResult(
        detected_format="pdf",
        detected_mime_type="application/pdf",
        identified_doc_type="academic_marksheet",
        extracted_data={"holder_name": "Priya Sen", "academic_percentage": 84.0},
        confidence=0.92,
    )
    mismatch = verifier.verify(personal_doc, "academic_marksheet", source="manual_upload", profile_name="Rohan Verma")
    assert mismatch.status == "needs_correction"
    assert mismatch.verification_status == "failed"

    dl_verified = verifier.verify(
        manual_ok,
        "income_certificate",
        source="digilocker",
        profile_name="Priya Sen",
        digilocker_session_verified=True,
    )
    assert dl_verified.status == "verified"
    assert dl_verified.verification_status == "authenticity_verified"


def test_readiness_separates_mandatory_optional_and_manual_review():
    readiness = SchemeReadinessService(Settings())
    docs = [
        _make_doc("u1", "aadhaar", "digilocker", "verified", "authenticity_verified", {"holder_name": "Priya Sen"}),
        _make_doc("u1", "domicile_certificate", "manual_upload", "manual_review", "validated", {"domicile_state": "West Bengal"}),
    ]
    res = readiness.evaluate_readiness("wb-student-scholarship", docs)
    assert res.required_documents == 4
    assert res.verified_documents == 1
    assert res.manual_review_documents == 1
    assert res.is_ready_for_application is False
    assert "income_certificate" in res.missing_documents
    assert "academic_marksheet" in res.missing_documents
    assert "caste_certificate" in res.optional_missing_documents


def test_eligibility_missing_never_ineligible_and_contradiction_triggers_review():
    engine = DeterministicEligibilityService()

    # Empty docs -> insufficient_evidence (NOT ineligible)
    empty_report = engine.evaluate("wb-student-scholarship", [])
    assert empty_report.outcome == "insufficient_evidence"
    assert all(c.result == "evidence_missing" for c in empty_report.criteria)

    # All verified & passing -> eligible
    passing = [
        _make_doc("u1", "domicile_certificate", "digilocker", "verified", "authenticity_verified", {"domicile_state": "West Bengal"}),
        _make_doc("u1", "income_certificate", "digilocker", "verified", "authenticity_verified", {"annual_family_income": 180000}),
        _make_doc("u1", "academic_marksheet", "digilocker", "verified", "authenticity_verified", {"academic_percentage": 82.0}),
    ]
    ok_report = engine.evaluate("wb-student-scholarship", passing)
    assert ok_report.outcome == "eligible"
    assert all(c.result == "satisfied" for c in ok_report.criteria)

    # Failing income threshold -> ineligible
    too_high = [
        _make_doc("u1", "domicile_certificate", "digilocker", "verified", "authenticity_verified", {"domicile_state": "West Bengal"}),
        _make_doc("u1", "income_certificate", "digilocker", "verified", "authenticity_verified", {"annual_family_income": 500000}),
        _make_doc("u1", "academic_marksheet", "digilocker", "verified", "authenticity_verified", {"academic_percentage": 82.0}),
    ]
    bad_report = engine.evaluate("wb-student-scholarship", too_high)
    assert bad_report.outcome == "ineligible"

    # Contradictory domicile_state across authoritative docs -> manual_review_required
    conflict = passing + [
        _make_doc("u1", "aadhaar", "digilocker", "verified", "authenticity_verified", {"domicile_state": "Puducherry"}),
    ]
    conflict_report = engine.evaluate("wb-student-scholarship", conflict)
    assert conflict_report.outcome == "manual_review_required"
    assert len(conflict_report.contradictions) == 1

    # Education board location on marksheet must NOT trigger a domicile contradiction
    marksheet_board_only = [
        _make_doc("u1", "aadhaar", "digilocker", "verified", "authenticity_verified", {"holder_name": "Sai Sudhane", "domicile_state": "Puducherry"}),
        _make_doc("u1", "academic_marksheet", "manual_upload", "manual_review", "extracted", {"holder_name": "SAI SUDHANE G", "domicile_state": "TAMILNADU", "academic_percentage": 93.4}),
        _make_doc("u1", "income_certificate", "manual_upload", "manual_review", "extracted", {"domicile_state": "Puducherry", "annual_family_income": 84000}),
    ]
    ms_report = engine.evaluate("wb-student-scholarship", marksheet_board_only)
    assert ms_report.contradictions == []
    dom_criterion = next(c for c in ms_report.criteria if c.criterion_id == "wb-domicile")
    assert dom_criterion.extracted_value == "Puducherry"

    # Missing last name / initial on Aadhaar vs marksheet must NOT trigger a holder_name contradiction
    pmjay_docs = [
        _make_doc("u1", "aadhaar", "digilocker", "verified", "authenticity_verified", {"holder_name": "Sai Sudhane", "domicile_state": "Puducherry"}),
        _make_doc("u1", "academic_marksheet", "manual_upload", "manual_review", "extracted", {"holder_name": "SAI SUDHANE G", "domicile_state": "TAMILNADU"}),
    ]
    pmjay_report = engine.evaluate("pmjay", pmjay_docs)
    assert pmjay_report.contradictions == []


def test_name_similarity_handles_missing_surname_or_initial_on_id():
    from app.services.document_verification import name_similarity

    settings = Settings(NAME_MATCH_TOLERANCE=0.8)
    verifier = UnifiedDocumentVerificationService(settings)

    assert name_similarity("Sai Sudhane", "SAI SUDHANE G") >= 0.9
    assert name_similarity("Sai Sudhane", "Sai Sudhane Govindarajan") >= 0.9
    assert name_similarity("Sai Sudhane G", "Sai Sudhane Govindarajan") >= 0.9
    assert name_similarity("Meera", "Meera Das") >= 0.8
    assert name_similarity("Priya Sen", "Rohan Verma") < 0.8
    assert name_similarity("Govindarajan", "Sai Sudhane G") < 0.8

    marksheet = ProcessedDocumentResult(
        detected_format="pdf",
        detected_mime_type="application/pdf",
        identified_doc_type="academic_marksheet",
        extracted_data={"holder_name": "SAI SUDHANE GOVINDARAJAN", "academic_percentage": 93.4},
        confidence=0.9,
    )
    out = verifier.verify(marksheet, "academic_marksheet", source="manual_upload", profile_name="Sai Sudhane")
    assert out.validation_errors == []
    assert out.verification_details["name_match_score"] >= 0.9


def test_income_certificate_in_fathers_name_does_not_flag_contradiction():
    verifier = UnifiedDocumentVerificationService(Settings(NAME_MATCH_TOLERANCE=0.8))
    income_doc = ProcessedDocumentResult(
        detected_format="pdf",
        detected_mime_type="application/pdf",
        identified_doc_type="income_certificate",
        extracted_data={"holder_name": "Govindarajan", "annual_family_income": 84000, "domicile_state": "Puducherry"},
        confidence=0.9,
    )
    out = verifier.verify(income_doc, "income_certificate", source="manual_upload", profile_name="Sai Sudhane")
    assert out.status == "manual_review"
    assert out.validation_errors == []
    assert "parent or head-of-household" in out.verification_details["name_match_note"]

    engine = DeterministicEligibilityService()
    docs = [
        _make_doc("u1", "aadhaar", "digilocker", "verified", "authenticity_verified", {"holder_name": "Sai Sudhane", "domicile_state": "Puducherry"}),
        _make_doc("u1", "academic_marksheet", "manual_upload", "manual_review", "extracted", {"holder_name": "SAI SUDHANE G"}),
        _make_doc("u1", "income_certificate", "manual_upload", "manual_review", "extracted", {"holder_name": "Govindarajan", "annual_family_income": 84000, "domicile_state": "Puducherry"}),
    ]
    for scheme_id in ("pm-kisan", "pmjay", "wb-student-scholarship"):
        report = engine.evaluate(scheme_id, docs)
        assert report.contradictions == []


@pytest.fixture()
def api_client():
    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    TestingSession = sessionmaker(bind=engine, autocommit=False, autoflush=False)
    Base.metadata.create_all(bind=engine)
    db = TestingSession()
    db.add(_make_doc("u1", "aadhaar", "digilocker", "verified", "authenticity_verified", {"holder_name": "Priya Sen", "domicile_state": "West Bengal"}))
    db.add(_make_doc("u1", "income_certificate", "manual_upload", "manual_review", "validated", {"annual_family_income": 180000}))
    db.commit()
    db.close()

    app = create_app()

    def override_db():
        s = TestingSession()
        try:
            yield s
        finally:
            s.close()

    app.dependency_overrides[get_db] = override_db
    app.dependency_overrides[get_settings] = lambda: Settings()
    with TestClient(app) as client:
        yield client


def test_checklist_readiness_and_eligibility_endpoints(api_client: TestClient):
    headers = {"X-User-Id": "u1"}

    checklist = api_client.get("/api/v1/schemes/wb-student-scholarship/document-checklist", headers=headers)
    assert checklist.status_code == 200
    assert "aadhaar" in checklist.json()["digilocker_available_doc_types"]

    readiness = api_client.get("/api/v1/schemes/wb-student-scholarship/document-readiness", headers=headers)
    assert readiness.status_code == 200
    rbody = readiness.json()
    assert rbody["verified_documents"] == 1
    assert rbody["manual_review_documents"] == 1
    assert rbody["is_ready_for_application"] is False

    report = api_client.get("/api/v1/schemes/wb-student-scholarship/eligibility-report", headers=headers)
    assert report.status_code == 200
    ebody = report.json()
    assert ebody["outcome"] == "manual_review_required"
    assert "not official government approval" in ebody["disclaimer"].lower()

    assert api_client.get("/api/v1/schemes/nonexistent/document-checklist", headers=headers).status_code == 404
    assert api_client.get("/api/v1/schemes/wb-student-scholarship/eligibility-report").status_code == 401

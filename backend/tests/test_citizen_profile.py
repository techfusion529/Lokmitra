"""Tests for persistent citizen eligibility profile, Aadhaar auto-sync, and father_name XML extraction."""

from __future__ import annotations

from datetime import date, datetime, timezone

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.core.config import Settings, get_settings
from app.core.database import Base, get_db
from app.main import create_app
from app.models.user_document import UserDocument
from app.services.document_extraction import DocumentExtractionService
from app.services.profile_service import compute_age


@pytest.mark.asyncio
async def test_aadhaar_xml_extracts_father_name_without_so_prefix():
    svc = DocumentExtractionService()
    xml = (
        '<?xml version="1.0" encoding="UTF-8"?>'
        '<Certificate name="Aadhaar">'
        '<Poi name="Sai Sudhane" dob="29-01-2004" gender="M"/>'
        '<Poa co="S/O Govindarajan" dist="Puducherry" state="Puducherry"/>'
        '</Certificate>'
    ).encode("utf-8")
    res = await svc.extract(xml, "xml", "application/xml", "aadhaar", "digilocker")
    assert res.extracted_fields["holder_name"] == "Sai Sudhane"
    assert res.extracted_fields["date_of_birth"] == "29-01-2004"
    assert res.extracted_fields["gender"] == "M"
    assert res.extracted_fields["father_name"] == "Govindarajan"
    assert res.extracted_fields["domicile_state"] == "Puducherry"


def test_compute_age():
    assert compute_age("29-01-2004", today=date(2026, 12, 27)) == 22
    assert compute_age("2004-01-29", today=date(2026, 1, 10)) == 21
    assert compute_age("invalid") is None


def test_profile_hydrates_from_aadhaar_and_persists_employment_status():
    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    TestingSession = sessionmaker(bind=engine, autocommit=False, autoflush=False)
    Base.metadata.create_all(bind=engine)
    now = datetime.now(timezone.utc)
    db = TestingSession()
    db.add(
        UserDocument(
            user_id="u1",
            document_type="aadhaar",
            source="digilocker",
            status="verified",
            verification_status="extracted",
            extracted_data={
                "holder_name": "Sai Sudhane",
                "date_of_birth": "29-01-2004",
                "gender": "M",
                "father_name": "Govindarajan",
                "domicile_state": "Puducherry",
                "district": "Puducherry",
                "masked_aadhaar": "XXXX-XXXX-8472",
            },
            created_at=now,
            updated_at=now,
        )
    )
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
    headers = {"X-User-Id": "u1"}

    with TestClient(app) as client:
        # GET auto-hydrates from Aadhaar doc (except employment_status)
        r = client.get("/api/v1/users/profile", headers=headers)
        assert r.status_code == 200
        body = r.json()
        assert body["full_name"] == "Sai Sudhane"
        assert body["date_of_birth"] == "29-01-2004"
        assert isinstance(body["age"], int) and body["age"] >= 20
        assert body["gender"] == "Male"
        assert body["father_name"] == "Govindarajan"
        assert body["domicile_state"] == "Puducherry"
        assert body["employment_status"] is None

        # PUT updates employment_status while preserving Aadhaar fields
        u = client.put("/api/v1/users/profile", headers=headers, json={"employment_status": "student"})
        assert u.status_code == 200
        ubody = u.json()
        assert ubody["employment_status"] == "student"
        assert ubody["father_name"] == "Govindarajan"
        assert ubody["domicile_state"] == "Puducherry"
        assert ubody["gender"] == "Male"
        assert client.get("/api/v1/users/profile").status_code == 401

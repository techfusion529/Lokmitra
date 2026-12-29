"""Tests for persisted per-user chat sessions and Aadhaar <Pht> portrait extraction."""

from __future__ import annotations

import base64

from fastapi.testclient import TestClient

from app.core.config import get_settings
from app.main import create_app
from app.services.document_extraction import DocumentExtractionService


def _app_client():
    import os
    os.environ["APP_ENV"] = "test"
    os.environ["AUTH_MODE"] = "dev_header"
    get_settings.cache_clear()
    app = create_app()
    return TestClient(app)


def test_chat_session_crud_and_user_isolation():
    from app.core.database import init_db
    init_db()
    with _app_client() as client:
        h1 = {"X-User-Id": "alice-sess"}
        h2 = {"X-User-Id": "bob-sess"}

        created = client.post("/api/v1/voice/sessions", json={"title": "Scholarship chat", "mode": "chat"}, headers=h1)
        assert created.status_code == 200
        sid = created.json()["id"]

        listed = client.get("/api/v1/voice/sessions", headers=h1).json()["sessions"]
        assert any(s["id"] == sid for s in listed)

        # Bob cannot see or delete Alice's session
        assert client.get(f"/api/v1/voice/sessions/{sid}", headers=h2).status_code == 404
        assert client.delete(f"/api/v1/voice/sessions/{sid}", headers=h2).status_code == 404

        deleted = client.delete(f"/api/v1/voice/sessions/{sid}", headers=h1)
        assert deleted.status_code == 200
        assert client.get(f"/api/v1/voice/sessions/{sid}", headers=h1).status_code == 404


def test_aadhaar_xml_extracts_embedded_photo_data_url():
    fake_jpg = base64.b64encode(b"\xff\xd8\xff\xe0" + b"0" * 300).decode("ascii")
    xml_bytes = f"""<?xml version="1.0" encoding="UTF-8"?>
    <OfflinePaperlessKyc>
      <UidData>
        <Poi name="Sai Sudhane" dob="29-01-2004" gender="M" />
        <Poa co="S/O Govindaraj" state="Puducherry" dist="Puducherry" />
        <Pht>{fake_jpg}</Pht>
      </UidData>
    </OfflinePaperlessKyc>""".encode("utf-8")

    svc = DocumentExtractionService()
    res = svc._extract_from_xml(xml_bytes, "application/xml", "aadhaar", "digilocker")
    assert res.extracted_fields["holder_name"] == "Sai Sudhane"
    assert res.extracted_fields["father_name"] == "Govindaraj"
    assert res.extracted_fields["photo_data_url"].startswith("data:image/jpeg;base64,")


def test_profile_photo_upload_validation_and_removal():
    from sqlalchemy import create_engine
    from sqlalchemy.orm import sessionmaker
    from sqlalchemy.pool import StaticPool
    from app.core.database import Base, get_db

    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    TestingSession = sessionmaker(bind=engine, autocommit=False, autoflush=False)
    Base.metadata.create_all(bind=engine)

    import os
    os.environ["APP_ENV"] = "test"
    os.environ["AUTH_MODE"] = "dev_header"
    get_settings.cache_clear()
    app = create_app()

    def _override_db():
        s = TestingSession()
        try:
            yield s
        finally:
            s.close()

    app.dependency_overrides[get_db] = _override_db
    with TestClient(app) as client:
        h = {"X-User-Id": "photo-user-1"}
        valid_url = "data:image/jpeg;base64," + base64.b64encode(b"\xff\xd8\xff\xe0" + b"1" * 100).decode("ascii")

        # Save valid JPEG data URL
        r = client.put("/api/v1/users/profile", json={"photo_data_url": valid_url}, headers=h)
        assert r.status_code == 200
        assert r.json()["photo_data_url"] == valid_url

        # Reject SVG / non-raster image data URL
        bad = client.put(
            "/api/v1/users/profile",
            json={"photo_data_url": "data:image/svg+xml;base64,PHN2Zz48L3N2Zz4="},
            headers=h,
        )
        assert bad.status_code == 400

        # Clear on empty string
        cleared = client.put("/api/v1/users/profile", json={"photo_data_url": ""}, headers=h)
        assert cleared.status_code == 200
        assert cleared.json()["photo_data_url"] is None

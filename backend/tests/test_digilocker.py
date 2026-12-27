"""Mocked unit & integration tests for Sandbox.co.in DigiLocker session, webhook & retrieval."""

from __future__ import annotations

import base64
import hashlib
import hmac
import json

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.api.routes.documents import get_digilocker_service
from app.core.config import Settings, get_settings
from app.core.database import Base, get_db
from app.main import create_app
from app.services.digilocker_service import DigiLockerService


class _FakeSandboxClient:
    def __init__(self) -> None:
        self.fetch_calls = 0

    async def create_session(self, doc_types: list[str], flow: str, redirect_url: str) -> dict:
        return {
            "session_id": "sbx-sess-123",
            "status": "created",
            "authorization_url": "https://digilocker.meripehchaan.gov.in/mock-consent",
        }

    async def get_session_status(self, session_id: str) -> dict:
        return {"session_id": session_id, "status": "succeeded", "documents_consented": [{"doc_type": "aadhaar"}]}

    async def retrieve_document(self, session_id: str, doc_type: str) -> dict:
        self.fetch_calls += 1
        return {
            "name": "Priya Sen",
            "uid": "123456789012",
            "state": "West Bengal",
            "issuer": "UIDAI",
        }


def _sign(secret: str, raw: bytes) -> str:
    return base64.b64encode(hmac.new(secret.encode(), raw, hashlib.sha256).digest()).decode()


@pytest.fixture()
def dl_env():
    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    TestingSession = sessionmaker(bind=engine, autocommit=False, autoflush=False)
    Base.metadata.create_all(bind=engine)
    fake_client = _FakeSandboxClient()
    settings = Settings(
        SANDBOX_API_KEY="key_test_pub",
        SANDBOX_API_SECRET="secret_must_never_leak",
        SANDBOX_WEBHOOK_SECRET="whsec_test_123",
    )

    app = create_app()

    def override_db():
        db = TestingSession()
        try:
            yield db
        finally:
            db.close()

    def override_service():
        db = TestingSession()
        try:
            yield DigiLockerService(db=db, settings=settings, sandbox_client=fake_client)
        finally:
            db.close()

    app.dependency_overrides[get_db] = override_db
    app.dependency_overrides[get_settings] = lambda: settings
    app.dependency_overrides[get_digilocker_service] = override_service

    with TestClient(app) as client:
        yield client, fake_client, settings


def test_session_filters_unsupported_and_never_leaks_secret(dl_env):
    client, _, settings = dl_env
    # Missing consent -> 400
    r_bad = client.post(
        "/api/v1/documents/digilocker/session",
        headers={"X-User-Id": "u1"},
        json={"doc_types": ["aadhaar"], "consent_given": False},
    )
    assert r_bad.status_code == 400

    resp = client.post(
        "/api/v1/documents/digilocker/session",
        headers={"X-User-Id": "u1"},
        json={"scheme_id": "wb-student-scholarship", "doc_types": ["aadhaar", "income_certificate"], "consent_given": True},
    )
    assert resp.status_code == 200
    body = resp.json()
    assert "aadhaar" in body["requested_doc_types"]
    assert "income_certificate" in body["unsupported_doc_types"]
    assert body["sdk_init"]["hosted_url"] == "https://digilocker.meripehchaan.gov.in/mock-consent"
    assert settings.SANDBOX_API_SECRET not in json.dumps(body)


def test_webhook_hmac_idempotency_and_consented_retrieve_dedup(dl_env):
    client, fake_client, settings = dl_env
    sess = client.post(
        "/api/v1/documents/digilocker/session",
        headers={"X-User-Id": "u1"},
        json={"doc_types": ["aadhaar", "pan"], "consent_given": True},
    ).json()

    raw = json.dumps({"event_id": "evt-1", "session_id": sess["sandbox_session_id"], "status": "succeeded", "doc_types": ["aadhaar"]}).encode()
    assert client.post("/api/v1/documents/digilocker/webhook", content=raw, headers={"x-sandbox-signature": "bad"}).status_code == 401

    sig = _sign(settings.SANDBOX_WEBHOOK_SECRET, raw)
    w1 = client.post("/api/v1/documents/digilocker/webhook", content=raw, headers={"x-sandbox-signature": sig})
    w2 = client.post("/api/v1/documents/digilocker/webhook", content=raw, headers={"x-sandbox-signature": sig})
    assert w1.status_code == 200 and w1.json()["processed"] is True
    assert w2.status_code == 200 and w2.json()["idempotent_duplicate"] is True

    # Retrieve only consented Aadhaar; PAN skipped; second call deduplicates
    ret1 = client.post(f"/api/v1/documents/digilocker/session/{sess['id']}/retrieve", headers={"X-User-Id": "u1"}, json={})
    ret2 = client.post(f"/api/v1/documents/digilocker/session/{sess['id']}/retrieve", headers={"X-User-Id": "u1"}, json={"doc_types": ["aadhaar", "pan"]})
    assert ret1.status_code == 200
    assert len(ret1.json()["retrieved"]) == 1
    assert "9012" in ret1.json()["retrieved"][0]["extracted_data"]["masked_aadhaar"]
    assert "123456789012" not in json.dumps(ret1.json())
    assert "aadhaar" in ret2.json()["skipped_already_retrieved"]
    assert "pan" in ret2.json()["skipped_unconsented_or_unsupported"]
    assert fake_client.fetch_calls == 1

    latest = client.get("/api/v1/documents/digilocker/session/latest", headers={"X-User-Id": "u1"})
    assert latest.status_code == 200
    assert latest.json()["id"] == sess["id"]
    assert latest.json()["status"] == "succeeded"

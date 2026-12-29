"""Unit tests for the read-only anonymized Sarvam Cowork Metrics Reporter API."""

from __future__ import annotations

from datetime import datetime, timezone

from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.core.config import Settings, get_settings
from app.core.database import Base, get_db
from app.main import create_app
from app.models.benefit_application import BenefitApplication
from app.models.citizen_profile import CitizenProfile
from app.models.sarvam_cache import SarvamUsageLog
from app.models.user_document import UserDocument


def _build_client(api_key: str = "test-cowork-secret"):
    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    TestingSession = sessionmaker(bind=engine, autocommit=False, autoflush=False)
    Base.metadata.create_all(bind=engine)

    now = datetime.now(timezone.utc)
    s = TestingSession()
    s.add(CitizenProfile(user_id="secret-uid-1", full_name="Private Name", district="Kolkata", domicile_state="West Bengal", updated_at=now))
    s.add(UserDocument(user_id="secret-uid-1", document_type="aadhaar", source="digilocker", status="verified", verification_status="authenticity_verified", created_at=now, updated_at=now))
    s.add(BenefitApplication(user_id="secret-uid-1", scheme_id="pm-kisan", scheme_name="PM-KISAN Samman Nidhi", status="submitted", created_at=now, updated_at=now))
    s.add(SarvamUsageLog(product="sarvam_dictate", model="dictate-v1", language_code="en-IN", outcome="success", latency_ms=240, created_at=now))
    s.commit()
    s.close()

    app = create_app()

    def _override_db():
        db = TestingSession()
        try:
            yield db
        finally:
            db.close()

    app.dependency_overrides[get_db] = _override_db
    app.dependency_overrides[get_settings] = lambda: Settings(APP_ENV="test", COWORK_API_KEY=api_key)
    return TestClient(app)


def test_cowork_auth_fails_closed_and_rejects_bad_keys():
    unconfigured = _build_client(api_key="")
    assert unconfigured.get("/api/v1/cowork/metrics/summary").status_code == 503

    client = _build_client(api_key="my-key")
    assert client.get("/api/v1/cowork/metrics/summary").status_code == 401
    assert client.get("/api/v1/cowork/metrics/summary", headers={"X-Api-Key": "wrong"}).status_code == 401


def test_cowork_metrics_summary_is_strictly_anonymized():
    client = _build_client(api_key="my-key")
    resp = client.get("/api/v1/cowork/metrics/summary", headers={"X-Api-Key": "my-key"})
    assert resp.status_code == 200
    body = resp.json()
    raw = resp.text
    assert "secret-uid-1" not in raw
    assert "Private Name" not in raw
    assert body["catalog"]["total_schemes"] == 73
    assert body["catalog"]["unique_states_uts_covered"] == 36
    assert body["citizens"]["total_profiles"] == 1
    assert body["applications"]["total"] == 1
    assert body["documents"]["total_active"] == 1
    assert body["sarvam_telemetry"]["by_product"]["sarvam_dictate"]["calls"] == 1
    assert body["sarvam_telemetry"]["by_product"]["sarvam_dictate"]["avg_latency_ms"] == 240.0


def test_cowork_stale_schemes_and_markdown_kb_export():
    client = _build_client(api_key="my-key")
    h = {"X-Api-Key": "my-key"}

    stale = client.get("/api/v1/cowork/schemes/stale", params={"days": 0}, headers=h)
    assert stale.status_code == 200
    assert stale.json()["stale_count"] == 73

    kb = client.get("/api/v1/cowork/export/knowledge-base", headers=h)
    assert kb.status_code == 200
    assert "text/markdown" in kb.headers["content-type"]
    assert "# LokMitra Verified Welfare Scheme Catalog" in kb.text
    assert "pm-kisan" in kb.text
    assert "West Bengal" in kb.text

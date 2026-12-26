"""Mocked tests for Sarvam AI 23-language registry, translation, UI batching & caching."""

from __future__ import annotations

import httpx
import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker
from sqlalchemy.pool import StaticPool

from app.api.routes.i18n_sarvam import get_sarvam_service
from app.core.config import Settings, get_settings
from app.core.database import Base, get_db
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.languages import (
    detect_indic_script_bcp47,
    list_all_languages,
    resolve_language,
)
from app.main import create_app
from app.services.sarvam_service import SarvamService


def test_language_registry_covers_all_22_scheduled_plus_english():
    langs = list_all_languages()
    assert len(langs) == 23
    assert resolve_language("or-IN").bcp47_code == "od-IN"
    assert resolve_language("ta-IN").supports_mayura is True
    assert resolve_language("as-IN").supports_mayura is False
    assert detect_indic_script_bcp47("சாய் சுதன்") == "ta-IN"
    assert detect_indic_script_bcp47("Sai Sudhan") is None


@pytest.fixture()
def sarvam_i18n_env():
    counts = {"translate": 0, "transliterate": 0}

    def handler(request: httpx.Request) -> httpx.Response:
        if request.url.path.endswith("/translate"):
            counts["translate"] += 1
            return httpx.Response(200, json={"translated_text": "வணக்கம் ||| வரவேற்கிறோம்"})
        if request.url.path.endswith("/transliterate"):
            counts["transliterate"] += 1
            return httpx.Response(200, json={"transliterated_text": "சாய் சுதன்"})
        return httpx.Response(404)

    engine = create_engine("sqlite://", connect_args={"check_same_thread": False}, poolclass=StaticPool)
    TestingSession = sessionmaker(bind=engine, autocommit=False, autoflush=False)
    Base.metadata.create_all(bind=engine)
    test_settings = Settings(SARVAM_API_KEY="sk_test_mock", SARVAM_ENABLED=True)

    app = create_app()
    mock_client = SarvamClient(test_settings, transport=httpx.MockTransport(handler))

    def override_db():
        db = TestingSession()
        try:
            yield db
        finally:
            db.close()

    def override_service():
        db = TestingSession()
        try:
            yield SarvamService(settings=test_settings, db=db, client=mock_client)
        finally:
            db.close()

    app.dependency_overrides[get_db] = override_db
    app.dependency_overrides[get_settings] = lambda: test_settings
    app.dependency_overrides[get_sarvam_service] = override_service

    with TestClient(app) as client:
        yield client, counts


def test_ui_string_batch_translation_and_transliteration_are_cached(sarvam_i18n_env):
    client, counts = sarvam_i18n_env

    # Status reports all 23 languages endpoint works
    langs = client.get("/api/v1/sarvam/languages")
    assert langs.status_code == 200
    assert langs.json()["count"] == 23

    # First UI batch calls Sarvam Translate once; second call hits SQLite cache (0 extra calls)
    payload = {"language_code": "ta-IN", "strings": {"hello": "Hello", "welcome": "Welcome"}}
    r1 = client.post("/api/v1/i18n/ui", json=payload)
    r2 = client.post("/api/v1/i18n/ui", json=payload)
    assert r1.status_code == 200 and r2.status_code == 200
    assert r1.json()["strings"]["hello"] == "வணக்கம்"
    assert counts["translate"] == 1

    # First transliteration calls Mayura once; second hits SHA-256 cache (0 extra calls)
    tr_payload = {"text": "Sai Sudhan", "target_language_code": "ta-IN"}
    t1 = client.post("/api/v1/transliterate/text", json=tr_payload)
    t2 = client.post("/api/v1/transliterate/text", json=tr_payload)
    assert t1.status_code == 200 and t2.status_code == 200
    assert t1.json()["transliterated"] == "சாய் சுதன்"
    assert counts["transliterate"] == 1

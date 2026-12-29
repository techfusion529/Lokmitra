"""Tests for Sarvam Dictate (/v2/dictate) client and /api/v1/voice/dictate endpoint."""

from __future__ import annotations

import json
import os

import httpx
import pytest
from fastapi.testclient import TestClient

from app.core.config import Settings, get_settings
from app.core.database import init_db
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.dictate import SarvamDictateService, build_vocabulary_objects
from app.main import create_app


def test_build_vocabulary_objects_uses_word_schema():
    objs = build_vocabulary_objects(["PM-KISAN", "pm-kisan", "Ayushman Bharat", "DigiLocker", "Custom Term"])
    assert len(objs) == 4
    assert objs[0]["word"] == "PM-KISAN"
    assert "pm kishan" in objs[0]["sounds_like"]
    assert objs[1]["word"] == "Ayushman Bharat"
    assert objs[3] == {"word": "Custom Term"}


@pytest.mark.asyncio
async def test_dictate_service_posts_multipart_and_parses_finished_text():
    captured: dict = {}

    def handler(request: httpx.Request) -> httpx.Response:
        captured["path"] = request.url.path
        captured["body"] = request.content.decode("utf-8", errors="ignore")
        return httpx.Response(
            200,
            json={
                "text": "PM-KISAN, Ayushman Bharat.",
                "transcript": "pm kishan ayushman bharat",
                "corrections": [{"from": "pm kishan", "to": "PM-KISAN"}],
                "language_code": "en-IN",
                "model": "dictate-v1-2026-11-11",
            },
        )

    settings = Settings(SARVAM_API_KEY="test-key", SARVAM_ENABLED=True)
    client = SarvamClient(settings, transport=httpx.MockTransport(handler))
    svc = SarvamDictateService(settings, client)

    res = await svc.dictate(
        audio_bytes=b"RIFFfakewav",
        filename="mic.wav",
        content_type="audio/wav; codecs=pcm",
        language_code="en-IN",
        vocabulary=["PM-KISAN"],
    )
    assert captured["path"] == "/v2/dictate"
    assert '"word": "PM-KISAN"' in captured["body"]
    assert res.text == "PM-KISAN, Ayushman Bharat."
    assert res.transcript == "pm kishan ayushman bharat"
    assert len(res.corrections) == 1
    assert res.provider == "sarvam_dictate"


def test_dictate_route_requires_auth_and_rejects_empty_audio():
    os.environ["APP_ENV"] = "test"
    os.environ["AUTH_MODE"] = "dev_header"
    get_settings.cache_clear()
    init_db()
    with TestClient(create_app()) as client:
        r = client.post(
            "/api/v1/voice/dictate",
            files={"file": ("empty.wav", b"", "audio/wav")},
            headers={"X-User-Id": "dictate-test-user"},
        )
        assert r.status_code == 400
        assert r.json()["detail"]["error_code"] == "EMPTY_AUDIO"

"""Tests for Sarvam Content Studio dubbing client and scheme audio explainer endpoint."""

from __future__ import annotations

import base64
import json
from unittest.mock import AsyncMock, patch

import httpx
import pytest
from fastapi.testclient import TestClient

from app.api.routes.schemes import _EXPLAINER_CACHE, _parse_srt
from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.dubbing import SarvamDubbingService
from app.integrations.sarvam.tts import TtsResult
from app.main import create_app


@pytest.mark.asyncio
async def test_dubbing_job_lifecycle_mocked():
    calls: list[tuple[str, str]] = []

    def handler(request: httpx.Request) -> httpx.Response:
        calls.append((request.method, request.url.path))
        if request.method == "POST" and request.url.path == "/dubbing/jobs":
            body = json.loads(request.content.decode())
            assert body["editor_flow"] is False
            assert "hi-IN" in body["target_languages"]
            return httpx.Response(200, json={"data": {"job_id": "dub_123", "upload_url": "https://upload.local/put", "status": "not_started"}})
        if request.method == "POST" and request.url.path == "/dubbing/jobs/dub_123/start":
            return httpx.Response(200, json={"status": "queued"})
        if request.method == "GET" and request.url.path == "/dubbing/jobs/dub_123/live-status":
            return httpx.Response(200, json={"data": {"job_id": "dub_123", "status": "completed", "progress": 100, "current_step": "done"}})
        if request.method == "GET" and request.url.path == "/dubbing/jobs/dub_123/export-status":
            return httpx.Response(
                200,
                json={
                    "data": {
                        "exports": [
                            {
                                "id": "exp_1",
                                "export_type": "audio",
                                "target_language": "hi-IN",
                                "status": "completed",
                                "download_url": "https://api.sarvam.ai/dubbing/exports/dub_123/hi-IN/audio?sig=x",
                            }
                        ]
                    }
                },
            )
        return httpx.Response(404)

    settings = Settings(SARVAM_API_KEY="test-key", SARVAM_ENABLED=True)
    svc = SarvamDubbingService(settings, SarvamClient(settings, transport=httpx.MockTransport(handler)))

    job = await svc.create_job(project_name="PM-KISAN", source_language="en-IN", target_languages=["hi-IN", "bn-IN"])
    assert job.job_id == "dub_123"
    await svc.start_job(job.job_id)
    st = await svc.get_live_status(job.job_id)
    assert st.status == "completed" and st.progress == 100
    exports = await svc.get_export_status(job.job_id)
    assert len(exports) == 1 and exports[0].download_url is not None
    assert len(calls) == 4


def test_parse_srt_extracts_timed_cues():
    sample = "1\n00:00:00,000 --> 00:00:03,500\nWelcome to PM-KISAN.\n\n2\n00:00:03,500 --> 00:00:07,250\nSix thousand rupees yearly."
    cues = _parse_srt(sample)
    assert len(cues) == 2
    assert cues[0].start_ms == 0 and cues[0].end_ms == 3500
    assert cues[1].text == "Six thousand rupees yearly."


def test_scheme_explainer_endpoint_404_and_live_tts_cached():
    import os
    from app.core.config import get_settings

    _EXPLAINER_CACHE.clear()
    os.environ["APP_ENV"] = "test"
    os.environ["AUTH_MODE"] = "dev_header"
    get_settings.cache_clear()

    fake_wav = base64.b64encode(b"RIFF" + b"\x00" * 40).decode("ascii")
    mock_tts = AsyncMock(return_value=TtsResult(audio_base64=fake_wav, mime_type="audio/wav", language_code="en-IN", speaker="anushka", model="bulbul:v3", provider="sarvam_tts"))
    headers = {"X-User-Id": "explainer-user-1"}
    with patch("app.services.sarvam_service.SarvamService.synthesize", mock_tts):
        client = TestClient(create_app())
        unauth = client.get("/api/v1/schemes/pm-kisan/explainer")
        assert unauth.status_code == 401

        missing = client.get("/api/v1/schemes/does-not-exist/explainer", headers=headers)
        assert missing.status_code == 404

        r1 = client.get("/api/v1/schemes/pm-kisan/explainer", params={"language": "en"}, headers=headers)
        assert r1.status_code == 200
        body = r1.json()
        assert body["scheme_id"] == "pm-kisan"
        assert body["audio_base64"] == fake_wav
        assert len(body["captions"]) >= 2
        assert mock_tts.call_count == 1

        # Second call served from LRU cache (no duplicate TTS charge)
        r2 = client.get("/api/v1/schemes/pm-kisan/explainer", params={"language": "en"}, headers=headers)
        assert r2.status_code == 200
        assert mock_tts.call_count == 1

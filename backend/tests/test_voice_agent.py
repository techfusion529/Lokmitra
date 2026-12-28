"""Unit tests for Sarvam Voice Agent stack: Saaras STT, Bulbul TTS, Prism, and Token Factory."""

from __future__ import annotations

import base64
import json

import httpx
import pytest
from fastapi.testclient import TestClient

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.prism import SarvamPrismService
from app.integrations.sarvam.stt import SarvamSttService
from app.integrations.sarvam.tts import SarvamTtsService, sanitize_for_tts
from app.main import create_app


def _settings() -> Settings:
    return Settings(
        APP_ENV="test",
        AUTH_MODE="dev_header",
        SARVAM_API_KEY="test-key-not-real",
        SARVAM_ENABLED=True,
        SARVAM_PRISM_ENABLED=True,
    )


@pytest.mark.asyncio
async def test_saaras_stt_auto_detects_when_language_unknown():
    captured_data: dict[str, str] = {}

    async def handler(request: httpx.Request) -> httpx.Response:
        assert request.url.path == "/speech-to-text"
        body = request.content.decode("utf-8", errors="ignore")
        if "language_code" in body:
            captured_data["has_lang"] = "yes"
        return httpx.Response(200, json={"transcript": "Namaste mujhe PM Kisan chahiye", "language_code": "hi-IN"})

    client = SarvamClient(_settings(), transport=httpx.MockTransport(handler))
    res = await SarvamSttService(_settings(), client).transcribe(b"RIFFWAVE", language_code="auto")
    assert res.transcript == "Namaste mujhe PM Kisan chahiye"
    assert res.language_code == "hi-IN"
    assert res.model == "saaras:v4"
    assert "has_lang" not in captured_data


@pytest.mark.asyncio
async def test_bulbul_tts_sanitizes_markdown_and_currency():
    assert sanitize_for_tts("**₹6000** https://pmkisan.gov.in", "en-IN") == "rupees 6000"
    assert "रुपये" in sanitize_for_tts("₹6000", "hi-IN")

    async def handler(request: httpx.Request) -> httpx.Response:
        assert request.url.path == "/text-to-speech"
        payload = json.loads(request.content.decode())
        assert payload["model"] == "bulbul:v3"
        b64 = base64.b64encode(b"FAKEWAV").decode()
        return httpx.Response(200, json={"audios": [b64]})

    client = SarvamClient(_settings(), transport=httpx.MockTransport(handler))
    res = await SarvamTtsService(_settings(), client).synthesize("Hello ₹500", "en-IN")
    assert res.audio_bytes() == b"FAKEWAV"
    assert res.model == "bulbul:v3"


@pytest.mark.asyncio
async def test_sarvam_prism_classifies_intent_and_urgency():
    async def handler(request: httpx.Request) -> httpx.Response:
        assert request.url.path == "/v2/systemone"
        payload = json.loads(request.content.decode())
        assert payload["model"] == "sarvam-prism"
        assert "criteria" in payload["questions"]["intent"]
        return httpx.Response(
            200,
            json={
                "model": "sarvam-prism",
                "answers": {
                    "intent": {
                        "type": "choice",
                        "choice": "check_eligibility",
                        "confidence": 0.88,
                        "probabilities": {"check_eligibility": 0.91, "discover_scheme": 0.09},
                    },
                    "urgent": {"type": "noul", "noul": 0.12},
                },
                "usage": {"input_tokens": 110, "output_tokens": 0},
            },
        )

    client = SarvamClient(_settings(), transport=httpx.MockTransport(handler))
    res = await SarvamPrismService(_settings(), client).classify_utterance("Am I eligible for PM-KISAN?")
    assert res.intent == "check_eligibility"
    assert res.confidence == 0.88
    assert res.urgency_score == 0.12
    assert res.input_tokens == 110


def test_voice_routes_require_auth():
    app = create_app()
    client = TestClient(app)
    assert client.post("/api/v1/voice/prism", json={"utterance": "hi"}).status_code == 401
    assert client.post("/api/v1/voice/turn", json={"utterance": "hi"}).status_code == 401
    assert client.post("/api/v1/voice/tts", json={"text": "hi"}).status_code == 401

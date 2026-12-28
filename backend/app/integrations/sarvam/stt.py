"""Sarvam Saaras Speech-to-Text integration (POST /speech-to-text) with auto language detection."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Optional

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.languages import to_bcp47


@dataclass
class SttResult:
    transcript: str
    language_code: str
    model: str
    provider: str = "sarvam_saaras"


class SarvamSttService:
    """Transcribes Indic and code-mixed citizen speech via Sarvam Saaras."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def transcribe(
        self,
        audio_bytes: bytes,
        filename: str = "audio.wav",
        content_type: str = "audio/wav",
        language_code: Optional[str] = None,
        mode: str = "transcribe",
    ) -> SttResult:
        if not audio_bytes:
            return SttResult(transcript="", language_code="en-IN", model=self._settings.SARVAM_STT_MODEL)

        safe_mode = mode if mode in {"transcribe", "translate", "verbatim", "translit", "codemix"} else "transcribe"
        data: dict[str, str] = {
            "model": self._settings.SARVAM_STT_MODEL,
            "mode": safe_mode,
        }
        # Leave language_code unset or 'unknown' so Saaras auto-detects spoken language when caller switches mid-call
        if language_code and language_code.strip().lower() not in {"", "auto", "unknown"}:
            data["language_code"] = to_bcp47(language_code)

        body = await self._client.post_multipart(
            path="/speech-to-text",
            files={"file": (filename or "audio.wav", audio_bytes, content_type or "audio/wav")},
            data=data,
        )
        transcript = str(body.get("transcript") or body.get("text") or "").strip()
        detected = str(body.get("language_code") or data.get("language_code") or "en-IN")
        return SttResult(
            transcript=transcript,
            language_code=detected,
            model=self._settings.SARVAM_STT_MODEL,
        )

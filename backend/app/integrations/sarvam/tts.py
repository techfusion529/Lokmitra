"""Sarvam Bulbul Text-to-Speech integration (POST /text-to-speech)."""

from __future__ import annotations

import base64
import re
from dataclasses import dataclass
from typing import Optional

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.languages import resolve_language

_MAX_TTS_CHARS = 2400
_MARKDOWN_RE = re.compile(r"[*_`#]+")
_URL_RE = re.compile(r"https?://\S+")


@dataclass
class TtsResult:
    audio_base64: str
    mime_type: str
    language_code: str
    speaker: str
    model: str
    provider: str = "sarvam_bulbul"

    def audio_bytes(self) -> bytes:
        return base64.b64decode(self.audio_base64)


def sanitize_for_tts(text: str, language_code: str) -> str:
    clean = _URL_RE.sub("", text or "")
    clean = _MARKDOWN_RE.sub("", clean)
    clean = clean.replace("₹", " रुपये " if language_code.startswith("hi") else " rupees ")
    clean = re.sub(r"\s+", " ", clean).strip()
    return clean[:_MAX_TTS_CHARS]


class SarvamTtsService:
    """Synthesizes warm, natural Indic speech via Sarvam Bulbul."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def synthesize(
        self,
        text: str,
        language_code: str = "en-IN",
        speaker: Optional[str] = None,
        pace: float = 1.0,
    ) -> TtsResult:
        spec = resolve_language(language_code)
        target_bcp47 = spec.bcp47_code if spec.supports_tts else "en-IN"
        chosen_speaker = (speaker or self._settings.SARVAM_TTS_SPEAKER or "shubh").strip()
        spoken_text = sanitize_for_tts(text, target_bcp47)
        if not spoken_text:
            return TtsResult(
                audio_base64="",
                mime_type="audio/wav",
                language_code=target_bcp47,
                speaker=chosen_speaker,
                model=self._settings.SARVAM_TTS_MODEL,
            )

        payload = {
            "text": spoken_text,
            "target_language_code": target_bcp47,
            "language_code": target_bcp47,
            "speaker": chosen_speaker,
            "model": self._settings.SARVAM_TTS_MODEL,
            "pace": max(0.5, min(2.0, float(pace))),
        }
        body = await self._client.post_json("/text-to-speech", payload)
        audios = body.get("audios")
        audio_b64 = ""
        if isinstance(audios, list) and audios:
            audio_b64 = str(audios[0])
        elif isinstance(body.get("audio"), str):
            audio_b64 = body["audio"]

        return TtsResult(
            audio_base64=audio_b64,
            mime_type="audio/wav",
            language_code=target_bcp47,
            speaker=chosen_speaker,
            model=self._settings.SARVAM_TTS_MODEL,
        )

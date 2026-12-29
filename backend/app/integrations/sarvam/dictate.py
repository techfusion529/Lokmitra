"""Sarvam Dictate API integration (POST /v2/dictate, model: dictate-v1).

Unlike verbatim STT (saaras:v4), Dictate produces clean, punctuated 'finished text'
biased with LokMitra domain vocabulary objects (`{"word": ..., "sounds_like": [...], "description": ...}`).
"""

from __future__ import annotations

import json
from dataclasses import dataclass, field
from typing import Any, Optional

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.languages import resolve_language


@dataclass(frozen=True)
class DictateResult:
    text: str
    transcript: str
    corrections: list[dict[str, Any]] = field(default_factory=list)
    language_code: str = "en-IN"
    model: str = "dictate-v1"
    provider: str = "sarvam_dictate"


def build_vocabulary_objects(
    words: list[str],
    limit: int = 45,
) -> list[dict[str, Any]]:
    """Build Sarvam /v2/dictate vocabulary entries (`{"word": ...}`)."""
    seen: set[str] = set()
    entries: list[dict[str, Any]] = []
    for raw in words:
        w = str(raw or "").strip()[:64]
        if not w:
            continue
        key = w.lower()
        if key in seen:
            continue
        seen.add(key)
        entry: dict[str, Any] = {"word": w}
        if key == "pm-kisan":
            entry["sounds_like"] = ["pm kishan", "pm kisan", "kisan samman"]
            entry["description"] = "Indian farmer income support scheme"
        elif key == "ayushman bharat":
            entry["sounds_like"] = ["ayushman", "pm jay", "pmjay"]
            entry["description"] = "National health insurance scheme"
        elif key == "digilocker":
            entry["sounds_like"] = ["digi locker", "dg locker"]
            entry["description"] = "Government digital document wallet"
        entries.append(entry)
        if len(entries) >= limit:
            break
    return entries


class SarvamDictateService:
    """Thin wrapper over POST https://api.sarvam.ai/v2/dictate."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def dictate(
        self,
        audio_bytes: bytes,
        filename: str = "dictation.wav",
        content_type: str = "audio/wav",
        language_code: Optional[str] = None,
        vocabulary: Optional[list[str]] = None,
    ) -> DictateResult:
        clean_mime = (content_type or "audio/wav").split(";")[0].strip() or "audio/wav"
        data: dict[str, str] = {}

        if language_code and language_code.strip().lower() not in {"", "auto", "unknown"}:
            spec = resolve_language(language_code)
            # Sarvam Dictate uses or-IN for Odia / standard BCP-47 for Indic languages.
            data["language_code"] = "or-IN" if spec.iso_code in {"or", "od"} else spec.bcp47_code

        vocab_objs = build_vocabulary_objects(vocabulary or [])
        if vocab_objs:
            data["vocabulary"] = json.dumps(vocab_objs, ensure_ascii=False)

        body = await self._client.post_multipart(
            "/v2/dictate",
            files={"file": (filename or "dictation.wav", audio_bytes, clean_mime)},
            data=data,
        )

        raw_transcript = str(body.get("transcript") or "").strip()
        finished_text = str(body.get("text") or raw_transcript).strip()
        corrections = body.get("corrections") if isinstance(body.get("corrections"), list) else []
        lang_out = str(body.get("language_code") or data.get("language_code") or "en-IN")
        model_out = str(body.get("model") or "dictate-v1")

        return DictateResult(
            text=finished_text,
            transcript=raw_transcript,
            corrections=corrections,
            language_code=lang_out,
            model=model_out,
            provider="sarvam_dictate",
        )

"""Sarvam Mayura (conversational/code-mix & transliteration) and Sarvam Translate (formal 22 languages)."""

from __future__ import annotations

from dataclasses import dataclass

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.languages import detect_indic_script_bcp47, resolve_language


@dataclass
class TranslationResult:
    translated_text: str
    source_language_code: str
    target_language_code: str
    model: str
    provider: str


class SarvamTranslateService:
    """Routes translation cleanly between Mayura (core 10 + English) and Sarvam Translate (all 22 + English)."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def translate_conversational(
        self,
        text: str,
        source_language_code: str = "en-IN",
        target_language_code: str = "hi-IN",
        mode: str = "modern-colloquial",
    ) -> TranslationResult:
        src = resolve_language(source_language_code)
        dst = resolve_language(target_language_code)
        if not text.strip() or src.bcp47_code == dst.bcp47_code:
            return TranslationResult(
                translated_text=text,
                source_language_code=src.bcp47_code,
                target_language_code=dst.bcp47_code,
                model="passthrough",
                provider="none",
            )

        use_mayura = src.supports_mayura and dst.supports_mayura
        model = self._settings.SARVAM_TRANSLATE_MODEL if use_mayura else self._settings.SARVAM_FORMAL_TRANSLATE_MODEL
        payload = {
            "input": text[:1900],
            "source_language_code": src.bcp47_code,
            "target_language_code": dst.bcp47_code,
            "model": model,
            "mode": mode if use_mayura else "formal",
        }
        body = await self._client.post_json("/translate", payload)
        translated = str(body.get("translated_text") or text).strip()
        return TranslationResult(
            translated_text=translated,
            source_language_code=src.bcp47_code,
            target_language_code=dst.bcp47_code,
            model=model,
            provider="sarvam_mayura" if use_mayura else "sarvam_translate",
        )

    async def translate_official(
        self,
        text: str,
        target_language_code: str,
        source_language_code: str = "en-IN",
    ) -> TranslationResult:
        src = resolve_language(source_language_code)
        dst = resolve_language(target_language_code)
        if not text.strip() or src.bcp47_code == dst.bcp47_code:
            return TranslationResult(
                translated_text=text,
                source_language_code=src.bcp47_code,
                target_language_code=dst.bcp47_code,
                model="passthrough",
                provider="none",
            )

        model = self._settings.SARVAM_FORMAL_TRANSLATE_MODEL
        payload = {
            "input": text[:1900],
            "source_language_code": src.bcp47_code,
            "target_language_code": dst.bcp47_code,
            "model": model,
            "mode": "formal",
        }
        body = await self._client.post_json("/translate", payload)
        translated = str(body.get("translated_text") or text).strip()
        return TranslationResult(
            translated_text=translated,
            source_language_code=src.bcp47_code,
            target_language_code=dst.bcp47_code,
            model=model,
            provider="sarvam_translate",
        )

    async def transliterate_name_to_latin(self, name: str) -> tuple[str, bool]:
        """Transliterate Indic-script holder names (e.g., Tamil Aadhaar XML) to Latin for profile matching."""
        cleaned = (name or "").strip()
        detected = detect_indic_script_bcp47(cleaned)
        if not detected or not cleaned:
            return cleaned, False

        src = resolve_language(detected)
        if not src.supports_mayura:
            # Extended scripts fall back to formal translation API
            result = await self.translate_official(cleaned, target_language_code="en-IN", source_language_code=detected)
            return result.translated_text, result.translated_text != cleaned

        payload = {
            "input": cleaned[:200],
            "source_language_code": detected,
            "target_language_code": "en-IN",
            "model": self._settings.SARVAM_TRANSLATE_MODEL,
            "output_script": "roman",
        }
        body = await self._client.post_json("/transliterate", payload)
        translit = str(body.get("transliterated_text") or body.get("translated_text") or cleaned).strip()
        return translit, translit != cleaned

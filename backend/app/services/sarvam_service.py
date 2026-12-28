"""High-level Sarvam AI translation, transliteration, UI caching & usage telemetry service."""

from __future__ import annotations

import asyncio
import hashlib
import json
import time
from typing import Any, Optional

from sqlalchemy import func, select
from sqlalchemy.orm import Session

from app.core.config import Settings
from app.integrations.sarvam.chat import ChatTurnResult, SarvamChatService
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.exceptions import SarvamError
from app.integrations.sarvam.languages import detect_indic_script_bcp47, resolve_language
from app.integrations.sarvam.prism import PrismDecisionResult, SarvamPrismService
from app.integrations.sarvam.stt import SarvamSttService, SttResult
from app.integrations.sarvam.translate import SarvamTranslateService, TranslationResult
from app.integrations.sarvam.tts import SarvamTtsService, TtsResult
from app.models.sarvam_cache import (
    SarvamUsageLog,
    SchemeTranslationCache,
    TransliterationCache,
    UiStringTranslationCache,
)


class SarvamService:
    """Coordinates Sarvam AI multilingual services with persistent caching and zero-PII telemetry."""

    def __init__(
        self,
        settings: Settings,
        db: Session,
        client: Optional[SarvamClient] = None,
    ) -> None:
        self._settings = settings
        self._db = db
        self._client = client or SarvamClient(settings)
        self.translator = SarvamTranslateService(settings, self._client)
        self.stt = SarvamSttService(settings, self._client)
        self.tts = SarvamTtsService(settings, self._client)
        self.chat = SarvamChatService(settings, self._client)
        self.prism = SarvamPrismService(settings, self._client)

    @property
    def is_configured(self) -> bool:
        return self._client.is_configured

    def _record_usage(
        self,
        product: str,
        model: str,
        language_code: str,
        outcome: str,
        started_at: float,
    ) -> None:
        latency_ms = max(0, int((time.perf_counter() - started_at) * 1000))
        try:
            self._db.add(
                SarvamUsageLog(
                    product=product,
                    model=model,
                    language_code=language_code,
                    outcome=outcome,
                    latency_ms=latency_ms,
                )
            )
            self._db.commit()
        except Exception:
            self._db.rollback()

    async def transliterate_to_latin_cached(self, text: str) -> str:
        cleaned = (text or "").strip()
        detected = detect_indic_script_bcp47(cleaned)
        if not detected:
            return cleaned
        cache_key = hashlib.sha256(f"{detected}:{cleaned}".encode("utf-8")).hexdigest()
        cached = self._db.get(TransliterationCache, cache_key)
        if cached is not None:
            return cached.transliterated_text
        if not self.is_configured:
            return cleaned
        t0 = time.perf_counter()
        try:
            body = await self._client.post_json(
                "/transliterate",
                {
                    "input": cleaned[:160],
                    "source_language_code": detected,
                    "target_language_code": "en-IN",
                },
            )
            out = str(body.get("transliterated_text") or cleaned).strip()
            self._db.add(
                TransliterationCache(
                    input_hash=cache_key,
                    source_language_code=detected,
                    transliterated_text=out[:256],
                    provider="sarvam_mayura",
                )
            )
            try:
                self._db.commit()
            except Exception:
                self._db.rollback()
            self._record_usage("mayura_transliterate", self._settings.SARVAM_TRANSLATE_MODEL, detected, "success", t0)
            return out
        except SarvamError:
            self._record_usage("mayura_transliterate", self._settings.SARVAM_TRANSLATE_MODEL, detected, "error", t0)
            return cleaned

    async def translate_text(
        self,
        text: str,
        target_language_code: str,
        source_language_code: str = "en-IN",
        official: bool = False,
        mode: str = "modern-colloquial",
    ) -> TranslationResult:
        t0 = time.perf_counter()
        try:
            if official:
                res = await self.translator.translate_official(
                    text=text,
                    target_language_code=target_language_code,
                    source_language_code=source_language_code,
                )
            else:
                res = await self.translator.translate_conversational(
                    text=text,
                    target_language_code=target_language_code,
                    source_language_code=source_language_code,
                    mode=mode,
                )
            self._record_usage(res.provider, res.model, res.target_language_code, "success", t0)
            return res
        except SarvamError:
            self._record_usage("sarvam_translate", self._settings.SARVAM_FORMAL_TRANSLATE_MODEL, target_language_code, "error", t0)
            raise

    async def translate_scheme_payload(
        self,
        scheme_id: str,
        language_code: str,
        fields: dict[str, Any],
    ) -> dict[str, Any]:
        spec = resolve_language(language_code)
        if spec.iso_code == "en" or not self.is_configured:
            return fields

        stmt = select(SchemeTranslationCache).where(
            SchemeTranslationCache.scheme_id == scheme_id,
            SchemeTranslationCache.language_code == spec.bcp47_code,
        )
        cached = self._db.execute(stmt).scalar_one_or_none()
        if cached is not None:
            try:
                loaded = json.loads(cached.payload_json)
                if isinstance(loaded, dict):
                    return {**fields, **loaded}
            except ValueError:
                pass

        translated_fields: dict[str, Any] = {}
        t0 = time.perf_counter()
        sem = asyncio.Semaphore(4)

        async def _tr_one(text_val: str) -> str:
            if not text_val.strip():
                return text_val
            async with sem:
                res = await self.translator.translate_official(
                    text=text_val,
                    target_language_code=spec.bcp47_code,
                    source_language_code="en-IN",
                )
                return res.translated_text

        try:
            str_items = [(k, v) for k, v in fields.items() if isinstance(v, str) and v.strip()]
            list_items = [(k, v) for k, v in fields.items() if isinstance(v, list) and all(isinstance(v_i, str) for v_i in v)]

            str_results = await asyncio.gather(*[_tr_one(v) for _, v in str_items])
            for (k, _), tr_val in zip(str_items, str_results):
                translated_fields[k] = tr_val

            for k, v_list in list_items:
                tr_list = await asyncio.gather(*[_tr_one(item) for item in v_list])
                translated_fields[k] = list(tr_list)

            self._db.add(
                SchemeTranslationCache(
                    scheme_id=scheme_id,
                    language_code=spec.bcp47_code,
                    payload_json=json.dumps(translated_fields, ensure_ascii=False),
                    provider="sarvam_translate",
                )
            )
            try:
                self._db.commit()
            except Exception:
                self._db.rollback()
            self._record_usage(
                "sarvam_translate",
                self._settings.SARVAM_FORMAL_TRANSLATE_MODEL,
                spec.bcp47_code,
                "success",
                t0,
            )
            return {**fields, **translated_fields}
        except SarvamError:
            self._db.rollback()
            self._record_usage(
                "sarvam_translate",
                self._settings.SARVAM_FORMAL_TRANSLATE_MODEL,
                spec.bcp47_code,
                "error",
                t0,
            )
            return fields

    async def translate_ui_strings_batch(
        self,
        language_code: str,
        strings: dict[str, str],
    ) -> dict[str, str]:
        """One-time cached translation of static UI strings using separator batching."""
        spec = resolve_language(language_code)
        if spec.iso_code == "en" or not strings:
            return dict(strings)

        existing_rows = self._db.execute(
            select(UiStringTranslationCache).where(
                UiStringTranslationCache.language_code == spec.bcp47_code
            )
        ).scalars().all()
        cached_map = {row.string_key: row.translated_text for row in existing_rows}

        result: dict[str, str] = {}
        missing: list[tuple[str, str]] = []
        for k, v in strings.items():
            if k in cached_map and cached_map[k].strip():
                result[k] = cached_map[k]
            elif v.strip():
                missing.append((k, v))
            else:
                result[k] = v

        if not missing or not self.is_configured:
            for k, v in missing:
                result[k] = v
            return result

        sep = "\n|||\n"
        chunks: list[list[tuple[str, str]]] = []
        current_chunk: list[tuple[str, str]] = []
        current_len = 0
        for item in missing:
            add_len = len(item[1]) + len(sep)
            if current_chunk and current_len + add_len > 1400:
                chunks.append(current_chunk)
                current_chunk = [item]
                current_len = len(item[1])
            else:
                current_chunk.append(item)
                current_len += add_len
        if current_chunk:
            chunks.append(current_chunk)

        t0 = time.perf_counter()
        sem = asyncio.Semaphore(4)

        async def _translate_chunk(chunk: list[tuple[str, str]]) -> list[tuple[str, str]]:
            joined = sep.join(val for _, val in chunk)
            async with sem:
                tr = await self.translator.translate_official(
                    text=joined,
                    target_language_code=spec.bcp47_code,
                    source_language_code="en-IN",
                )
            parts = [p.strip() for p in tr.translated_text.split("|||")]
            if len(parts) == len(chunk):
                return [(chunk[i][0], parts[i] or chunk[i][1]) for i in range(len(chunk))]
            fallback_pairs: list[tuple[str, str]] = []
            for key, orig_val in chunk:
                async with sem:
                    single = await self.translator.translate_official(
                        text=orig_val,
                        target_language_code=spec.bcp47_code,
                        source_language_code="en-IN",
                    )
                fallback_pairs.append((key, single.translated_text or orig_val))
            return fallback_pairs

        try:
            chunk_results = await asyncio.gather(*[_translate_chunk(c) for c in chunks])
            for pairs in chunk_results:
                for key, translated in pairs:
                    result[key] = translated
                    self._db.add(
                        UiStringTranslationCache(
                            language_code=spec.bcp47_code,
                            string_key=key,
                            translated_text=translated,
                            provider="sarvam_translate",
                        )
                    )
            self._db.commit()
            self._record_usage("sarvam_translate_ui", self._settings.SARVAM_FORMAL_TRANSLATE_MODEL, spec.bcp47_code, "success", t0)
        except Exception:
            self._db.rollback()
            for k, v in missing:
                result.setdefault(k, v)
            self._record_usage("sarvam_translate_ui", self._settings.SARVAM_FORMAL_TRANSLATE_MODEL, spec.bcp47_code, "error", t0)

        return result

    async def transliterate_to_language_cached(self, text: str, target_language_code: str) -> str:
        """Transliterate dynamic names/cities into the citizen's selected script with SHA-256 caching."""
        cleaned = (text or "").strip()
        spec = resolve_language(target_language_code)
        if not cleaned or spec.iso_code == "en":
            return cleaned

        cache_key = hashlib.sha256(f"en-IN->{spec.bcp47_code}:{cleaned}".encode("utf-8")).hexdigest()
        cached = self._db.get(TransliterationCache, cache_key)
        if cached is not None:
            return cached.transliterated_text
        if not self.is_configured:
            return cleaned

        t0 = time.perf_counter()
        try:
            body = await self._client.post_json(
                "/transliterate",
                {
                    "input": cleaned[:160],
                    "source_language_code": "en-IN",
                    "target_language_code": spec.bcp47_code,
                },
            )
            out = str(body.get("transliterated_text") or cleaned).strip()
            self._db.add(
                TransliterationCache(
                    input_hash=cache_key,
                    source_language_code=spec.bcp47_code,
                    transliterated_text=out[:256],
                    provider="sarvam_mayura",
                )
            )
            try:
                self._db.commit()
            except Exception:
                self._db.rollback()
            self._record_usage("mayura_transliterate", self._settings.SARVAM_TRANSLATE_MODEL, spec.bcp47_code, "success", t0)
            return out
        except SarvamError:
            self._record_usage("mayura_transliterate", self._settings.SARVAM_TRANSLATE_MODEL, spec.bcp47_code, "error", t0)
            return cleaned

    async def transcribe(
        self,
        audio_bytes: bytes,
        filename: str = "audio.wav",
        content_type: str = "audio/wav",
        language_code: Optional[str] = None,
        mode: str = "transcribe",
    ) -> SttResult:
        t0 = time.perf_counter()
        try:
            res = await self.stt.transcribe(
                audio_bytes=audio_bytes,
                filename=filename,
                content_type=content_type,
                language_code=language_code,
                mode=mode,
            )
            self._record_usage(res.provider, res.model, res.language_code, "success", t0)
            return res
        except SarvamError:
            self._record_usage("sarvam_saaras", self._settings.SARVAM_STT_MODEL, language_code or "auto", "error", t0)
            raise

    async def synthesize(
        self,
        text: str,
        language_code: str = "en-IN",
        speaker: Optional[str] = None,
        pace: float = 1.0,
    ) -> TtsResult:
        t0 = time.perf_counter()
        try:
            res = await self.tts.synthesize(
                text=text,
                language_code=language_code,
                speaker=speaker,
                pace=pace,
            )
            self._record_usage(res.provider, res.model, res.language_code, "success", t0)
            return res
        except SarvamError:
            self._record_usage("sarvam_bulbul", self._settings.SARVAM_TTS_MODEL, language_code, "error", t0)
            raise

    async def classify_intent(self, utterance: str) -> Optional[PrismDecisionResult]:
        if not self._settings.SARVAM_PRISM_ENABLED or not self.is_configured:
            return None
        t0 = time.perf_counter()
        try:
            res = await self.prism.classify_utterance(utterance)
            self._record_usage(res.provider, res.model, "en-IN", "success", t0)
            return res
        except SarvamError:
            self._record_usage("sarvam_prism", self._settings.SARVAM_PRISM_MODEL, "en-IN", "error", t0)
            return None

    async def generate_chat_reply(
        self,
        utterance: str,
        language_code: str,
        history: list[dict[str, str]],
        minimal_context: dict[str, Any],
        grounded_schemes: list[dict[str, Any]],
        eligibility_snapshot: Optional[dict[str, Any]] = None,
        prism_intent: Optional[str] = None,
        interaction_mode: str = "chat",
    ) -> ChatTurnResult:
        t0 = time.perf_counter()
        try:
            res = await self.chat.generate_reply(
                utterance=utterance,
                language_code=language_code,
                history=history,
                minimal_context=minimal_context,
                grounded_schemes=grounded_schemes,
                eligibility_snapshot=eligibility_snapshot,
                prism_intent=prism_intent,
                interaction_mode=interaction_mode,
            )
            self._record_usage(res.provider, res.model, language_code, "success", t0)
            return res
        except SarvamError:
            self._record_usage("sarvam_token_factory", self._settings.SARVAM_CHAT_MODEL, language_code, "error", t0)
            raise

    def usage_summary(self) -> dict[str, Any]:
        rows = self._db.execute(
            select(
                SarvamUsageLog.product,
                SarvamUsageLog.outcome,
                func.count(SarvamUsageLog.id),
            ).group_by(SarvamUsageLog.product, SarvamUsageLog.outcome)
        ).all()
        counts: dict[str, dict[str, int]] = {}
        for product, outcome, cnt in rows:
            counts.setdefault(str(product), {})[str(outcome)] = int(cnt)
        cached_translations = self._db.execute(
            select(func.count(SchemeTranslationCache.id))
        ).scalar_one()
        return {
            "configured": self.is_configured,
            "active_products": self._settings.active_sarvam_products,
            "models": {
                "stt": self._settings.SARVAM_STT_MODEL,
                "tts": self._settings.SARVAM_TTS_MODEL,
                "tts_speaker": self._settings.SARVAM_TTS_SPEAKER,
                "chat_token_factory": self._settings.SARVAM_CHAT_MODEL,
                "decisions_prism": self._settings.SARVAM_PRISM_MODEL,
                "translate_conversational": self._settings.SARVAM_TRANSLATE_MODEL,
                "translate_official": self._settings.SARVAM_FORMAL_TRANSLATE_MODEL,
                "document_ai": "sarvam-vision",
            },
            "cached_scheme_translations": int(cached_translations or 0),
            "usage_counts": counts,
        }

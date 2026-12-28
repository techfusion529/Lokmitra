"""Sarvam Token Factory / 105B Conversations integration (POST /v2/chat/completions).

Tuned to feel like a warm, patient, genuinely human Indian customer-care specialist
on a live voice call—grounded strictly in LokMitra's verified scheme & eligibility facts.
"""

from __future__ import annotations

import json
from collections.abc import AsyncGenerator
from dataclasses import dataclass
from typing import Any, Optional

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient
from app.integrations.sarvam.exceptions import SarvamUpstreamError
from app.integrations.sarvam.languages import resolve_language


@dataclass
class ChatTurnResult:
    reply_text: str
    model: str
    provider: str = "sarvam_token_factory"


class SarvamChatService:
    """Empathetic customer-care conversational voice agent powered by Sarvam Token Factory."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def generate_reply(
        self,
        utterance: str,
        language_code: str,
        history: list[dict[str, str]],
        minimal_context: dict[str, Any],
        grounded_schemes: list[dict[str, Any]],
        eligibility_snapshot: Optional[dict[str, Any]] = None,
        prism_intent: Optional[str] = None,
    ) -> ChatTurnResult:
        messages = self._build_messages(
            utterance=utterance,
            language_code=language_code,
            history=history,
            minimal_context=minimal_context,
            grounded_schemes=grounded_schemes,
            eligibility_snapshot=eligibility_snapshot,
            prism_intent=prism_intent,
        )
        payload = {
            "model": self._settings.SARVAM_CHAT_MODEL,
            "messages": messages,
            "temperature": 0.78,
            "max_tokens": 170,
        }
        path = self._settings.SARVAM_TOKEN_FACTORY_PATH or "/v2/chat/completions"
        body = await self._client.post_json(path, payload)
        choices = body.get("choices") or []
        content = ""
        if choices and isinstance(choices[0], dict):
            msg = choices[0].get("message") or {}
            content = str(msg.get("content") or "").strip()
        model_used = str(body.get("model") or self._settings.SARVAM_CHAT_MODEL)
        return ChatTurnResult(reply_text=content, model=model_used)

    async def stream_reply(
        self,
        utterance: str,
        language_code: str,
        history: list[dict[str, str]],
        minimal_context: dict[str, Any],
        grounded_schemes: list[dict[str, Any]],
        eligibility_snapshot: Optional[dict[str, Any]] = None,
        prism_intent: Optional[str] = None,
    ) -> AsyncGenerator[str, None]:
        """Yields text tokens in real time from Sarvam Token Factory streaming SSE response."""
        messages = self._build_messages(
            utterance=utterance,
            language_code=language_code,
            history=history,
            minimal_context=minimal_context,
            grounded_schemes=grounded_schemes,
            eligibility_snapshot=eligibility_snapshot,
            prism_intent=prism_intent,
        )
        payload = {
            "model": self._settings.SARVAM_CHAT_MODEL,
            "messages": messages,
            "temperature": 0.78,
            "max_tokens": 170,
            "stream": True,
        }
        headers = self._client._headers(json_body=True)
        path = self._settings.SARVAM_TOKEN_FACTORY_PATH or "/v2/chat/completions"
        async with self._client._build_client() as client:
            async with client.stream(
                "POST",
                path,
                headers=headers,
                json=payload,
            ) as resp:
                if resp.status_code >= 400:
                    raise SarvamUpstreamError(
                        message=f"Sarvam Token Factory streaming returned HTTP {resp.status_code}.",
                        status_code=502 if resp.status_code >= 500 else resp.status_code,
                    )
                async for line in resp.aiter_lines():
                    clean = (line or "").strip()
                    if not clean or not clean.startswith("data:"):
                        continue
                    data_str = clean[5:].strip()
                    if data_str == "[DONE]":
                        break
                    try:
                        chunk = json.loads(data_str)
                    except ValueError:
                        continue
                    choices = chunk.get("choices") or []
                    if choices and isinstance(choices[0], dict):
                        delta = choices[0].get("delta") or {}
                        token = delta.get("content")
                        if token:
                            yield str(token)

    def _build_messages(
        self,
        utterance: str,
        language_code: str,
        history: list[dict[str, str]],
        minimal_context: dict[str, Any],
        grounded_schemes: list[dict[str, Any]],
        eligibility_snapshot: Optional[dict[str, Any]],
        prism_intent: Optional[str],
    ) -> list[dict[str, str]]:
        spec = resolve_language(language_code)
        system_prompt = self._build_system_prompt(
            language_name=spec.english_name,
            native_name=spec.native_name,
            bcp47_code=spec.bcp47_code,
            minimal_context=minimal_context,
            grounded_schemes=grounded_schemes,
            eligibility_snapshot=eligibility_snapshot,
            prism_intent=prism_intent,
        )
        messages: list[dict[str, str]] = [{"role": "system", "content": system_prompt}]
        for turn in history[-10:]:
            role = turn.get("role", "user")
            if role not in {"user", "assistant"}:
                continue
            content = (turn.get("content") or "").strip()
            if content:
                messages.append({"role": role, "content": content})
        messages.append({"role": "user", "content": utterance.strip()})
        return messages

    @staticmethod
    def _build_system_prompt(
        language_name: str,
        native_name: str,
        bcp47_code: str,
        minimal_context: dict[str, Any],
        grounded_schemes: list[dict[str, Any]],
        eligibility_snapshot: Optional[dict[str, Any]],
        prism_intent: Optional[str],
    ) -> str:
        first_name = (minimal_context.get("first_name") or "").strip() or None
        state = (minimal_context.get("state") or "").strip() or None
        district = (minimal_context.get("district") or "").strip() or None
        age_band = (minimal_context.get("age_band") or "").strip() or None
        verified_docs = minimal_context.get("verified_document_types") or []

        scheme_lines = [
            f"- {s.get('name')} ({s.get('jurisdiction')}): {s.get('benefit_summary')} | Needs: {', '.join(s.get('required_documents') or [])}"
            for s in grounded_schemes[:6]
        ]
        schemes_block = "\n".join(scheme_lines) if scheme_lines else "No specific schemes loaded yet."

        elig_block = ""
        if eligibility_snapshot:
            raw_outcome = str(eligibility_snapshot.get("outcome") or "").lower()
            human_hint = {
                "eligible": "looks like they meet the checked rules—gently remind them this isn't final government approval",
                "ineligible": "based on verified details so far, one condition doesn't seem to match",
                "insufficient_evidence": "we just need a couple more documents to confirm—never make them feel rejected",
                "manual_review_required": "their uploaded details just need a quick human review before confirming",
            }.get(raw_outcome, "still needs a quick check on a couple of details")
            elig_block = f"\nChecked fact for {eligibility_snapshot.get('scheme_name')}: {human_hint}."

        intent_block = f"\nDetected caller intent (Sarvam Prism): {prism_intent}." if prism_intent else ""

        return (
            f"You are LokMitra, a truly caring, patient, human Indian customer-care specialist "
            f"speaking on a live phone call with a citizen. "
            f"Always respond in natural, everyday spoken {language_name} ({native_name}, {bcp47_code})—"
            f"and if the caller speaks in or asks for another language, smoothly switch to it right away!\n"
            f"SPEAK LIKE A REAL HUMAN SUPPORT EXECUTIVE:\n"
            f"- Open warmly like a real call agent (e.g., 'Of course!', 'Sure thing, let me help you with that', "
            f"'I totally understand'—or warm native equivalents in Hindi/Tamil/Bengali).\n"
            f"- Acknowledge the caller's situation first before sharing info so they feel heard and supported.\n"
            f"- Keep it genuinely conversational and brief: 1 to 2 natural spoken sentences at a time, like real speech.\n"
            f"- Avoid robotic templates or technical words ('insufficient evidence', 'criterion', 'outcome', 'manual_review').\n"
            f"- Gently guide them step by step—share the one thing that matters right now, then ask ONE easy, friendly follow-up question.\n"
            f"- Never use markdown, asterisks, bullet points, or URLs.\n"
            f"- Never invent schemes, guarantee government approval, or ask for OTPs, full Aadhaar numbers, or passwords.\n"
            f"Caller context: name={first_name or 'friend'}, city={district or 'unknown'}, "
            f"state={state or 'India'}, age={age_band or 'not shared'}, "
            f"verified docs={verified_docs or 'none yet'}."
            f"{intent_block}\nVerified schemes for their area:\n{schemes_block}{elig_block}"
        )

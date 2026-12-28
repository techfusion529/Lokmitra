"""Sarvam Prism Decisions API integration (POST /v2/systemone, model: sarvam-prism).

Provides fast, calibrated System-1 structured decisions for voice intent routing
and citizen urgency triage without generating filler text.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient

INTENT_CRITERIA: dict[str, str] = {
    "discover_scheme": "Citizen wants to explore, browse, or hear about available government welfare schemes.",
    "check_eligibility": "Citizen asks whether they qualify or are eligible for a specific scheme.",
    "upload_document": "Citizen asks about DigiLocker, Aadhaar, PAN, income certificate, or uploading documents.",
    "track_application": "Citizen asks about application status, next steps, or how to apply.",
    "general_help": "Greeting, thanks, language switch request, or general conversational help.",
}


@dataclass
class PrismDecisionResult:
    intent: str
    confidence: float
    probabilities: dict[str, float] = field(default_factory=dict)
    urgency_score: float = 0.0
    model: str = "sarvam-prism"
    input_tokens: int = 0
    provider: str = "sarvam_prism"

    def to_dict(self) -> dict[str, Any]:
        return {
            "intent": self.intent,
            "confidence": round(self.confidence, 4),
            "probabilities": {k: round(v, 4) for k, v in self.probabilities.items()},
            "urgency_score": round(self.urgency_score, 4),
            "model": self.model,
            "input_tokens": self.input_tokens,
            "provider": self.provider,
        }


class SarvamPrismService:
    """Routes citizen utterances via Sarvam Prism Decisions API."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def classify_utterance(self, utterance: str) -> PrismDecisionResult:
        clean = (utterance or "").strip()
        if not clean:
            return PrismDecisionResult(intent="general_help", confidence=1.0, model=self._settings.SARVAM_PRISM_MODEL)

        payload = {
            "model": self._settings.SARVAM_PRISM_MODEL,
            "state": clean[:2000],
            "questions": {
                "intent": {
                    "type": "choice",
                    "instructions": "Which intent best matches the citizen's voice message?",
                    "criteria": INTENT_CRITERIA,
                },
                "urgent": {
                    "type": "noul",
                    "instructions": "Does this citizen sound distressed, anxious, or facing an urgent welfare/medical/financial need?",
                },
            },
        }
        body = await self._client.post_json("/v2/systemone", payload)
        answers = body.get("answers") or {}
        intent_ans = answers.get("intent") or {}
        urgent_ans = answers.get("urgent") or {}
        usage = body.get("usage") or {}

        raw_probs = intent_ans.get("probabilities") or {}
        probs = {str(k): float(v) for k, v in raw_probs.items() if isinstance(v, (int, float))}
        chosen = str(intent_ans.get("choice") or "general_help")
        confidence = float(intent_ans.get("confidence") or probs.get(chosen, 0.0))
        urgency = float(urgent_ans.get("noul") or 0.0)

        return PrismDecisionResult(
            intent=chosen,
            confidence=confidence,
            probabilities=probs,
            urgency_score=urgency,
            model=str(body.get("model") or self._settings.SARVAM_PRISM_MODEL),
            input_tokens=int(usage.get("input_tokens") or 0),
        )

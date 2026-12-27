"""Sarvam Vision / Document AI integration for scanned PDFs, images, and Indic certificates."""

from __future__ import annotations

from dataclasses import dataclass
from typing import Optional

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient


@dataclass
class VisionExtractResult:
    extracted_text: str
    provider: str = "sarvam_vision"


class SarvamVisionService:
    """Extracts text and layout-preserved content via Sarvam Vision across 23 languages."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def extract_text(
        self,
        file_bytes: bytes,
        filename: str,
        content_type: str,
        language_code: Optional[str] = None,
    ) -> Optional[VisionExtractResult]:
        if not self._settings.SARVAM_VISION_ENABLED or not self._client.is_configured or not file_bytes:
            return None

        data: dict[str, str] = {}
        if language_code:
            data["language_code"] = language_code

        body = await self._client.post_multipart(
            path=self._settings.SARVAM_VISION_ENDPOINT,
            files={"file": (filename or "document.pdf", file_bytes, content_type or "application/pdf")},
            data=data,
        )
        text = str(
            body.get("text")
            or body.get("extracted_text")
            or body.get("markdown")
            or ""
        ).strip()
        if not text:
            return None
        return VisionExtractResult(extracted_text=text)

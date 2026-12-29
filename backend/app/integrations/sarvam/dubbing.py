"""Sarvam AI Content Studio / Dubbing API client (async job lifecycle).

Follows the documented Dubbing API flow:
  1. POST /dubbing/jobs            -> returns job_id + signed upload_url
  2. PUT  {upload_url}             -> uploads raw audio/video bytes
  3. POST /dubbing/jobs/{id}/start -> queues processing
  4. GET  /dubbing/jobs/{id}/live-status   -> progress indicator
  5. GET  /dubbing/jobs/{id}/export-status -> completed per-language download URLs

Set editor_flow=False for batch/API execution (keeps credit cost minimal).
"""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any, Optional

import httpx

from app.core.config import Settings
from app.integrations.sarvam.client import SarvamClient


@dataclass(frozen=True)
class DubbingJob:
    job_id: str
    upload_url: str
    status: str = "not_started"
    raw: dict[str, Any] = field(default_factory=dict)


@dataclass(frozen=True)
class DubbingStatus:
    job_id: str
    status: str
    progress: int = 0
    current_step: str = ""
    current_step_label: str = ""
    error_message: Optional[str] = None


@dataclass(frozen=True)
class DubbingExport:
    export_id: str
    export_type: str  # audio | video | srt
    target_language: str
    status: str
    download_url: Optional[str] = None
    is_stale: bool = False


class SarvamDubbingService:
    """Async REST wrapper for Sarvam Content Studio / Dubbing API."""

    def __init__(self, settings: Settings, client: SarvamClient) -> None:
        self._settings = settings
        self._client = client

    async def create_job(
        self,
        *,
        project_name: str,
        source_language: str,
        target_languages: list[str],
        export_types: list[str] | None = None,
        editor_flow: bool = False,
    ) -> DubbingJob:
        payload: dict[str, Any] = {
            "name": project_name[:120],
            "source_language": source_language,
            "target_languages": list(target_languages)[:12],
            "editor_flow": editor_flow,
            "export_options": {"export_types": export_types or ["audio", "srt"]},
        }
        body = await self._client.post_json("/dubbing/jobs", payload)
        data = body.get("data") if isinstance(body.get("data"), dict) else body
        return DubbingJob(
            job_id=str(data.get("job_id") or data.get("id") or ""),
            upload_url=str(data.get("upload_url") or ""),
            status=str(data.get("status") or "not_started"),
            raw=body,
        )

    async def upload_media(
        self,
        upload_url: str,
        media_bytes: bytes,
        content_type: str = "audio/wav",
    ) -> None:
        async with httpx.AsyncClient(timeout=self._settings.SARVAM_TIMEOUT_SECONDS) as raw_client:
            resp = await raw_client.put(
                upload_url,
                content=media_bytes,
                headers={"Content-Type": content_type},
            )
            resp.raise_for_status()

    async def start_job(self, job_id: str) -> dict[str, Any]:
        return await self._client.post_json(f"/dubbing/jobs/{job_id}/start", {})

    async def get_live_status(self, job_id: str) -> DubbingStatus:
        body = await self._client.get_json(f"/dubbing/jobs/{job_id}/live-status")
        data = body.get("data") if isinstance(body.get("data"), dict) else body
        return DubbingStatus(
            job_id=str(data.get("job_id") or job_id),
            status=str(data.get("status") or "unknown"),
            progress=int(data.get("progress") or 0),
            current_step=str(data.get("current_step") or ""),
            current_step_label=str(data.get("current_step_label") or ""),
            error_message=data.get("error_message"),
        )

    async def get_export_status(self, job_id: str, limit: int = 50) -> list[DubbingExport]:
        body = await self._client.get_json(f"/dubbing/jobs/{job_id}/export-status?limit={max(1, min(100, limit))}")
        data = body.get("data") if isinstance(body.get("data"), dict) else body
        items = data.get("exports") or []
        exports: list[DubbingExport] = []
        for entry in items:
            if not isinstance(entry, dict):
                continue
            exports.append(
                DubbingExport(
                    export_id=str(entry.get("id") or ""),
                    export_type=str(entry.get("export_type") or ""),
                    target_language=str(entry.get("target_language") or ""),
                    status=str(entry.get("status") or ""),
                    download_url=entry.get("download_url"),
                    is_stale=bool(entry.get("is_stale", False)),
                )
            )
        return exports

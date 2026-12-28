"""Shared async HTTP client wrapper for Sarvam AI REST APIs (api-subscription-key header)."""

from __future__ import annotations

import asyncio
from typing import Any, Optional

import httpx

from app.core.config import Settings
from app.integrations.sarvam.exceptions import (
    SarvamCreditExhaustedError,
    SarvamNotConfiguredError,
    SarvamRateLimitError,
    SarvamUpstreamError,
)


class SarvamClient:
    """Thin, testable HTTP transport for Sarvam AI APIs.

    Never logs API keys, audio bytes, document contents, or personal identifiers.
    """

    def __init__(
        self,
        settings: Settings,
        transport: Optional[httpx.AsyncBaseTransport] = None,
    ) -> None:
        self._settings = settings
        self._transport = transport

    @property
    def is_configured(self) -> bool:
        return self._settings.is_sarvam_configured

    def _require_key(self) -> str:
        key = self._settings.SARVAM_API_KEY.strip()
        if not self._settings.SARVAM_ENABLED or not key:
            raise SarvamNotConfiguredError()
        return key

    def _build_client(self) -> httpx.AsyncClient:
        return httpx.AsyncClient(
            base_url=self._settings.SARVAM_BASE_URL,
            timeout=self._settings.SARVAM_TIMEOUT_SECONDS,
            transport=self._transport,
        )

    def _headers(self, json_body: bool = True) -> dict[str, str]:
        headers = {"api-subscription-key": self._require_key()}
        if json_body:
            headers["Content-Type"] = "application/json"
        return headers

    async def get_json(self, path: str) -> dict[str, Any]:
        headers = self._headers(json_body=False)
        response = await self._send_with_retry("GET", path, headers=headers)
        return self._parse_json_or_raise(response, path)

    async def post_json(self, path: str, payload: dict[str, Any]) -> dict[str, Any]:
        headers = self._headers(json_body=True)
        response = await self._send_with_retry("POST", path, headers=headers, json=payload)
        return self._parse_json_or_raise(response, path)

    async def post_multipart(
        self,
        path: str,
        files: dict[str, tuple[str, bytes, str]],
        data: Optional[dict[str, str]] = None,
    ) -> dict[str, Any]:
        headers = self._headers(json_body=False)
        response = await self._send_with_retry(
            "POST",
            path,
            headers=headers,
            files=files,
            data=data or {},
        )
        return self._parse_json_or_raise(response, path)

    async def _send_with_retry(
        self,
        method: str,
        path: str,
        headers: dict[str, str],
        **kwargs: Any,
    ) -> httpx.Response:
        attempts = max(1, self._settings.SARVAM_MAX_RETRIES + 1)
        last_exc: Optional[Exception] = None
        async with self._build_client() as client:
            for attempt in range(attempts):
                try:
                    resp = await client.request(method, path, headers=headers, **kwargs)
                    if resp.status_code in {502, 503, 504} and attempt < attempts - 1:
                        await asyncio.sleep(0.25 * (2**attempt))
                        continue
                    return resp
                except (httpx.TimeoutException, httpx.TransportError) as exc:
                    last_exc = exc
                    if attempt < attempts - 1:
                        await asyncio.sleep(0.25 * (2**attempt))
                        continue
        raise SarvamUpstreamError("Network error while communicating with Sarvam AI.") from last_exc

    def _parse_json_or_raise(self, response: httpx.Response, path: str) -> dict[str, Any]:
        if response.status_code == 402:
            raise SarvamCreditExhaustedError()
        if response.status_code == 429:
            raise SarvamRateLimitError()
        if response.status_code == 403:
            text_lower = (response.text or "").lower()
            if "credit" in text_lower or "quota" in text_lower or "insufficient" in text_lower:
                raise SarvamCreditExhaustedError()
            raise SarvamUpstreamError(
                message="Sarvam AI rejected the request (check API key permissions).",
                status_code=403,
            )
        if response.status_code == 401:
            raise SarvamUpstreamError(
                message="Sarvam AI authentication failed (check SARVAM_API_KEY).",
                status_code=401,
                error_code="sarvam_auth_failed",
            )
        if response.status_code >= 400:
            detail_msg = ""
            try:
                err_json = response.json()
                if isinstance(err_json, dict):
                    err_obj = err_json.get("error")
                    if isinstance(err_obj, dict) and err_obj.get("message"):
                        detail_msg = f" ({str(err_obj['message'])[:200]})"
                    elif err_json.get("message"):
                        detail_msg = f" ({str(err_json['message'])[:200]})"
            except Exception:
                detail_msg = ""
            raise SarvamUpstreamError(
                message=f"Sarvam AI endpoint {path} returned HTTP {response.status_code}{detail_msg}.",
                status_code=502 if response.status_code >= 500 else response.status_code,
            )
        try:
            body = response.json()
        except ValueError as exc:
            raise SarvamUpstreamError(f"Sarvam AI endpoint {path} returned invalid JSON.") from exc
        if not isinstance(body, dict):
            return {"data": body}
        return body

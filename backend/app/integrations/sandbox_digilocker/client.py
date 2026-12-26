"""Async HTTP client for Sandbox.co.in DigiLocker SDK APIs."""

from __future__ import annotations

import asyncio
import time
from typing import Any, Optional

import httpx

from app.core.config import Settings
from app.integrations.sandbox_digilocker.exceptions import (
    SandboxAuthError,
    SandboxNotConfiguredError,
    SandboxUpstreamError,
)


class SandboxDigiLockerClient:
    """Implements documented Sandbox.co.in Hosted DigiLocker OAuth API calls:

    - POST /authenticate
    - POST /kyc/digilocker/sessions/init
    - GET  /kyc/digilocker/sessions/{session_id}/status
    - GET  /kyc/digilocker/sessions/{session_id}/documents/{doc_type}

    Note: Sandbox expects the raw JWT access token in the `Authorization` header
    WITHOUT the `Bearer ` prefix.
    """

    def __init__(
        self,
        settings: Settings,
        transport: Optional[httpx.AsyncBaseTransport] = None,
    ) -> None:
        self._settings = settings
        self._transport = transport
        self._cached_access_token: Optional[str] = None
        self._token_expires_at: float = 0.0

    def _ensure_configured(self) -> None:
        if not self._settings.is_sandbox_configured:
            raise SandboxNotConfiguredError()

    def _build_client(self) -> httpx.AsyncClient:
        return httpx.AsyncClient(
            base_url=self._settings.effective_sandbox_base_url,
            timeout=self._settings.SANDBOX_TIMEOUT_SECONDS,
            transport=self._transport,
        )

    async def authenticate(self, force_refresh: bool = False) -> str:
        """Obtain and cache Sandbox JWT access token (valid ~24h)."""
        self._ensure_configured()
        now = time.time()
        if not force_refresh and self._cached_access_token and now < self._token_expires_at:
            return self._cached_access_token

        headers = {
            "x-api-key": self._settings.SANDBOX_API_KEY,
            "x-api-secret": self._settings.SANDBOX_API_SECRET,
            "x-api-version": self._settings.SANDBOX_API_VERSION,
            "Content-Type": "application/json",
        }
        async with self._build_client() as client:
            response = await self._request_with_retry(client, "POST", "/authenticate", headers=headers)

        if response.status_code != 200:
            raise SandboxAuthError("Sandbox authentication failed. Check server API credentials.")

        body = response.json()
        token = (body.get("data") or {}).get("access_token") or body.get("access_token")
        if not token:
            raise SandboxAuthError("Sandbox authentication response did not include an access_token.")

        self._cached_access_token = str(token)
        # Cache for 23 hours (1h safety buffer before Sandbox 24h expiry)
        self._token_expires_at = now + (23 * 3600)
        return self._cached_access_token

    async def _auth_headers(self) -> dict[str, str]:
        token = await self.authenticate()
        return {
            "Authorization": token,  # No Bearer prefix per Sandbox.co.in specification
            "x-api-key": self._settings.SANDBOX_API_KEY,
            "x-api-version": self._settings.SANDBOX_API_VERSION,
            "Content-Type": "application/json",
        }

    async def create_session(
        self,
        doc_types: list[str],
        flow: str = "signin",
        redirect_url: Optional[str] = None,
    ) -> dict[str, Any]:
        payload: dict[str, Any] = {
            "@entity": "in.co.sandbox.kyc.digilocker.session.request",
            "flow": flow,
            "doc_types": doc_types,
            "redirect_url": redirect_url or self._settings.SANDBOX_REDIRECT_URL,
        }
        headers = await self._auth_headers()
        async with self._build_client() as client:
            response = await self._request_with_retry(
                client,
                "POST",
                "/kyc/digilocker/sessions/init",
                headers=headers,
                json=payload,
            )

        if response.status_code == 401:
            headers = {**(await self._refresh_headers())}
            async with self._build_client() as client:
                response = await self._request_with_retry(
                    client,
                    "POST",
                    "/kyc/digilocker/sessions/init",
                    headers=headers,
                    json=payload,
                )

        if response.status_code >= 400:
            raise SandboxUpstreamError(
                message="Unable to initialize DigiLocker authorization session.",
                status_code=502 if response.status_code >= 500 else response.status_code,
            )

        body = response.json()
        return body.get("data") if isinstance(body.get("data"), dict) else body

    async def get_session_status(self, sandbox_session_id: str) -> dict[str, Any]:
        headers = await self._auth_headers()
        path = f"/kyc/digilocker/sessions/{sandbox_session_id}/status"
        async with self._build_client() as client:
            response = await self._request_with_retry(client, "GET", path, headers=headers)

        if response.status_code == 404:
            raise SandboxUpstreamError(
                message="DigiLocker session was not found or has expired.",
                status_code=404,
                error_code="sandbox_session_not_found",
            )
        if response.status_code >= 400:
            raise SandboxUpstreamError(
                message="Unable to fetch Sandbox DigiLocker session status.",
                status_code=502 if response.status_code >= 500 else response.status_code,
            )

        body = response.json()
        return body.get("data") if isinstance(body.get("data"), dict) else body

    async def retrieve_document(self, sandbox_session_id: str, doc_type: str) -> dict[str, Any]:
        headers = await self._auth_headers()
        path = f"/kyc/digilocker/sessions/{sandbox_session_id}/documents/{doc_type}"
        async with self._build_client() as client:
            response = await self._request_with_retry(client, "GET", path, headers=headers)

        if response.status_code == 404:
            raise SandboxUpstreamError(
                message=f"Document '{doc_type}' is not available in this DigiLocker session.",
                status_code=404,
                error_code="sandbox_document_not_found",
            )
        if response.status_code == 403:
            upstream_msg = ""
            try:
                err_body = response.json()
                upstream_msg = str(err_body.get("message") or "")
            except Exception:
                upstream_msg = ""
            if "insufficient credit" in upstream_msg.lower():
                raise SandboxUpstreamError(
                    message="Document verification service quota has been reached. Please upload your documents manually for now.",
                    status_code=403,
                    error_code="sandbox_insufficient_credits",
                )
            raise SandboxUpstreamError(
                message=f"Document '{doc_type}' could not be retrieved from DigiLocker.",
                status_code=403,
                error_code="sandbox_document_forbidden",
            )
        if response.status_code >= 400:
            raise SandboxUpstreamError(
                message=f"Failed to retrieve '{doc_type}' from Sandbox DigiLocker.",
                status_code=502 if response.status_code >= 500 else response.status_code,
            )

        body = response.json()
        return body.get("data") if isinstance(body.get("data"), dict) else body

    async def _refresh_headers(self) -> dict[str, str]:
        token = await self.authenticate(force_refresh=True)
        return {
            "Authorization": token,
            "x-api-key": self._settings.SANDBOX_API_KEY,
            "x-api-version": self._settings.SANDBOX_API_VERSION,
            "Content-Type": "application/json",
        }

    async def _request_with_retry(
        self,
        client: httpx.AsyncClient,
        method: str,
        path: str,
        headers: dict[str, str],
        json: Optional[dict[str, Any]] = None,
    ) -> httpx.Response:
        attempts = max(1, self._settings.SANDBOX_MAX_RETRIES + 1)
        last_exc: Optional[Exception] = None
        for attempt in range(attempts):
            try:
                response = await client.request(method, path, headers=headers, json=json)
                if response.status_code in {502, 503, 504} and attempt < attempts - 1:
                    await asyncio.sleep(0.25 * (2**attempt))
                    continue
                return response
            except (httpx.TimeoutException, httpx.TransportError) as exc:
                last_exc = exc
                if attempt < attempts - 1:
                    await asyncio.sleep(0.25 * (2**attempt))
                    continue
        raise SandboxUpstreamError(
            message="Network error communicating with Sandbox DigiLocker.",
            status_code=502,
            error_code="sandbox_network_error",
        ) from last_exc

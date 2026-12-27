"""Security utilities: auth, Sandbox webhook HMAC verification, SSRF guard, PII masking, rate limiting."""

from __future__ import annotations

import base64
import hashlib
import hmac
import ipaddress
import json
import re
import socket
import time
import urllib.parse
from collections import defaultdict, deque
from typing import Deque, Dict, Optional

from fastapi import Depends, Header, HTTPException, Request, status

from app.core.config import Settings, get_settings

_AADHAAR_REGEX = re.compile(r"\b(\d{4})[\s-]?(\d{4})[\s-]?(\d{4})\b")


def mask_pii(text: str) -> str:
    """Mask 12-digit Aadhaar-like numbers, tokens, and API credentials before logging."""
    if not text:
        return text
    masked = _AADHAAR_REGEX.sub(r"XXXX-XXXX-\3", text)
    masked = re.sub(r"(?i)(bearer\s+)[A-Za-z0-9._\-]+", r"\1[REDACTED]", masked)
    masked = re.sub(
        r"(?i)(x-api-secret|x-api-key|x-sandbox-signature|authorization)(\s*[:=]\s*)[^\s,;]+",
        r"\1\2[REDACTED]",
        masked,
    )
    return masked


def hash_token(value: str) -> str:
    return hashlib.sha256(value.encode("utf-8")).hexdigest()


def verify_sandbox_webhook_signature(
    raw_body: bytes,
    signature_header: Optional[str],
    webhook_secret: str,
) -> bool:
    """Verify Sandbox.co.in `x-sandbox-signature` header.

    Sandbox computes Base64(HMAC-SHA256(webhook_secret, raw_request_body)).
    Uses constant-time comparison to prevent timing attacks.
    """
    if not webhook_secret or not signature_header:
        return False
    digest = hmac.new(
        webhook_secret.encode("utf-8"),
        raw_body,
        hashlib.sha256,
    ).digest()
    expected = base64.b64encode(digest).decode("utf-8")
    return hmac.compare_digest(signature_header.strip(), expected)


def create_signed_download_token(document_id: str, user_id: str, expires_at: int, settings: Settings) -> str:
    payload = f"{document_id}:{user_id}:{expires_at}"
    sig = hmac.new(
        settings.SESSION_SIGNING_SECRET.encode("utf-8"),
        payload.encode("utf-8"),
        hashlib.sha256,
    ).hexdigest()
    return f"{expires_at}.{sig}"


def validate_safe_download_url(
    url: str,
    allowed_hosts: list[str],
    require_https: bool = True,
) -> str:
    """Validate an upstream file URL to prevent SSRF and arbitrary redirects."""
    parsed = urllib.parse.urlparse(url.strip())
    if require_https and parsed.scheme.lower() != "https":
        raise ValueError("Document download URL must use HTTPS.")
    if parsed.scheme.lower() not in ("https", "http"):
        raise ValueError("Unsupported URL scheme.")
    if not parsed.hostname:
        raise ValueError("Document download URL is missing a hostname.")
    if parsed.username or parsed.password:
        raise ValueError("Document download URL must not contain credentials.")

    host = parsed.hostname.lower().rstrip(".")

    try:
        ip = ipaddress.ip_address(host)
        if _is_disallowed_ip(ip):
            raise ValueError("Document download URL resolves to a restricted IP address.")
    except ValueError as exc:
        if "restricted IP" in str(exc):
            raise

    if allowed_hosts:
        matched = any(host == allowed or host.endswith(f".{allowed}") for allowed in allowed_hosts)
        if not matched:
            raise ValueError(f"Document download host '{host}' is not in the trusted allowlist.")

    try:
        addr_infos = socket.getaddrinfo(host, parsed.port or 443, type=socket.SOCK_STREAM)
        for info in addr_infos:
            resolved_ip = ipaddress.ip_address(info[4][0])
            if _is_disallowed_ip(resolved_ip):
                raise ValueError("Document download host resolves to a restricted internal IP.")
    except socket.gaierror:
        pass

    return url.strip()


def _is_disallowed_ip(ip: ipaddress.IPv4Address | ipaddress.IPv6Address) -> bool:
    return (
        ip.is_private
        or ip.is_loopback
        or ip.is_link_local
        or ip.is_multicast
        or ip.is_reserved
        or ip.is_unspecified
    )


def _extract_jwt_uid_unverified(token: str) -> Optional[str]:
    """In dev_header mode only, extract stable `user_id`/`sub` from a Firebase JWT so
    token rotation does not change the citizen's database identity."""
    parts = token.split(".")
    if len(parts) != 3:
        return None
    try:
        padded = parts[1] + "=" * (-len(parts[1]) % 4)
        claims = json.loads(base64.urlsafe_b64decode(padded).decode("utf-8"))
        uid = claims.get("user_id") or claims.get("sub")
        return str(uid).strip() if uid else None
    except Exception:
        return None


def get_current_user_id(
    authorization: Optional[str] = Header(default=None),
    x_citizen_id: Optional[str] = Header(default=None),
    x_user_id: Optional[str] = Header(default=None),
    settings: Settings = Depends(get_settings),
) -> str:
    """Authenticate caller and return verified user_id."""
    if settings.AUTH_MODE == "firebase":
        if not authorization or not authorization.lower().startswith("bearer "):
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Missing Bearer authentication token.",
            )
        token = authorization.split(" ", 1)[1].strip()
        try:
            from firebase_admin import auth as firebase_auth

            decoded = firebase_auth.verify_id_token(token)
            uid = decoded.get("uid")
            if not uid:
                raise ValueError("Token missing uid claim")
            return str(uid)
        except Exception as exc:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Invalid or expired authentication token.",
            ) from exc

    # Dev / test authentication mode
    for candidate in (x_user_id, x_citizen_id):
        if candidate and candidate.strip():
            return candidate.strip()

    if authorization and authorization.lower().startswith("bearer "):
        raw = authorization.split(" ", 1)[1].strip()
        if raw.startswith("dev:"):
            uid = raw.split(":", 1)[1].strip()
            if uid:
                return uid
        stable_uid = _extract_jwt_uid_unverified(raw)
        if stable_uid:
            return stable_uid
        if raw:
            return f"tok-{hash_token(raw)[:12]}"

    raise HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Authentication required. Provide Authorization Bearer token or X-User-Id / X-Citizen-Id in dev mode.",
    )


# Backwards-compatible alias
get_current_citizen_id = get_current_user_id


def get_optional_profile_name(
    x_profile_name: Optional[str] = Header(default=None),
) -> Optional[str]:
    """Optional citizen profile name used for deterministic applicant name verification."""
    return x_profile_name.strip() if x_profile_name and x_profile_name.strip() else None


def get_current_user_email(
    authorization: Optional[str] = Header(default=None),
    x_user_email: Optional[str] = Header(default=None),
    settings: Settings = Depends(get_settings),
) -> str:
    """Return the authenticated caller's verified email address (used for Docs Vault OTP)."""
    if settings.AUTH_MODE == "firebase":
        if not authorization or not authorization.lower().startswith("bearer "):
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Missing Bearer authentication token.",
            )
        token = authorization.split(" ", 1)[1].strip()
        try:
            from firebase_admin import auth as firebase_auth

            decoded = firebase_auth.verify_id_token(token)
            email = str(decoded.get("email") or "").strip().lower()
            if not email or "@" not in email:
                raise ValueError("Token missing email claim")
            return email
        except HTTPException:
            raise
        except Exception as exc:
            raise HTTPException(
                status_code=status.HTTP_401_UNAUTHORIZED,
                detail="Invalid or expired authentication token.",
            ) from exc

    # Dev / test mode
    if x_user_email and "@" in x_user_email:
        return x_user_email.strip().lower()
    raise HTTPException(
        status_code=status.HTTP_400_BAD_REQUEST,
        detail="No verified email address found for your account.",
    )


class InMemoryRateLimiter:
    """Simple per-key sliding-window rate limiter for single-instance/dev deployments."""

    def __init__(self) -> None:
        self._buckets: Dict[str, Deque[float]] = defaultdict(deque)

    def check(self, key: str, max_requests: int, window_seconds: int = 60) -> None:
        now = time.time()
        cutoff = now - window_seconds
        bucket = self._buckets[key]
        while bucket and bucket[0] < cutoff:
            bucket.popleft()
        if len(bucket) >= max_requests:
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail="Too many requests. Please wait a moment and try again.",
            )
        bucket.append(now)

    def reset(self) -> None:
        self._buckets.clear()


rate_limiter = InMemoryRateLimiter()


def enforce_rate_limit(
    request: Request,
    user_id: str = Depends(get_current_user_id),
    settings: Settings = Depends(get_settings),
) -> None:
    key = f"{user_id}:{request.url.path}"
    rate_limiter.check(key, max_requests=settings.RATE_LIMIT_REQUESTS_PER_MINUTE)

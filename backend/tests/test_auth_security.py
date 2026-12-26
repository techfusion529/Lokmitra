"""Tests for backend auth context decoding, /api/v1/users/me, and PII masking."""

from __future__ import annotations

import base64
import json

from fastapi.testclient import TestClient

from app.core.security import mask_pii
from app.main import create_app


def _make_unsigned_jwt(payload: dict) -> str:
    header = base64.urlsafe_b64encode(json.dumps({"alg": "none"}).encode()).decode().rstrip("=")
    body = base64.urlsafe_b64encode(json.dumps(payload).encode()).decode().rstrip("=")
    return f"{header}.{body}.sig"


def test_users_me_requires_identity_in_dev_mode():
    client = TestClient(create_app())
    assert client.get("/api/v1/users/me").status_code == 401


def test_users_me_accepts_dev_header_and_profile_name():
    client = TestClient(create_app())
    resp = client.get(
        "/api/v1/users/me",
        headers={"X-User-Id": "citizen-123", "X-Profile-Name": "Aarav"},
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["user_id"] == "citizen-123"
    assert body["profile_name"] == "Aarav"


def test_users_me_extracts_stable_firebase_uid_from_bearer_jwt():
    client = TestClient(create_app())
    token = _make_unsigned_jwt({"user_id": "firebase-uid-xyz", "sub": "firebase-uid-xyz"})
    resp = client.get(
        "/api/v1/users/me",
        headers={"Authorization": f"Bearer {token}"},
    )
    assert resp.status_code == 200
    assert resp.json()["user_id"] == "firebase-uid-xyz"


def test_mask_pii_redacts_aadhaar_and_bearer_tokens():
    masked = mask_pii("Aadhaar 1234 5678 9012 Bearer secret-token-123")
    assert "1234 5678 9012" not in masked
    assert "XXXX-XXXX-9012" in masked
    assert "secret-token-123" not in masked

"""Tests for persistent Benefit Applications CRUD (resume-never-duplicate, ownership, lifecycle)."""

from __future__ import annotations

import os
import uuid

from fastapi.testclient import TestClient

from app.core.config import get_settings
from app.core.database import init_db
from app.main import create_app


def _app_client() -> TestClient:
    os.environ["APP_ENV"] = "test"
    os.environ["AUTH_MODE"] = "dev_header"
    get_settings.cache_clear()
    init_db()
    return TestClient(create_app())


def test_application_lifecycle_resume_and_ownership():
    alice = {"X-User-Id": f"alice-{uuid.uuid4().hex[:8]}"}
    bob = {"X-User-Id": f"bob-{uuid.uuid4().hex[:8]}"}

    with _app_client() as client:
        # Unknown scheme -> 404
        bad = client.post("/api/v1/applications", json={"scheme_id": "nonexistent-xyz"}, headers=alice)
        assert bad.status_code == 404

        # Start new draft -> 201, resumed=False
        created = client.post(
            "/api/v1/applications",
            json={"scheme_id": "pm-kisan", "notes": "Need land record"},
            headers=alice,
        )
        assert created.status_code == 201
        data = created.json()
        app_id = data["id"]
        assert data["status"] == "draft"
        assert data["resumed"] is False
        assert data["readiness"]["required_documents"] >= 1

        # Calling POST again resumes instead of duplicating -> 200, same id, resumed=True
        resumed = client.post("/api/v1/applications", json={"scheme_id": "pm-kisan"}, headers=alice)
        assert resumed.status_code == 200
        assert resumed.json()["id"] == app_id
        assert resumed.json()["resumed"] is True

        # List returns exactly one pm-kisan row for Alice
        listed = client.get("/api/v1/applications", headers=alice)
        assert listed.status_code == 200
        assert len([a for a in listed.json() if a["scheme_id"] == "pm-kisan"]) == 1

        # Cross-user ownership checks -> 403
        assert client.get(f"/api/v1/applications/{app_id}", headers=bob).status_code == 403
        assert client.patch(f"/api/v1/applications/{app_id}", json={"status": "withdrawn"}, headers=bob).status_code == 403
        assert client.delete(f"/api/v1/applications/{app_id}", headers=bob).status_code == 403

        # Mark submitted -> generates LM-YYYYMMDD-XXXXXX reference number
        submitted = client.patch(
            f"/api/v1/applications/{app_id}",
            json={"status": "submitted", "notes": "Submitted on portal"},
            headers=alice,
        )
        assert submitted.status_code == 200
        sub_data = submitted.json()
        assert sub_data["status"] == "submitted"
        assert sub_data["reference_number"].startswith("LM-")
        assert sub_data["submitted_at"] is not None

        # Cannot delete already-submitted application -> 409
        assert client.delete(f"/api/v1/applications/{app_id}", headers=alice).status_code == 409

        # Withdraw -> allowed, then delete -> 204
        withdrawn = client.patch(f"/api/v1/applications/{app_id}", json={"status": "withdrawn"}, headers=alice)
        assert withdrawn.status_code == 200
        assert withdrawn.json()["status"] == "withdrawn"

        deleted = client.delete(f"/api/v1/applications/{app_id}", headers=alice)
        assert deleted.status_code == 204
        assert client.get(f"/api/v1/applications/{app_id}", headers=alice).status_code == 404

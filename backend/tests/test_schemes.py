"""Tests for localized Central and State/District scheme discovery endpoints."""

from __future__ import annotations

from fastapi.testclient import TestClient

from app.main import create_app


def test_list_schemes_filters_by_state_and_returns_central():
    client = TestClient(create_app())
    resp = client.get("/api/v1/schemes", params={"state": "West Bengal", "district": "Kolkata"})
    assert resp.status_code == 200
    items = resp.json()
    assert len(items) >= 2
    assert any(item["scheme_id"] == "pm-kisan" for item in items)
    assert any(item["scheme_id"] == "wb-student-scholarship" for item in items)


def test_scheme_detail_returns_verified_official_source_and_404_for_unknown():
    client = TestClient(create_app())
    ok = client.get("/api/v1/schemes/pm-kisan", params={"district": "Puducherry"})
    assert ok.status_code == 200
    body = ok.json()
    assert body["freshness_status"] == "VERIFIED"
    assert body["official_source_url"].startswith("https://")
    assert len(body["eligibility_conditions"]) > 0

    missing = client.get("/api/v1/schemes/nonexistent-scheme")
    assert missing.status_code == 404

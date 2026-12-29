"""Read-only, strictly anonymized Metrics Reporter endpoints for Sarvam Cowork Custom API.

Protected by X-Api-Key matching COWORK_API_KEY (constant-time compare, fails closed when unset).
NEVER returns user IDs, names, emails, Aadhaar numbers, photos, or raw document contents.
"""

from __future__ import annotations

from collections import Counter
from datetime import date, datetime, timezone
import hmac
import json
from pathlib import Path
from typing import Any, Optional

from fastapi import APIRouter, Depends, Header, HTTPException, Query
from fastapi.responses import PlainTextResponse
from sqlalchemy import func
from sqlalchemy.orm import Session

from app.core.config import Settings, get_settings
from app.core.database import get_db
from app.integrations.sarvam.languages import SARVAM_LANGUAGES
from app.models.benefit_application import BenefitApplication
from app.models.chat_session import ChatMessage, ChatSession
from app.models.citizen_profile import CitizenProfile
from app.models.sarvam_cache import SarvamUsageLog
from app.models.user_document import UserDocument
from app.services.scheme_catalog import list_scheme_definitions

router = APIRouter(prefix="/api/v1/cowork", tags=["Cowork Metrics Reporter"])

_STATIC_TR_DIR = Path(__file__).resolve().parents[2] / "static" / "scheme_translations"


def require_cowork_api_key(
    x_api_key: Optional[str] = Header(default=None, alias="X-Api-Key"),
    settings: Settings = Depends(get_settings),
) -> None:
    expected = (settings.COWORK_API_KEY or "").strip()
    if not expected:
        raise HTTPException(status_code=503, detail="Cowork Metrics Reporter API key is not configured.")
    provided = (x_api_key or "").strip()
    if not provided or not hmac.compare_digest(provided, expected):
        raise HTTPException(status_code=401, detail="Invalid or missing X-Api-Key.")


def _static_bundle_coverage() -> tuple[list[str], list[str]]:
    complete: list[str] = []
    partial: list[str] = []
    if not _STATIC_TR_DIR.is_dir():
        return complete, partial
    for path in sorted(_STATIC_TR_DIR.glob("*.json")):
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except ValueError:
            continue
        if not isinstance(data, dict) or not data:
            continue
        if len(data) >= 470:
            complete.append(path.stem)
        else:
            partial.append(path.stem)
    return complete, partial


@router.get("/metrics/summary", dependencies=[Depends(require_cowork_api_key)])
def get_cowork_metrics_summary(db: Session = Depends(get_db)) -> dict[str, Any]:
    """Return anonymized platform, catalog, and Sarvam AI usage metrics for Cowork reporting."""
    schemes = list_scheme_definitions()
    cat_counts = Counter(s.category for s in schemes)
    states_uts = sorted({s.state_name for s in schemes if s.state_name})
    complete_langs, partial_langs = _static_bundle_coverage()

    # Citizen count ONLY (zero PII)
    total_profiles = int(db.query(func.count(CitizenProfile.user_id)).scalar() or 0)

    # Applications aggregate
    app_status_rows = (
        db.query(BenefitApplication.status, func.count(BenefitApplication.id))
        .group_by(BenefitApplication.status)
        .all()
    )
    top_scheme_rows = (
        db.query(BenefitApplication.scheme_id, BenefitApplication.scheme_name, func.count(BenefitApplication.id))
        .group_by(BenefitApplication.scheme_id, BenefitApplication.scheme_name)
        .order_by(func.count(BenefitApplication.id).desc())
        .limit(8)
        .all()
    )

    # Documents aggregate (active, non-deleted)
    doc_source_rows = (
        db.query(UserDocument.source, func.count(UserDocument.id))
        .filter(UserDocument.deleted_at.is_(None))
        .group_by(UserDocument.source)
        .all()
    )
    doc_status_rows = (
        db.query(UserDocument.status, func.count(UserDocument.id))
        .filter(UserDocument.deleted_at.is_(None))
        .group_by(UserDocument.status)
        .all()
    )
    doc_type_rows = (
        db.query(UserDocument.document_type, func.count(UserDocument.id))
        .filter(UserDocument.deleted_at.is_(None))
        .group_by(UserDocument.document_type)
        .order_by(func.count(UserDocument.id).desc())
        .limit(10)
        .all()
    )

    # Saarthi conversations aggregate
    total_sessions = int(db.query(func.count(ChatSession.id)).scalar() or 0)
    total_messages = int(db.query(func.count(ChatMessage.id)).scalar() or 0)
    sess_mode_rows = db.query(ChatSession.mode, func.count(ChatSession.id)).group_by(ChatSession.mode).all()
    sess_lang_rows = (
        db.query(ChatSession.language_code, func.count(ChatSession.id))
        .group_by(ChatSession.language_code)
        .order_by(func.count(ChatSession.id).desc())
        .limit(10)
        .all()
    )

    # Sarvam AI usage telemetry (strictly non-PII)
    telemetry_rows = (
        db.query(
            SarvamUsageLog.product,
            SarvamUsageLog.outcome,
            func.count(SarvamUsageLog.id),
            func.avg(SarvamUsageLog.latency_ms),
        )
        .group_by(SarvamUsageLog.product, SarvamUsageLog.outcome)
        .all()
    )
    by_product: dict[str, dict[str, Any]] = {}
    for product, outcome, cnt, avg_lat in telemetry_rows:
        entry = by_product.setdefault(
            str(product),
            {"calls": 0, "success": 0, "error": 0, "avg_latency_ms": 0.0, "_weighted_ms": 0.0},
        )
        c = int(cnt or 0)
        entry["calls"] += c
        if str(outcome) == "success":
            entry["success"] += c
        else:
            entry["error"] += c
        entry["_weighted_ms"] += float(avg_lat or 0.0) * c

    for entry in by_product.values():
        calls = max(1, int(entry["calls"]))
        entry["avg_latency_ms"] = round(float(entry.pop("_weighted_ms")) / calls, 1)

    telemetry_lang_rows = (
        db.query(SarvamUsageLog.language_code, func.count(SarvamUsageLog.id))
        .group_by(SarvamUsageLog.language_code)
        .order_by(func.count(SarvamUsageLog.id).desc())
        .limit(12)
        .all()
    )

    return {
        "generated_at": datetime.now(timezone.utc).isoformat(),
        "privacy_note": "Strictly anonymized aggregate counts. Contains zero PII.",
        "catalog": {
            "total_schemes": len(schemes),
            "central_schemes": sum(1 for s in schemes if s.jurisdiction == "CENTRAL"),
            "state_ut_schemes": sum(1 for s in schemes if s.jurisdiction == "STATE"),
            "unique_states_uts_covered": len(states_uts),
            "by_category": dict(cat_counts),
            "total_supported_languages": len(SARVAM_LANGUAGES),
            "pretranslated_complete_languages": complete_langs,
            "pretranslated_partial_languages": partial_langs,
        },
        "citizens": {"total_profiles": total_profiles},
        "applications": {
            "total": sum(int(c) for _, c in app_status_rows),
            "by_status": {str(st): int(c) for st, c in app_status_rows},
            "top_schemes": [
                {"scheme_id": str(sid), "scheme_name": str(sname), "count": int(c)}
                for sid, sname, c in top_scheme_rows
            ],
        },
        "documents": {
            "total_active": sum(int(c) for _, c in doc_source_rows),
            "by_source": {str(src): int(c) for src, c in doc_source_rows},
            "by_status": {str(st): int(c) for st, c in doc_status_rows},
            "top_document_types": [{"document_type": str(dt), "count": int(c)} for dt, c in doc_type_rows],
        },
        "conversations": {
            "total_sessions": total_sessions,
            "total_messages": total_messages,
            "by_mode": {str(m): int(c) for m, c in sess_mode_rows},
            "by_language": {str(l): int(c) for l, c in sess_lang_rows},
        },
        "sarvam_telemetry": {
            "by_product": by_product,
            "top_languages": {str(l): int(c) for l, c in telemetry_lang_rows},
        },
    }


@router.get("/schemes/stale", dependencies=[Depends(require_cowork_api_key)])
def get_stale_schemes(days: int = Query(default=30, ge=0, le=3650)) -> dict[str, Any]:
    """List catalog schemes whose last_verified_date is at least `days` days old."""
    today = date.today()
    stale: list[dict[str, Any]] = []
    for s in list_scheme_definitions():
        age_days: Optional[int] = None
        if s.last_verified_date:
            try:
                verified = date.fromisoformat(s.last_verified_date[:10])
                age_days = (today - verified).days
            except ValueError:
                age_days = None
        if age_days is None or age_days >= days:
            stale.append(
                {
                    "scheme_id": s.scheme_id,
                    "name": s.name,
                    "jurisdiction": s.jurisdiction,
                    "state_name": s.state_name,
                    "category": s.category,
                    "official_url": s.application_url,
                    "last_verified_date": s.last_verified_date,
                    "days_since_verified": age_days,
                }
            )
    return {"threshold_days": days, "stale_count": len(stale), "schemes": stale}


@router.get(
    "/export/knowledge-base",
    response_class=PlainTextResponse,
    dependencies=[Depends(require_cowork_api_key)],
)
def export_knowledge_base() -> PlainTextResponse:
    """Export all 73 verified schemes as clean Markdown for Sarvam Cowork's Knowledge Base."""
    schemes = list_scheme_definitions()
    central = [s for s in schemes if s.jurisdiction == "CENTRAL"]
    states = sorted([s for s in schemes if s.jurisdiction == "STATE"], key=lambda x: (x.state_name or "", x.name))

    lines: list[str] = [
        "# LokMitra Verified Welfare Scheme Catalog",
        "",
        f"- **Total Schemes:** {len(schemes)} ({len(central)} Central + {len(states)} State/UT)",
        f"- **States & Union Territories Covered:** {len({s.state_name for s in states if s.state_name})} / 36",
        f"- **Supported Languages:** {len(SARVAM_LANGUAGES)} (English + 22 Scheduled Indian Languages)",
        "",
        "## Central Government Schemes",
        "",
    ]
    for s in central:
        docs = ", ".join(s.required_documents)
        lines.extend(
            [
                f"### {s.name} (`{s.scheme_id}`)",
                f"- **Department:** {s.department}",
                f"- **Category:** {s.category}",
                f"- **Benefit:** {s.benefit_summary}",
                f"- **Eligibility:** {s.eligibility_summary}",
                f"- **Required Documents:** {docs}",
                f"- **Official Portal:** {s.application_url}",
                f"- **Last Verified:** {s.last_verified_date}",
                "",
            ]
        )

    lines.extend(["## State & Union Territory Flagship Schemes", ""])
    for s in states:
        docs = ", ".join(s.required_documents)
        lines.extend(
            [
                f"### {s.name} — {s.state_name} (`{s.scheme_id}`)",
                f"- **Department:** {s.department}",
                f"- **Category:** {s.category}",
                f"- **Benefit:** {s.benefit_summary}",
                f"- **Eligibility:** {s.eligibility_summary}",
                f"- **Required Documents:** {docs}",
                f"- **Official Portal:** {s.application_url}",
                f"- **Last Verified:** {s.last_verified_date}",
                "",
            ]
        )

    return PlainTextResponse(content="\n".join(lines), media_type="text/markdown; charset=utf-8")

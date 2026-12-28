"""A2UI (Agent-to-UI) declarative surface builder for Saarthi.

Builds rich, deterministic, typed UI component payloads (KPI cards, comparison/checklist
tables, category visual cards, verified official portal URLs, and follow-up chips)
strictly grounded in LokMitra's verified scheme catalog and citizen document records.
"""

from __future__ import annotations

from typing import Any, Optional
from urllib.parse import urlparse

from app.integrations.sarvam.prism import PrismDecisionResult
from app.services.scheme_catalog import SchemeDefinition

_CATEGORY_VISUAL_KEY = {
    "AGRICULTURE": "agriculture",
    "HEALTHCARE": "healthcare",
    "EDUCATION": "education",
    "HOUSING": "housing",
    "SOCIAL_SECURITY": "social_security",
    "WOMEN_AND_CHILD": "women_child",
}


def _short_domain(url: str) -> str:
    try:
        host = urlparse(url).hostname or ""
        return host.removeprefix("www.")
    except Exception:
        return ""


def build_a2ui_surface(
    *,
    surface_id: str,
    relevant_schemes: list[SchemeDefinition],
    matched_scheme: Optional[SchemeDefinition],
    user_doc_status_by_type: dict[str, tuple[str, str]],
    eligibility_outcome: Optional[str],
    state_name: Optional[str],
    prism: Optional[PrismDecisionResult],
    mode: str = "chat",
) -> dict[str, Any]:
    """Return an A2UI v1.0 declarative JSON payload for Chat or Live Call surfaces."""
    components: list[dict[str, Any]] = []
    verified_count = sum(1 for st, _src in user_doc_status_by_type.values() if st == "verified")
    central_count = sum(1 for s in relevant_schemes if s.jurisdiction == "CENTRAL")
    state_count = sum(1 for s in relevant_schemes if s.jurisdiction == "STATE")

    if matched_scheme is not None:
        cat_key = _CATEGORY_VISUAL_KEY.get((matched_scheme.category or "").upper(), "general")
        # 1. Visual Scheme Banner Card (associated image + official badge)
        components.append(
            {
                "type": "image",
                "title": matched_scheme.name,
                "subtitle": f"{matched_scheme.department} · {matched_scheme.state_name or 'Central Govt'}",
                "badge": matched_scheme.category.replace("_", " ").title(),
                "image_key": cat_key,
                "summary": matched_scheme.benefit_summary,
                "scheme_id": matched_scheme.scheme_id,
            }
        )

        # 2. KPI Cards Row
        mandatory_reqs = [r for r in matched_scheme.document_requirements if r.mandatory]
        ready_mandatory = sum(
            1 for r in mandatory_reqs if user_doc_status_by_type.get(r.document_type, ("", ""))[0] == "verified"
        )
        outcome_label = {
            "eligible": "Eligible",
            "ineligible": "Not Eligible",
            "manual_review_required": "Review Needed",
            "insufficient_evidence": "Docs Needed",
        }.get((eligibility_outcome or "").lower(), "Check Docs")
        outcome_tone = {
            "eligible": "verified",
            "ineligible": "danger",
            "manual_review_required": "saffron",
        }.get((eligibility_outcome or "").lower(), "primary")

        kpis = [
            {"label": "Eligibility", "value": outcome_label, "tone": outcome_tone},
            {"label": "Mandatory Docs", "value": f"{ready_mandatory} / {len(mandatory_reqs)}", "tone": "verified" if ready_mandatory == len(mandatory_reqs) and mandatory_reqs else "saffron"},
            {"label": "Jurisdiction", "value": matched_scheme.state_name or "Central", "tone": "primary"},
        ]
        if prism is not None:
            kpis.append({"label": "Prism Intent", "value": f"{prism.intent.replace('_', ' ').title()} ({round(prism.confidence * 100)}%)", "tone": "neutral"})
        components.append({"type": "kpi_row", "items": kpis})

        # 3. Document Checklist Table
        doc_rows: list[list[str]] = []
        for req in matched_scheme.document_requirements:
            st, src = user_doc_status_by_type.get(req.document_type, ("missing", ""))
            if st == "verified" and src == "digilocker":
                status_text = "DigiLocker Verified"
            elif st == "verified":
                status_text = "Verified"
            elif st == "manual_review" and src == "manual_upload":
                status_text = "Verified by User"
            elif st == "manual_review":
                status_text = "In Review"
            elif st in {"needs_correction", "rejected"}:
                status_text = "Needs Correction"
            else:
                status_text = "Missing"
            doc_rows.append(
                [
                    req.display_name,
                    "Mandatory" if req.mandatory else "Optional",
                    status_text,
                ]
            )
        if doc_rows and mode == "chat":
            components.append(
                {
                    "type": "table",
                    "title": f"{matched_scheme.name} — Document Checklist",
                    "columns": ["Document", "Type", "Status"],
                    "rows": doc_rows,
                }
            )

        # 4. Live Official Portal URLs
        links: list[dict[str, str]] = []
        if matched_scheme.application_url:
            dom = _short_domain(matched_scheme.application_url)
            links.append(
                {
                    "label": f"{matched_scheme.name} Official Portal",
                    "url": matched_scheme.application_url,
                    "meta": f"Verified {matched_scheme.last_verified_date}" if matched_scheme.last_verified_date else dom,
                }
            )
        links.append(
            {
                "label": "myScheme National Directory",
                "url": "https://www.myscheme.gov.in/",
                "meta": "myscheme.gov.in",
            }
        )
        components.append({"type": "links", "title": "Live Official Portals", "items": links})

        # 5. Dynamic follow-up suggestions
        missing_first = next(
            (r.display_name for r in mandatory_reqs if user_doc_status_by_type.get(r.document_type, ("", ""))[0] != "verified"),
            None,
        )
        suggestions: list[str] = []
        if missing_first:
            suggestions.append(f"How do I upload {missing_first}?")
        suggestions.append(f"Step-by-step guide to apply for {matched_scheme.name}")
        other = next((s for s in relevant_schemes if s.scheme_id != matched_scheme.scheme_id), None)
        if other:
            suggestions.append(f"Compare with {other.name}")
        components.append({"type": "suggestions", "items": suggestions[:3]})
    else:
        # Overview surface: KPIs + Scheme Comparison Table + Live Portals
        kpis = [
            {"label": "Matched Schemes", "value": str(len(relevant_schemes)), "tone": "primary"},
            {"label": "Central / State", "value": f"{central_count} / {state_count}", "tone": "saffron"},
            {"label": "Verified Docs", "value": str(verified_count), "tone": "verified"},
        ]
        if state_name:
            kpis.append({"label": "Region", "value": state_name, "tone": "neutral"})
        components.append({"type": "kpi_row", "items": kpis})

        if relevant_schemes and mode == "chat":
            top = relevant_schemes[:5]
            components.append(
                {
                    "type": "image",
                    "title": top[0].name,
                    "subtitle": f"{top[0].department} · {top[0].state_name or 'Central Govt'}",
                    "badge": top[0].category.replace("_", " ").title(),
                    "image_key": _CATEGORY_VISUAL_KEY.get((top[0].category or "").upper(), "general"),
                    "summary": top[0].benefit_summary,
                    "scheme_id": top[0].scheme_id,
                }
            )
            components.append(
                {
                    "type": "table",
                    "title": "Schemes Available For You",
                    "columns": ["Scheme", "Scope", "Key Benefit"],
                    "rows": [
                        [
                            s.name,
                            s.state_name or "Central",
                            (s.benefit_summary[:72] + "…") if len(s.benefit_summary) > 72 else s.benefit_summary,
                        ]
                        for s in top
                    ],
                }
            )
            links = [
                {
                    "label": s.name,
                    "url": s.application_url,
                    "meta": _short_domain(s.application_url),
                }
                for s in top
                if s.application_url
            ]
            if links:
                components.append({"type": "links", "title": "Live Official Portals", "items": links[:4]})

            components.append(
                {
                    "type": "suggestions",
                    "items": [
                        f"Check my eligibility for {top[0].name}",
                        "Which documents should I upload first?",
                        "Switch language to Hindi",
                    ],
                }
            )

    return {
        "version": "a2ui/1.0",
        "surface_id": surface_id,
        "agent_name": "Saarthi",
        "components": components,
    }

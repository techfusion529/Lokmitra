"""A2UI (Agent-to-UI) declarative surface builder for Saarthi.

Builds rich, deterministic, typed UI component payloads (KPI cards, comparison/checklist
tables, category visual cards, verified official portal URLs, and follow-up chips)
ONLY when genuinely relevant to the citizen's query — never dumping unrelated schemes
on greetings or unmatched questions.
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

_OVERVIEW_TRIGGERS = (
    "all schemes",
    "list schemes",
    "available schemes",
    "compare schemes",
    "show schemes",
    "what schemes",
    "which schemes",
    "eligible for",
    "schemes for me",
    "overview",
)

_DOC_TRIGGERS = (
    "document",
    "documents",
    "upload",
    "digilocker",
    "aadhaar",
    "pan",
    "income certificate",
    "ration card",
    "domicile",
    "marksheet",
    "checklist",
)


def _short_domain(url: str) -> str:
    try:
        host = urlparse(url).hostname or ""
        return host.removeprefix("www.")
    except Exception:
        return ""


def _is_overview_query(utterance: str) -> bool:
    q = (utterance or "").lower()
    return any(tok in q for tok in _OVERVIEW_TRIGGERS)


def _is_doc_query(utterance: str) -> bool:
    q = (utterance or "").lower()
    return any(tok in q for tok in _DOC_TRIGGERS)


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
    utterance: str = "",
) -> dict[str, Any]:
    """Return an A2UI v1.0 declarative JSON payload strictly matched to the user's intent."""
    components: list[dict[str, Any]] = []
    verified_count = sum(1 for st, _src in user_doc_status_by_type.values() if st == "verified")
    central_count = sum(1 for s in relevant_schemes if s.jurisdiction == "CENTRAL")
    state_count = sum(1 for s in relevant_schemes if s.jurisdiction == "STATE")

    if matched_scheme is not None:
        cat_key = _CATEGORY_VISUAL_KEY.get((matched_scheme.category or "").upper(), "general")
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
            {
                "label": "Mandatory Docs",
                "value": f"{ready_mandatory} / {len(mandatory_reqs)}",
                "tone": "verified" if ready_mandatory == len(mandatory_reqs) and mandatory_reqs else "saffron",
            },
            {"label": "Jurisdiction", "value": matched_scheme.state_name or "Central", "tone": "primary"},
        ]
        if prism is not None:
            kpis.append({"label": "Intent", "value": f"{prism.intent.replace('_', ' ').title()}", "tone": "neutral"})
        components.append({"type": "kpi_row", "items": kpis})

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
            doc_rows.append([req.display_name, "Mandatory" if req.mandatory else "Optional", status_text])
        if doc_rows and mode == "chat":
            components.append(
                {
                    "type": "table",
                    "title": f"{matched_scheme.name} — Document Checklist",
                    "columns": ["Document", "Type", "Status"],
                    "rows": doc_rows,
                }
            )

        links: list[dict[str, str]] = []
        if matched_scheme.application_url:
            dom = _short_domain(matched_scheme.application_url)
            links.append(
                {
                    "label": f"{matched_scheme.name} Portal",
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
        components.append({"type": "links", "title": "Official Portals", "items": links})

        missing_first = next(
            (r.display_name for r in mandatory_reqs if user_doc_status_by_type.get(r.document_type, ("", ""))[0] != "verified"),
            None,
        )
        suggestions: list[str] = []
        if missing_first:
            suggestions.append(f"How do I upload {missing_first}?")
        suggestions.append(f"How to apply for {matched_scheme.name}")
        other = next((s for s in relevant_schemes if s.scheme_id != matched_scheme.scheme_id), None)
        if other:
            suggestions.append(f"Compare with {other.name}")
        components.append({"type": "suggestions", "items": suggestions[:3]})
    elif _is_overview_query(utterance) and mode == "chat":
        # User explicitly asked to list / compare available schemes
        kpis = [
            {"label": "Matched Schemes", "value": str(len(relevant_schemes)), "tone": "primary"},
            {"label": "Central / State", "value": f"{central_count} / {state_count}", "tone": "saffron"},
            {"label": "Verified Docs", "value": str(verified_count), "tone": "verified"},
        ]
        if state_name:
            kpis.append({"label": "Region", "value": state_name, "tone": "neutral"})
        components.append({"type": "kpi_row", "items": kpis})

        if relevant_schemes:
            top = relevant_schemes[:5]
            components.append(
                {
                    "type": "table",
                    "title": "Currently Loaded Schemes For You",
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
                {"label": s.name, "url": s.application_url, "meta": _short_domain(s.application_url)}
                for s in top
                if s.application_url
            ]
            links.append({"label": "Explore myScheme Directory", "url": "https://www.myscheme.gov.in/", "meta": "myscheme.gov.in"})
            components.append({"type": "links", "title": "Official Portals", "items": links[:4]})
    elif _is_doc_query(utterance) and mode == "chat":
        # Show citizen's verified docs summary only (no unrelated scheme dump!)
        components.append(
            {
                "type": "kpi_row",
                "items": [
                    {"label": "Saved Docs", "value": str(len(user_doc_status_by_type)), "tone": "primary"},
                    {"label": "Verified", "value": str(verified_count), "tone": "verified" if verified_count else "saffron"},
                    {"label": "Region", "value": state_name or "India", "tone": "neutral"},
                ],
            }
        )
        components.append(
            {
                "type": "suggestions",
                "items": ["Which schemes fit my profile?", "Help with DigiLocker setup"],
            }
        )
    elif mode == "chat":
        # General greeting / open-ended discovery: lightweight helpful pills ONLY — ZERO PM-KISAN / PM-JAY spam!
        components.append(
            {
                "type": "suggestions",
                "items": [
                    "I'm a student looking for support",
                    "Show health & family schemes",
                    "Compare schemes available for me",
                ],
            }
        )

    return {
        "version": "a2ui/1.0",
        "surface_id": surface_id,
        "agent_name": "Saarthi",
        "components": components,
    }

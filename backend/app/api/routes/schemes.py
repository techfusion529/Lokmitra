"""Localized Central and State/District welfare scheme discovery endpoints."""

from __future__ import annotations

from typing import List, Optional

from fastapi import APIRouter, Depends, HTTPException, Query
from pydantic import BaseModel
from sqlalchemy.orm import Session

from app.core.config import get_settings
from app.core.database import get_db
from app.services.sarvam_service import SarvamService
from app.services.scheme_catalog import get_scheme_definition, list_scheme_definitions

router = APIRouter(prefix="/api/v1/schemes", tags=["Schemes"])


class SchemeSummary(BaseModel):
    scheme_id: str
    name: str
    department: str
    jurisdiction: str
    state_name: Optional[str] = None
    district_names: List[str] = []
    district_scope: Optional[str] = None
    category: str
    benefit_summary: str
    eligibility_summary: str
    required_documents: List[str] = []
    application_url: Optional[str] = None
    last_verified_date: Optional[str] = None


class SchemeDetail(BaseModel):
    scheme_id: str
    name: str
    department: str
    jurisdiction: str
    state_name: Optional[str] = None
    district_name: Optional[str] = None
    category: str
    description: str
    benefits: List[str] = []
    eligibility_conditions: List[str] = []
    required_documents: List[str] = []
    application_procedure: List[str] = []
    official_source_url: Optional[str] = None
    last_verified_date: Optional[str] = None
    freshness_status: str = "VERIFIED"


@router.get("", response_model=List[SchemeSummary])
async def list_schemes(
    state: Optional[str] = Query(default=None),
    district: Optional[str] = Query(default=None),
    language: str = Query(default="en"),
    db: Session = Depends(get_db),
) -> List[SchemeSummary]:
    sarvam = SarvamService(get_settings(), db)
    results: List[SchemeSummary] = []
    norm_state = (state or "").strip().lower()
    for scheme in list_scheme_definitions():
        if norm_state and scheme.state_name and scheme.state_name.strip().lower() != norm_state:
            continue
        scope = (
            f"All districts in {scheme.state_name}"
            if scheme.state_name
            else f"All India · Active in {district or 'your district'}"
        )
        localized = await sarvam.translate_scheme_payload(
            scheme_id=f"{scheme.scheme_id}:summary:v2",
            language_code=language,
            fields={
                "name": scheme.name,
                "department": scheme.department,
                "benefit_summary": scheme.benefit_summary,
                "eligibility_summary": scheme.eligibility_summary,
                "district_scope": scope,
                "required_documents": list(scheme.required_documents),
            },
        )
        results.append(
            SchemeSummary(
                scheme_id=scheme.scheme_id,
                name=localized["name"],
                department=localized["department"],
                jurisdiction=scheme.jurisdiction,
                state_name=scheme.state_name,
                district_names=[district] if district else [],
                district_scope=localized["district_scope"],
                category=scheme.category,
                benefit_summary=localized["benefit_summary"],
                eligibility_summary=localized["eligibility_summary"],
                required_documents=localized["required_documents"],
                application_url=scheme.application_url,
                last_verified_date=scheme.last_verified_date,
            )
        )
    return results


@router.get("/{scheme_id}", response_model=SchemeDetail)
async def get_scheme_detail(
    scheme_id: str,
    district: Optional[str] = Query(default=None),
    language: str = Query(default="en"),
    db: Session = Depends(get_db),
) -> SchemeDetail:
    scheme = get_scheme_definition(scheme_id)
    if scheme is None:
        raise HTTPException(status_code=404, detail="Scheme not found")
    sarvam = SarvamService(get_settings(), db)
    base_steps = [
        "Review scheme document requirements and DigiLocker availability.",
        "Connect DigiLocker for supported IDs (Aadhaar, PAN, Driving Licence) or upload remaining certificates manually.",
        "Review unified verification status, readiness, and deterministic eligibility report.",
        f"Complete final application on the official portal ({scheme.application_url}).",
    ]
    localized = await sarvam.translate_scheme_payload(
        scheme_id=f"{scheme.scheme_id}:detail",
        language_code=language,
        fields={
            "name": scheme.name,
            "department": scheme.department,
            "description": scheme.benefit_summary,
            "benefits": [scheme.benefit_summary],
            "eligibility_conditions": [rule.requirement for rule in scheme.rules],
            "application_procedure": base_steps,
        },
    )
    return SchemeDetail(
        scheme_id=scheme.scheme_id,
        name=localized["name"],
        department=localized["department"],
        jurisdiction=scheme.jurisdiction,
        state_name=scheme.state_name,
        district_name=district,
        category=scheme.category,
        description=localized["description"],
        benefits=localized["benefits"],
        eligibility_conditions=localized["eligibility_conditions"],
        required_documents=scheme.required_documents,
        application_procedure=localized["application_procedure"],
        official_source_url=scheme.application_url,
        last_verified_date=scheme.last_verified_date,
        freshness_status="VERIFIED",
    )

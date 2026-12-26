"""Official scheme definitions with configurable document requirements and eligibility rules."""

from __future__ import annotations

from dataclasses import dataclass, field
from typing import Any, Optional


@dataclass(frozen=True)
class SchemeDocumentRequirement:
    """Configurable per-scheme document requirement (never a hardcoded universal list)."""

    document_type: str
    display_name: str
    description: str
    mandatory: bool = True
    accepted_formats: tuple[str, ...] = ("pdf", "jpg", "jpeg", "png")
    required_fields: tuple[str, ...] = ()
    check_expiry: bool = False


@dataclass(frozen=True)
class SchemeCriterionRule:
    criterion_id: str
    requirement: str
    field_name: str
    operator: str  # eq | lte | gte | exists
    expected_value: Any
    required_doc_type: str
    required_doc_label: str


@dataclass(frozen=True)
class SchemeDefinition:
    scheme_id: str
    name: str
    department: str
    jurisdiction: str  # CENTRAL | STATE
    state_name: Optional[str]
    category: str
    benefit_summary: str
    eligibility_summary: str
    document_requirements: list[SchemeDocumentRequirement] = field(default_factory=list)
    application_url: str = ""
    last_verified_date: str = ""
    rules: list[SchemeCriterionRule] = field(default_factory=list)

    @property
    def required_documents(self) -> list[str]:
        return [req.display_name for req in self.document_requirements]


SCHEME_DEFINITIONS: dict[str, SchemeDefinition] = {
    "wb-student-scholarship": SchemeDefinition(
        scheme_id="wb-student-scholarship",
        name="West Bengal Student Scholarship",
        department="Higher Education Department, West Bengal",
        jurisdiction="STATE",
        state_name="West Bengal",
        category="EDUCATION",
        benefit_summary="Annual scholarship grant for meritorious students domiciled in West Bengal.",
        eligibility_summary="West Bengal domicile, annual family income ≤ ₹2,50,000, academic score ≥ 60%.",
        document_requirements=[
            SchemeDocumentRequirement(
                document_type="aadhaar",
                display_name="Identity Proof (Aadhaar)",
                description="Verifies applicant identity and basic details.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("holder_name",),
            ),
            SchemeDocumentRequirement(
                document_type="domicile_certificate",
                display_name="Domicile Certificate",
                description="Confirms West Bengal state residency.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("domicile_state",),
            ),
            SchemeDocumentRequirement(
                document_type="income_certificate",
                display_name="Income Certificate",
                description="Verifies annual family income is within the scholarship threshold.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("annual_family_income",),
                check_expiry=True,
            ),
            SchemeDocumentRequirement(
                document_type="academic_marksheet",
                display_name="Academic Marksheet",
                description="Confirms previous examination score meets the 60% minimum.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("academic_percentage",),
            ),
            SchemeDocumentRequirement(
                document_type="caste_certificate",
                display_name="Caste Certificate",
                description="Required only if applying under a reserved category.",
                mandatory=False,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
            ),
            SchemeDocumentRequirement(
                document_type="bank_proof",
                display_name="Bank Account Proof",
                description="Used for Direct Benefit Transfer (DBT) disbursement.",
                mandatory=False,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
            ),
        ],
        application_url="https://svmcm.wbhed.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            SchemeCriterionRule(
                criterion_id="wb-domicile",
                requirement="State domicile must be West Bengal",
                field_name="domicile_state",
                operator="eq",
                expected_value="West Bengal",
                required_doc_type="domicile_certificate",
                required_doc_label="Domicile Certificate",
            ),
            SchemeCriterionRule(
                criterion_id="wb-income",
                requirement="Annual family income must be ₹2,50,000 or below",
                field_name="annual_family_income",
                operator="lte",
                expected_value=250000,
                required_doc_type="income_certificate",
                required_doc_label="Income Certificate",
            ),
            SchemeCriterionRule(
                criterion_id="wb-marks",
                requirement="Academic qualification score must be at least 60%",
                field_name="academic_percentage",
                operator="gte",
                expected_value=60.0,
                required_doc_type="academic_marksheet",
                required_doc_label="Academic Marksheet",
            ),
        ],
    ),
    "pm-kisan": SchemeDefinition(
        scheme_id="pm-kisan",
        name="PM-KISAN Samman Nidhi",
        department="Ministry of Agriculture & Farmers Welfare",
        jurisdiction="CENTRAL",
        state_name=None,
        category="AGRICULTURE",
        benefit_summary="₹6,000 per year in three installments via Direct Benefit Transfer.",
        eligibility_summary="Cultivable landholding farmer families subject to exclusion criteria.",
        document_requirements=[
            SchemeDocumentRequirement(
                document_type="aadhaar",
                display_name="Aadhaar e-KYC",
                description="Mandatory identity verification for DBT transfers.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("holder_name",),
            ),
            SchemeDocumentRequirement(
                document_type="pan",
                display_name="PAN Card",
                description="Optional tax-payer exclusion check.",
                mandatory=False,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
            ),
            SchemeDocumentRequirement(
                document_type="land_record",
                display_name="Land Ownership Record (Khatauni)",
                description="Confirms cultivable landholding status.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
            ),
        ],
        application_url="https://pmkisan.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            SchemeCriterionRule(
                criterion_id="pmkisan-ekyc",
                requirement="Identity and address evidence verified",
                field_name="holder_name",
                operator="exists",
                expected_value=True,
                required_doc_type="aadhaar",
                required_doc_label="Aadhaar e-KYC",
            ),
            SchemeCriterionRule(
                criterion_id="pmkisan-income-check",
                requirement="Annual household income check for exclusion criteria (≤ ₹6,00,000 indicator)",
                field_name="annual_family_income",
                operator="lte",
                expected_value=600000,
                required_doc_type="income_certificate",
                required_doc_label="Income Certificate",
            ),
        ],
    ),
    "pmjay": SchemeDefinition(
        scheme_id="pmjay",
        name="Ayushman Bharat (PM-JAY)",
        department="National Health Authority",
        jurisdiction="CENTRAL",
        state_name=None,
        category="HEALTHCARE",
        benefit_summary="Up to ₹5 lakh cashless hospital cover per family per year.",
        eligibility_summary="SECC-2011 / NFSA Ration Card households and eligible senior citizens (70+).",
        document_requirements=[
            SchemeDocumentRequirement(
                document_type="aadhaar",
                display_name="Aadhaar e-KYC",
                description="Verifies beneficiary identity at empanelled hospitals.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("holder_name",),
            ),
            SchemeDocumentRequirement(
                document_type="ration_card",
                display_name="Digital Ration Card (NFSA)",
                description="Confirms eligible family entitlement under NFSA.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("domicile_state",),
            ),
        ],
        application_url="https://beneficiary.nha.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            SchemeCriterionRule(
                criterion_id="pmjay-identity",
                requirement="Beneficiary identity confirmed",
                field_name="holder_name",
                operator="exists",
                expected_value=True,
                required_doc_type="aadhaar",
                required_doc_label="Aadhaar e-KYC",
            ),
            SchemeCriterionRule(
                criterion_id="pmjay-state",
                requirement="State/UT residence recorded",
                field_name="domicile_state",
                operator="exists",
                expected_value=True,
                required_doc_type="ration_card",
                required_doc_label="Digital Ration Card (NFSA)",
            ),
        ],
    ),
    "up-women-pension": SchemeDefinition(
        scheme_id="up-women-pension",
        name="UP Destitute Women Pension Scheme",
        department="Dept. of Women Welfare, Uttar Pradesh",
        jurisdiction="STATE",
        state_name="Uttar Pradesh",
        category="SOCIAL_SECURITY",
        benefit_summary="₹1,000 monthly DBT financial assistance for eligible women residents.",
        eligibility_summary="Uttar Pradesh resident, annual household income ≤ ₹2,00,000.",
        document_requirements=[
            SchemeDocumentRequirement(
                document_type="aadhaar",
                display_name="Identity Proof (Aadhaar)",
                description="Confirms applicant identity for DBT pension payments.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("holder_name",),
            ),
            SchemeDocumentRequirement(
                document_type="domicile_certificate",
                display_name="Domicile Certificate",
                description="Confirms residency in Uttar Pradesh.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("domicile_state",),
            ),
            SchemeDocumentRequirement(
                document_type="income_certificate",
                display_name="Income Certificate",
                description="Confirms annual household income ≤ ₹2,00,000.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
                required_fields=("annual_family_income",),
                check_expiry=True,
            ),
            SchemeDocumentRequirement(
                document_type="bank_proof",
                display_name="Bank Account Proof",
                description="Required for monthly pension credit.",
                mandatory=True,
                accepted_formats=("pdf", "jpg", "jpeg", "png"),
            ),
        ],
        application_url="https://sspy-up.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            SchemeCriterionRule(
                criterion_id="up-domicile",
                requirement="State domicile must be Uttar Pradesh",
                field_name="domicile_state",
                operator="eq",
                expected_value="Uttar Pradesh",
                required_doc_type="domicile_certificate",
                required_doc_label="Domicile Certificate",
            ),
            SchemeCriterionRule(
                criterion_id="up-income",
                requirement="Annual family income must be ₹2,00,000 or below",
                field_name="annual_family_income",
                operator="lte",
                expected_value=200000,
                required_doc_type="income_certificate",
                required_doc_label="Income Certificate",
            ),
        ],
    ),
}


def get_scheme_definition(scheme_id: str) -> Optional[SchemeDefinition]:
    return SCHEME_DEFINITIONS.get(scheme_id)


def list_scheme_definitions() -> list[SchemeDefinition]:
    return list(SCHEME_DEFINITIONS.values())

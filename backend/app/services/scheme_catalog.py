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


def _doc(
    document_type: str,
    display_name: str,
    description: str,
    *,
    mandatory: bool = True,
    required_fields: tuple[str, ...] = (),
    check_expiry: bool = False,
) -> SchemeDocumentRequirement:
    return SchemeDocumentRequirement(
        document_type=document_type,
        display_name=display_name,
        description=description,
        mandatory=mandatory,
        accepted_formats=("pdf", "jpg", "jpeg", "png"),
        required_fields=required_fields,
        check_expiry=check_expiry,
    )


def _rule(
    criterion_id: str,
    requirement: str,
    field_name: str,
    operator: str,
    expected_value: Any,
    required_doc_type: str,
    required_doc_label: str,
) -> SchemeCriterionRule:
    return SchemeCriterionRule(
        criterion_id=criterion_id,
        requirement=requirement,
        field_name=field_name,
        operator=operator,
        expected_value=expected_value,
        required_doc_type=required_doc_type,
        required_doc_label=required_doc_label,
    )


_AADHAAR_REQ = _doc(
    "aadhaar",
    "Identity Proof (Aadhaar)",
    "Verifies applicant identity and basic details.",
    required_fields=("holder_name",),
)
_BANK_REQ = _doc(
    "bank_proof",
    "Bank Account Proof",
    "Used for Direct Benefit Transfer (DBT) credit.",
)
_RATION_REQ = _doc(
    "ration_card",
    "Digital Ration Card (NFSA)",
    "Confirms household food/welfare entitlement.",
    required_fields=("domicile_state",),
)
_LAST_VERIFIED = "2026-12-29"


SCHEME_DEFINITIONS: dict[str, SchemeDefinition] = {
    # ==================== EXISTING CORE SCHEMES (PRESERVED) ====================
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
            _AADHAAR_REQ,
            _doc("domicile_certificate", "Domicile Certificate", "Confirms West Bengal state residency.", required_fields=("domicile_state",)),
            _doc("income_certificate", "Income Certificate", "Verifies annual family income is within the scholarship threshold.", required_fields=("annual_family_income",), check_expiry=True),
            _doc("academic_marksheet", "Academic Marksheet", "Confirms previous examination score meets the 60% minimum.", required_fields=("academic_percentage",)),
            _doc("caste_certificate", "Caste Certificate", "Required only if applying under a reserved category.", mandatory=False),
            _doc("bank_proof", "Bank Account Proof", "Used for Direct Benefit Transfer (DBT) disbursement.", mandatory=False),
        ],
        application_url="https://svmcm.wbhed.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            _rule("wb-domicile", "State domicile must be West Bengal", "domicile_state", "eq", "West Bengal", "domicile_certificate", "Domicile Certificate"),
            _rule("wb-income", "Annual family income must be ₹2,50,000 or below", "annual_family_income", "lte", 250000, "income_certificate", "Income Certificate"),
            _rule("wb-marks", "Academic qualification score must be at least 60%", "academic_percentage", "gte", 60.0, "academic_marksheet", "Academic Marksheet"),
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
            _doc("aadhaar", "Aadhaar e-KYC", "Mandatory identity verification for DBT transfers.", required_fields=("holder_name",)),
            _doc("pan", "PAN Card", "Optional tax-payer exclusion check.", mandatory=False),
            _doc("land_record", "Land Ownership Record (Khatauni)", "Confirms cultivable landholding status."),
        ],
        application_url="https://pmkisan.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            _rule("pmkisan-ekyc", "Identity and address evidence verified", "holder_name", "exists", True, "aadhaar", "Aadhaar e-KYC"),
            _rule("pmkisan-income-check", "Annual household income check for exclusion criteria (≤ ₹6,00,000 indicator)", "annual_family_income", "lte", 600000, "income_certificate", "Income Certificate"),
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
            _doc("aadhaar", "Aadhaar e-KYC", "Verifies beneficiary identity at empanelled hospitals.", required_fields=("holder_name",)),
            _RATION_REQ,
        ],
        application_url="https://beneficiary.nha.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            _rule("pmjay-identity", "Beneficiary identity confirmed", "holder_name", "exists", True, "aadhaar", "Aadhaar e-KYC"),
            _rule("pmjay-state", "State/UT residence recorded", "domicile_state", "exists", True, "ration_card", "Digital Ration Card (NFSA)"),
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
            _AADHAAR_REQ,
            _doc("domicile_certificate", "Domicile Certificate", "Confirms residency in Uttar Pradesh.", required_fields=("domicile_state",)),
            _doc("income_certificate", "Income Certificate", "Confirms annual household income ≤ ₹2,00,000.", required_fields=("annual_family_income",), check_expiry=True),
            _BANK_REQ,
        ],
        application_url="https://sspy-up.gov.in/",
        last_verified_date="2026-11-15",
        rules=[
            _rule("up-domicile", "State domicile must be Uttar Pradesh", "domicile_state", "eq", "Uttar Pradesh", "domicile_certificate", "Domicile Certificate"),
            _rule("up-income", "Annual family income must be ₹2,00,000 or below", "annual_family_income", "lte", 200000, "income_certificate", "Income Certificate"),
        ],
    ),

    # ==================== CENTRAL: AGRICULTURE ====================
    "pmfby": SchemeDefinition(
        scheme_id="pmfby",
        name="Pradhan Mantri Fasal Bima Yojana (PMFBY)",
        department="Ministry of Agriculture & Farmers Welfare",
        jurisdiction="CENTRAL",
        state_name=None,
        category="AGRICULTURE",
        benefit_summary="Low-premium comprehensive crop insurance covering sowing to post-harvest losses.",
        eligibility_summary="All farmers growing notified crops in notified areas (loanee & non-loanee).",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("land_record", "Land Record / Sowing Certificate", "Confirms cultivated land parcel and crop area."),
            _BANK_REQ,
        ],
        application_url="https://pmfby.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("pmfby-id", "Farmer identity verified via Aadhaar", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "kcc": SchemeDefinition(
        scheme_id="kcc",
        name="Kisan Credit Card (KCC)",
        department="Ministry of Finance & Dept. of Agriculture",
        jurisdiction="CENTRAL",
        state_name=None,
        category="AGRICULTURE",
        benefit_summary="Short-term subsidized crop & working-capital credit at effective 4% interest on prompt repayment.",
        eligibility_summary="Owner-cultivators, tenant farmers, sharecroppers, and animal husbandry/fisheries farmers.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("pan", "PAN Card", "Required for higher credit limit assessments.", mandatory=False),
            _doc("land_record", "Land Ownership / Tenancy Record", "Verifies agricultural activity and acreage."),
            _BANK_REQ,
        ],
        application_url="https://www.myscheme.gov.in/schemes/kcc",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("kcc-id", "Applicant identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),

    # ==================== CENTRAL: HEALTHCARE ====================
    "pm-jan-aushadhi": SchemeDefinition(
        scheme_id="pm-jan-aushadhi",
        name="PM Bhartiya Janaushadhi Pariyojana",
        department="Dept. of Pharmaceuticals, Govt. of India",
        jurisdiction="CENTRAL",
        state_name=None,
        category="HEALTHCARE",
        benefit_summary="Quality generic medicines at 50%–90% lower prices through 10,000+ Janaushadhi Kendras.",
        eligibility_summary="Open to all Indian citizens; zero income or card restrictions.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("health_card", "Prescription / Health Record", "Optional prescription for scheduled medicines.", mandatory=False),
        ],
        application_url="https://janaushadhi.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("pmbjp-id", "Citizen identity available (optional for OTC)", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "abha-health-id": SchemeDefinition(
        scheme_id="abha-health-id",
        name="Ayushman Bharat Digital Mission (ABHA ID)",
        department="National Health Authority",
        jurisdiction="CENTRAL",
        state_name=None,
        category="HEALTHCARE",
        benefit_summary="Free 14-digit digital health ID linking prescriptions, lab reports, and hospital records nationwide.",
        eligibility_summary="Available free to every resident of India with Aadhaar or Driving Licence.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("driving_licence", "Driving Licence (Alternative ID)", "Accepted if Aadhaar is not used for creation.", mandatory=False),
        ],
        application_url="https://abha.abdm.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("abha-id", "Valid identity document verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),

    # ==================== CENTRAL: EDUCATION & SKILLS ====================
    "nsp-post-matric": SchemeDefinition(
        scheme_id="nsp-post-matric",
        name="NSP Post-Matric Scholarship",
        department="National Scholarship Portal, Govt. of India",
        jurisdiction="CENTRAL",
        state_name=None,
        category="EDUCATION",
        benefit_summary="Tuition reimbursement and annual maintenance allowance for Class 11 to PhD students.",
        eligibility_summary="Annual family income ≤ ₹2,50,000, enrolled in a recognized post-matric institution.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("income_certificate", "Income Certificate", "Confirms annual family income ≤ ₹2,50,000.", required_fields=("annual_family_income",), check_expiry=True),
            _doc("academic_marksheet", "Previous Year Marksheet", "Verifies qualifying exam pass status.", required_fields=("academic_percentage",)),
            _doc("enrollment_proof", "Bonafide / Enrollment Proof", "Confirms current admission at a recognized college/school."),
            _doc("caste_certificate", "Category / Caste Certificate", "Required for SC/ST/OBC/Minority category schemes.", mandatory=False),
            _BANK_REQ,
        ],
        application_url="https://scholarships.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("nsp-income", "Annual family income must be ₹2,50,000 or below", "annual_family_income", "lte", 250000, "income_certificate", "Income Certificate"),
            _rule("nsp-marks", "Previous academic score must be at least 50%", "academic_percentage", "gte", 50.0, "academic_marksheet", "Previous Year Marksheet"),
        ],
    ),
    "pm-vidyalaxmi": SchemeDefinition(
        scheme_id="pm-vidyalaxmi",
        name="PM-Vidyalaxmi Education Loan Scheme",
        department="Dept. of Higher Education, Govt. of India",
        jurisdiction="CENTRAL",
        state_name=None,
        category="EDUCATION",
        benefit_summary="Collateral-free, guarantor-free higher education loans with 3% interest subvention for eligible students.",
        eligibility_summary="Merit admission to top Quality Higher Education Institutions (QHEIs); family income ≤ ₹8,00,000 for subsidy.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("pan", "PAN Card", "Required for loan KYC and credit records."),
            _doc("academic_marksheet", "Qualifying Marksheet", "Verifies academic eligibility for admission.", required_fields=("academic_percentage",)),
            _doc("enrollment_proof", "Institution Admission Letter", "Confirms admission to an eligible QHEI."),
            _doc("income_certificate", "Income Certificate", "Required for 3% interest subvention (≤ ₹8 lakh).", mandatory=False, required_fields=("annual_family_income",), check_expiry=True),
        ],
        application_url="https://pmvidyalaxmi.co.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("vidyalaxmi-id", "Applicant identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
            _rule("vidyalaxmi-income", "Family income ≤ ₹8,00,000 for interest subvention", "annual_family_income", "lte", 800000, "income_certificate", "Income Certificate"),
        ],
    ),
    "pmkvy-4": SchemeDefinition(
        scheme_id="pmkvy-4",
        name="PM Kaushal Vikas Yojana (PMKVY 4.0)",
        department="Ministry of Skill Development & Entrepreneurship",
        jurisdiction="CENTRAL",
        state_name=None,
        category="EDUCATION",
        benefit_summary="Free industry-aligned skill training, AI/tech upskilling, certification, and placement support.",
        eligibility_summary="Indian youth aged 15–45 seeking job-ready vocational or digital skills.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("academic_marksheet", "Education Certificate / Marksheet", "Optional depending on course entry level.", mandatory=False),
            _doc("bank_proof", "Bank Account Proof", "Used for training reward/stipend DBT if applicable.", mandatory=False),
        ],
        application_url="https://www.skillindiadigital.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("pmkvy-id", "Trainee identity verified via Aadhaar", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),

    # ==================== CENTRAL: HOUSING & ENERGY ====================
    "pmay-urban": SchemeDefinition(
        scheme_id="pmay-urban",
        name="Pradhan Mantri Awas Yojana – Urban (PMAY-U 2.0)",
        department="Ministry of Housing & Urban Affairs",
        jurisdiction="CENTRAL",
        state_name=None,
        category="HOUSING",
        benefit_summary="Interest subsidy / construction assistance up to ₹2.5 lakh for first-time urban homebuyers.",
        eligibility_summary="EWS/LIG/MIG urban households without a pucca house anywhere in India.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("income_certificate", "Income Certificate", "Confirms EWS/LIG/MIG household income band.", required_fields=("annual_family_income",), check_expiry=True),
            _doc("domicile_certificate", "Residence / Domicile Proof", "Confirms urban municipal area residency.", required_fields=("domicile_state",)),
            _BANK_REQ,
        ],
        application_url="https://pmay-urban.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("pmayu-income", "Annual household income ≤ ₹9,00,000 (MIG ceiling)", "annual_family_income", "lte", 900000, "income_certificate", "Income Certificate"),
        ],
    ),
    "pmay-gramin": SchemeDefinition(
        scheme_id="pmay-gramin",
        name="Pradhan Mantri Awas Yojana – Gramin (PMAY-G)",
        department="Ministry of Rural Development",
        jurisdiction="CENTRAL",
        state_name=None,
        category="HOUSING",
        benefit_summary="₹1.20 lakh (plain) / ₹1.30 lakh (hilly areas) grant to construct a pucca rural house with toilet.",
        eligibility_summary="Rural homeless families or households living in zero/one/two-room kutcha houses.",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _BANK_REQ,
            _doc("land_record", "House-site / Land Record", "Confirms land availability if applicable.", mandatory=False),
        ],
        application_url="https://pmayg.nic.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("pmayg-id", "Beneficiary identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "pm-surya-ghar": SchemeDefinition(
        scheme_id="pm-surya-ghar",
        name="PM Surya Ghar: Muft Bijli Yojana",
        department="Ministry of New & Renewable Energy",
        jurisdiction="CENTRAL",
        state_name=None,
        category="HOUSING",
        benefit_summary="Up to ₹78,000 rooftop solar subsidy and up to 300 units free electricity every month.",
        eligibility_summary="Residential electricity consumers owning a roof suitable for solar panels.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("bank_proof", "Bank Account Proof / Cancelled Cheque", "For direct subsidy transfer after installation."),
            _doc("other_document", "Latest Electricity Bill", "Verifies active domestic consumer number and DISCOM."),
        ],
        application_url="https://pmsuryaghar.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("surya-id", "Consumer identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),

    # ==================== CENTRAL: WOMEN & CHILD ====================
    "pmmvy": SchemeDefinition(
        scheme_id="pmmvy",
        name="Pradhan Mantri Matru Vandana Yojana (PMMVY)",
        department="Ministry of Women & Child Development",
        jurisdiction="CENTRAL",
        state_name=None,
        category="WOMEN_AND_CHILD",
        benefit_summary="₹5,000 cash incentive for first child (₹6,000 for second girl child) via DBT.",
        eligibility_summary="Pregnant women and lactating mothers aged 19+ meeting income criteria.",
        document_requirements=[
            _AADHAAR_REQ,
            _BANK_REQ,
            _doc("health_card", "MCP / Mother & Child Protection Card", "Confirms pregnancy registration & immunizations."),
            _doc("income_certificate", "Income Certificate", "Confirms household income eligibility.", mandatory=False, required_fields=("annual_family_income",), check_expiry=True),
        ],
        application_url="https://pmmvy.wcd.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("pmmvy-id", "Mother identity verified via Aadhaar", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "sukanya-samriddhi": SchemeDefinition(
        scheme_id="sukanya-samriddhi",
        name="Sukanya Samriddhi Yojana (SSY)",
        department="Dept. of Economic Affairs, Ministry of Finance",
        jurisdiction="CENTRAL",
        state_name=None,
        category="WOMEN_AND_CHILD",
        benefit_summary="High-interest tax-exempt savings account (8.2% p.a. indicative) for a girl child's education & future.",
        eligibility_summary="Girl child aged below 10 years; opened by parent/legal guardian at post office or bank.",
        document_requirements=[
            _doc("birth_certificate", "Girl Child Birth Certificate", "Confirms age below 10 years."),
            _AADHAAR_REQ,
        ],
        application_url="https://www.nsiindia.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("ssy-id", "Parent/guardian identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "pm-ujjwala": SchemeDefinition(
        scheme_id="pm-ujjwala",
        name="Pradhan Mantri Ujjwala Yojana (PMUY 2.0)",
        department="Ministry of Petroleum & Natural Gas",
        jurisdiction="CENTRAL",
        state_name=None,
        category="WOMEN_AND_CHILD",
        benefit_summary="Deposit-free LPG connection, first refill, and stove plus targeted refill subsidy.",
        eligibility_summary="Adult women from poor/BPL/NFSA households without an existing LPG connection.",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _doc("bpl_card", "BPL / Priority Household Card", "Optional supporting entitlement proof.", mandatory=False),
            _BANK_REQ,
        ],
        application_url="https://www.pmuy.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("pmuy-id", "Applicant identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),

    # ==================== CENTRAL: SOCIAL SECURITY & LIVELIHOOD ====================
    "pm-vishwakarma": SchemeDefinition(
        scheme_id="pm-vishwakarma",
        name="PM Vishwakarma Artisan Support",
        department="Ministry of MSME",
        jurisdiction="CENTRAL",
        state_name=None,
        category="SOCIAL_SECURITY",
        benefit_summary="₹15,000 toolkit incentive, skill stipend, and collateral-free loans up to ₹3 lakh at 5% interest.",
        eligibility_summary="Traditional artisans & craftspeople in 18 notified trades (carpenter, potter, tailor, blacksmith, etc.).",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _BANK_REQ,
        ],
        application_url="https://pmvishwakarma.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("vishwakarma-id", "Artisan identity verified via Aadhaar", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "apy": SchemeDefinition(
        scheme_id="apy",
        name="Atal Pension Yojana (APY)",
        department="PFRDA, Ministry of Finance",
        jurisdiction="CENTRAL",
        state_name=None,
        category="SOCIAL_SECURITY",
        benefit_summary="Guaranteed monthly pension of ₹1,000–₹5,000 after age 60 for unorganized sector workers.",
        eligibility_summary="Indian citizens aged 18–40 with a savings bank account; non-income-taxpayers.",
        document_requirements=[
            _AADHAAR_REQ,
            _BANK_REQ,
        ],
        application_url="https://www.npscra.nsdl.co.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("apy-id", "Subscriber identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "pm-mudra": SchemeDefinition(
        scheme_id="pm-mudra",
        name="Pradhan Mantri Mudra Yojana (PMMY)",
        department="Dept. of Financial Services, Ministry of Finance",
        jurisdiction="CENTRAL",
        state_name=None,
        category="SOCIAL_SECURITY",
        benefit_summary="Collateral-free micro-business loans up to ₹20 lakh (Shishu, Kishore, Tarun & Tarun Plus).",
        eligibility_summary="Non-corporate small/micro entrepreneurs, shopkeepers, and service providers.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("pan", "PAN Card", "Required for loan KYC processing."),
            _BANK_REQ,
            _doc("other_document", "Business Plan / Udyam Certificate", "Optional supporting proof for higher tiers.", mandatory=False),
        ],
        application_url="https://www.mudra.org.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("mudra-id", "Entrepreneur identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "pm-svanidhi": SchemeDefinition(
        scheme_id="pm-svanidhi",
        name="PM SVANidhi Street Vendor Micro-Credit",
        department="Ministry of Housing & Urban Affairs",
        jurisdiction="CENTRAL",
        state_name=None,
        category="SOCIAL_SECURITY",
        benefit_summary="Collateral-free working capital loans of ₹10,000 → ₹20,000 → ₹50,000 with 7% interest subsidy.",
        eligibility_summary="Urban street vendors possessing a Certificate of Vending or ULB Letter of Recommendation.",
        document_requirements=[
            _AADHAAR_REQ,
            _BANK_REQ,
            _doc("other_document", "Certificate of Vending / LoR", "Issued by Urban Local Body / Town Vending Committee."),
        ],
        application_url="https://pmsvanidhi.mohua.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("svanidhi-id", "Vendor identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),

    # ==================== STATE FLAGSHIP SCHEMES ====================
    "wb-lakshmir-bhandar": SchemeDefinition(
        scheme_id="wb-lakshmir-bhandar",
        name="Lakshmir Bhandar Scheme",
        department="Dept. of Women & Child Development, West Bengal",
        jurisdiction="STATE",
        state_name="West Bengal",
        category="WOMEN_AND_CHILD",
        benefit_summary="₹1,000–₹1,200 monthly DBT income support for women heads of households in West Bengal.",
        eligibility_summary="Women aged 25–60 domiciled in West Bengal enrolled under Swasthya Sathi.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("domicile_certificate", "West Bengal Residence Proof", "Confirms domicile in West Bengal.", required_fields=("domicile_state",)),
            _BANK_REQ,
            _doc("caste_certificate", "SC/ST Certificate (if applicable)", "Provides enhanced ₹1,200 monthly support.", mandatory=False),
        ],
        application_url="https://socialsecurity.wb.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("wb-lb-domicile", "State domicile must be West Bengal", "domicile_state", "eq", "West Bengal", "domicile_certificate", "West Bengal Residence Proof"),
        ],
    ),
    "wb-kanyashree": SchemeDefinition(
        scheme_id="wb-kanyashree",
        name="Kanyashree Prakalpa",
        department="Dept. of Women & Child Development, West Bengal",
        jurisdiction="STATE",
        state_name="West Bengal",
        category="EDUCATION",
        benefit_summary="Annual ₹1,000 scholarship (ages 13–18) plus ₹25,000 one-time grant at age 18 for unmarried girls.",
        eligibility_summary="Unmarried female students residing in West Bengal studying in recognized institutions.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("birth_certificate", "Age / Birth Certificate", "Verifies age band (13–19 years)."),
            _doc("enrollment_proof", "School / College Enrollment Proof", "Confirms active student enrollment."),
            _BANK_REQ,
        ],
        application_url="https://www.wbkanyashree.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("wb-kanya-id", "Student identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "up-kanya-sumangala": SchemeDefinition(
        scheme_id="up-kanya-sumangala",
        name="Mukhyamantri Kanya Sumangala Yojana",
        department="Dept. of Women Welfare, Uttar Pradesh",
        jurisdiction="STATE",
        state_name="Uttar Pradesh",
        category="EDUCATION",
        benefit_summary="₹25,000 conditional cash transfer across 6 milestones from birth to undergraduate admission.",
        eligibility_summary="UP resident families with annual income ≤ ₹3,00,000 and up to 2 girl children.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("domicile_certificate", "Domicile Certificate", "Confirms residency in Uttar Pradesh.", required_fields=("domicile_state",)),
            _doc("income_certificate", "Income Certificate", "Confirms annual family income ≤ ₹3,00,000.", required_fields=("annual_family_income",), check_expiry=True),
            _doc("birth_certificate", "Girl Child Birth Certificate", "Confirms milestone eligibility."),
            _BANK_REQ,
        ],
        application_url="https://mksy.up.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("up-ks-domicile", "State domicile must be Uttar Pradesh", "domicile_state", "eq", "Uttar Pradesh", "domicile_certificate", "Domicile Certificate"),
            _rule("up-ks-income", "Annual family income ≤ ₹3,00,000", "annual_family_income", "lte", 300000, "income_certificate", "Income Certificate"),
        ],
    ),
    "mh-ladki-bahin": SchemeDefinition(
        scheme_id="mh-ladki-bahin",
        name="Mukhyamantri Majhi Ladki Bahin Yojana",
        department="Dept. of Women & Child Development, Maharashtra",
        jurisdiction="STATE",
        state_name="Maharashtra",
        category="WOMEN_AND_CHILD",
        benefit_summary="₹1,500 monthly DBT financial support for eligible women residents of Maharashtra.",
        eligibility_summary="Women aged 21–65 domiciled in Maharashtra with family income ≤ ₹2,50,000.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("domicile_certificate", "Domicile Certificate", "Confirms Maharashtra residency.", required_fields=("domicile_state",)),
            _doc("income_certificate", "Income Certificate", "Confirms annual family income ≤ ₹2,50,000.", required_fields=("annual_family_income",), check_expiry=True),
            _BANK_REQ,
        ],
        application_url="https://ladakibahin.maharashtra.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("mh-lb-domicile", "State domicile must be Maharashtra", "domicile_state", "eq", "Maharashtra", "domicile_certificate", "Domicile Certificate"),
            _rule("mh-lb-income", "Annual family income ≤ ₹2,50,000", "annual_family_income", "lte", 250000, "income_certificate", "Income Certificate"),
        ],
    ),
    "mh-namo-shetkari": SchemeDefinition(
        scheme_id="mh-namo-shetkari",
        name="Namo Shetkari Mahasanman Nidhi",
        department="Dept. of Agriculture, Maharashtra",
        jurisdiction="STATE",
        state_name="Maharashtra",
        category="AGRICULTURE",
        benefit_summary="Additional ₹6,000/year state DBT top-up on top of PM-KISAN (₹12,000 total/year).",
        eligibility_summary="Registered PM-KISAN farmer families domiciled in Maharashtra.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("land_record", "7/12 Land Extract (Satbara)", "Confirms agricultural landholding in Maharashtra."),
            _BANK_REQ,
        ],
        application_url="https://nsmny.mahait.org/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("mh-ns-id", "Farmer identity verified", "holder_name", "exists", True, "aadhaar", "Identity Proof (Aadhaar)"),
        ],
    ),
    "ka-gruha-lakshmi": SchemeDefinition(
        scheme_id="ka-gruha-lakshmi",
        name="Gruha Lakshmi Guarantee Scheme",
        department="Dept. of Women & Child Development, Karnataka",
        jurisdiction="STATE",
        state_name="Karnataka",
        category="WOMEN_AND_CHILD",
        benefit_summary="₹2,000 monthly DBT grant to the woman head of every eligible Karnataka household.",
        eligibility_summary="Woman listed as head of household on APL/BPL/AAY ration card in Karnataka.",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _BANK_REQ,
        ],
        application_url="https://sevasindhugs.karnataka.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("ka-gl-domicile", "State domicile must be Karnataka", "domicile_state", "eq", "Karnataka", "ration_card", "Digital Ration Card (NFSA)"),
        ],
    ),
    "tn-kalaignar-magalir": SchemeDefinition(
        scheme_id="tn-kalaignar-magalir",
        name="Kalaignar Magalir Urimai Thittam",
        department="Govt. of Tamil Nadu",
        jurisdiction="STATE",
        state_name="Tamil Nadu",
        category="WOMEN_AND_CHILD",
        benefit_summary="₹1,000 monthly basic income rights grant transferred directly to women family heads.",
        eligibility_summary="Tamil Nadu women family heads aged 21+ with household income below ₹2,50,000.",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _BANK_REQ,
        ],
        application_url="https://kmut.tn.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("tn-kmut-domicile", "State domicile must be Tamil Nadu", "domicile_state", "eq", "Tamil Nadu", "ration_card", "Digital Ration Card (NFSA)"),
        ],
    ),
    "br-student-credit": SchemeDefinition(
        scheme_id="br-student-credit",
        name="Bihar Student Credit Card Scheme",
        department="Education Dept., Bihar",
        jurisdiction="STATE",
        state_name="Bihar",
        category="EDUCATION",
        benefit_summary="Education loan up to ₹4 lakh at minimal 1%–4% interest for higher studies after Class 12.",
        eligibility_summary="Bihar residents who passed Class 12 from a recognized board, aged 25 or below.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("domicile_certificate", "Domicile Certificate", "Confirms residency in Bihar.", required_fields=("domicile_state",)),
            _doc("academic_marksheet", "Class 10 & 12 Marksheets", "Verifies qualifying exam pass status.", required_fields=("academic_percentage",)),
            _doc("enrollment_proof", "College Admission Proof", "Confirms enrollment in an approved course."),
            _BANK_REQ,
        ],
        application_url="https://www.7nishchay-yuvaupmission.bihar.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("br-scc-domicile", "State domicile must be Bihar", "domicile_state", "eq", "Bihar", "domicile_certificate", "Domicile Certificate"),
        ],
    ),
    "rj-maa-yojana": SchemeDefinition(
        scheme_id="rj-maa-yojana",
        name="Mukhyamantri Ayushman Arogya (MAA) Yojana",
        department="Dept. of Medical & Health, Rajasthan",
        jurisdiction="STATE",
        state_name="Rajasthan",
        category="HEALTHCARE",
        benefit_summary="Up to ₹25 lakh cashless health insurance cover per family per year in Rajasthan.",
        eligibility_summary="Rajasthan resident families enrolled via Jan Aadhaar / NFSA.",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _doc("domicile_certificate", "Jan Aadhaar / Residence Proof", "Confirms Rajasthan household enrollment.", required_fields=("domicile_state",)),
        ],
        application_url="https://maa.rajasthan.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("rj-maa-domicile", "State domicile must be Rajasthan", "domicile_state", "eq", "Rajasthan", "domicile_certificate", "Jan Aadhaar / Residence Proof"),
        ],
    ),
    "mp-ladli-behna": SchemeDefinition(
        scheme_id="mp-ladli-behna",
        name="Mukhyamantri Ladli Behna Yojana",
        department="Dept. of Women & Child Development, Madhya Pradesh",
        jurisdiction="STATE",
        state_name="Madhya Pradesh",
        category="WOMEN_AND_CHILD",
        benefit_summary="₹1,250 monthly DBT financial assistance for eligible women in Madhya Pradesh.",
        eligibility_summary="Married/widowed/divorced women aged 21–60 domiciled in Madhya Pradesh; income ≤ ₹2,50,000.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("domicile_certificate", "Samagra / MP Residence Proof", "Confirms Madhya Pradesh residency.", required_fields=("domicile_state",)),
            _BANK_REQ,
        ],
        application_url="https://cmladlibahna.mp.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("mp-lb-domicile", "State domicile must be Madhya Pradesh", "domicile_state", "eq", "Madhya Pradesh", "domicile_certificate", "Samagra / MP Residence Proof"),
        ],
    ),
    "gj-namo-lakshmi": SchemeDefinition(
        scheme_id="gj-namo-lakshmi",
        name="Namo Lakshmi Girls Education Grant",
        department="Education Dept., Gujarat",
        jurisdiction="STATE",
        state_name="Gujarat",
        category="EDUCATION",
        benefit_summary="₹50,000 total scholarship across Classes 9–12 to encourage girls' secondary education.",
        eligibility_summary="Girl students in Gujarat with annual family income ≤ ₹6,00,000 and 80%+ attendance.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("domicile_certificate", "Gujarat Residence Proof", "Confirms residency in Gujarat.", required_fields=("domicile_state",)),
            _doc("income_certificate", "Income Certificate", "Confirms annual family income ≤ ₹6,00,000.", required_fields=("annual_family_income",), check_expiry=True),
            _doc("enrollment_proof", "School Enrollment Proof", "Verifies active enrollment in Class 9–12."),
        ],
        application_url="https://www.digitalgujarat.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("gj-nl-domicile", "State domicile must be Gujarat", "domicile_state", "eq", "Gujarat", "domicile_certificate", "Gujarat Residence Proof"),
            _rule("gj-nl-income", "Annual family income ≤ ₹6,00,000", "annual_family_income", "lte", 600000, "income_certificate", "Income Certificate"),
        ],
    ),
    "od-subhadra": SchemeDefinition(
        scheme_id="od-subhadra",
        name="SUBHADRA Women Empowerment Scheme",
        department="Dept. of Women & Child Development, Odisha",
        jurisdiction="STATE",
        state_name="Odisha",
        category="WOMEN_AND_CHILD",
        benefit_summary="₹50,000 total direct financial assistance over 5 years (₹10,000/year in two installments).",
        eligibility_summary="Women residents of Odisha aged 21–60 from non-taxpaying eligible households.",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _BANK_REQ,
        ],
        application_url="https://subhadra.odisha.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("od-subhadra-domicile", "State domicile must be Odisha", "domicile_state", "eq", "Odisha", "ration_card", "Digital Ration Card (NFSA)"),
        ],
    ),
    "ts-gruha-jyothi": SchemeDefinition(
        scheme_id="ts-gruha-jyothi",
        name="Telangana Gruha Jyothi Scheme",
        department="Energy Dept., Telangana",
        jurisdiction="STATE",
        state_name="Telangana",
        category="HOUSING",
        benefit_summary="Up to 200 units of free domestic electricity every month for eligible households.",
        eligibility_summary="Domestic electricity consumers domiciled in Telangana holding a white ration card.",
        document_requirements=[
            _AADHAAR_REQ,
            _RATION_REQ,
            _doc("other_document", "Domestic Electricity Bill", "Confirms eligible household service connection."),
        ],
        application_url="https://prajavani.telangana.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("ts-gj-domicile", "State domicile must be Telangana", "domicile_state", "eq", "Telangana", "ration_card", "Digital Ration Card (NFSA)"),
        ],
    ),
    "py-social-pension": SchemeDefinition(
        scheme_id="py-social-pension",
        name="Puducherry Old-Age & Social Security Pension",
        department="Dept. of Women & Child Development, Puducherry",
        jurisdiction="STATE",
        state_name="Puducherry",
        category="SOCIAL_SECURITY",
        benefit_summary="₹2,000–₹3,500 monthly DBT pension for senior citizens, widows, and persons with disabilities.",
        eligibility_summary="Puducherry UT resident for 5+ years meeting age/category and income criteria.",
        document_requirements=[
            _AADHAAR_REQ,
            _doc("domicile_certificate", "UT Residence Certificate", "Confirms 5+ years residency in Puducherry.", required_fields=("domicile_state",)),
            _doc("income_certificate", "Income Certificate", "Verifies household income eligibility.", required_fields=("annual_family_income",), check_expiry=True),
            _doc("disability_certificate", "Disability Certificate (if applicable)", "Required only for PwD pension slab.", mandatory=False),
            _BANK_REQ,
        ],
        application_url="https://wcd.py.gov.in/",
        last_verified_date=_LAST_VERIFIED,
        rules=[
            _rule("py-domicile", "UT domicile must be Puducherry", "domicile_state", "eq", "Puducherry", "domicile_certificate", "UT Residence Certificate"),
        ],
    ),
}


def get_scheme_definition(scheme_id: str) -> Optional[SchemeDefinition]:
    return SCHEME_DEFINITIONS.get(scheme_id)


def list_scheme_definitions() -> list[SchemeDefinition]:
    return list(SCHEME_DEFINITIONS.values())

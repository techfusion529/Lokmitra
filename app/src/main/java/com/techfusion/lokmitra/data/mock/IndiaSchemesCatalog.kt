package com.techfusion.lokmitra.data.mock

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.IndiaLocations
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDetail
import com.techfusion.lokmitra.domain.model.SchemeSummary

private data class SchemeCatalogEntry(
    val id: String,
    val nameEn: String,
    val nameHi: String,
    val departmentEn: String,
    val departmentHi: String,
    val jurisdiction: JurisdictionType,
    val stateKey: String? = null,
    val category: SchemeCategory,
    val benefitSummaryEn: String,
    val benefitSummaryHi: String,
    val eligibilitySummaryEn: String,
    val eligibilitySummaryHi: String,
    val matchLabelEn: String? = null,
    val matchLabelHi: String? = null,
    val isRecommended: Boolean = false,
    val requiredDocsEn: List<String>,
    val requiredDocsHi: List<String>,
    val benefitsListEn: List<String>,
    val benefitsListHi: List<String>,
    val conditionsEn: List<String>,
    val conditionsHi: List<String>,
    val stepsEn: List<String>,
    val stepsHi: List<String>,
    val officialUrl: String,
    val lastVerifiedDate: String = "2026-11-15"
)

/**
 * Curated bilingual Central & State welfare schemes catalog used when `USE_MOCK_BACKEND` is enabled.
 * Dynamically tailors jurisdiction, district scope, and state schemes to the selected user location.
 */
object IndiaSchemesCatalog {

    fun getSchemesForLocation(
        rawState: String,
        rawDistrict: String,
        language: AppLanguage,
        query: String? = null,
        jurisdiction: JurisdictionType? = null,
        category: SchemeCategory? = null
    ): List<SchemeSummary> {
        val state = IndiaLocations.normalizeState(rawState)
        val district = IndiaLocations.normalizeDistrict(rawDistrict, state)
        val isHindi = language == AppLanguage.HINDI
        val allEntries = centralSchemes() + stateSchemesFor(state, district)
        val trimmedQuery = query?.trim().orEmpty()

        return allEntries
            .asSequence()
            .filter { entry ->
                jurisdiction == null || entry.jurisdiction == jurisdiction
            }
            .filter { entry ->
                category == null || entry.category == category
            }
            .map { entry -> entry.toSummary(state, district, isHindi) }
            .filter { summary ->
                if (trimmedQuery.isEmpty()) {
                    true
                } else {
                    summary.name.contains(trimmedQuery, ignoreCase = true) ||
                        summary.department.contains(trimmedQuery, ignoreCase = true) ||
                        summary.benefitSummary.contains(trimmedQuery, ignoreCase = true) ||
                        (summary.stateName?.contains(trimmedQuery, ignoreCase = true) == true)
                }
            }
            .toList()
    }

    fun getSchemeDetail(
        schemeId: String,
        rawState: String,
        rawDistrict: String,
        language: AppLanguage
    ): SchemeDetail? {
        val state = IndiaLocations.normalizeState(rawState)
        val district = IndiaLocations.normalizeDistrict(rawDistrict, state)
        val isHindi = language == AppLanguage.HINDI
        val entry = (centralSchemes() + stateSchemesFor(state, district))
            .firstOrNull { it.id == schemeId }
            ?: return null
        return entry.toDetail(state, district, isHindi)
    }

    private fun SchemeCatalogEntry.toSummary(
        state: String,
        district: String,
        isHindi: Boolean
    ): SchemeSummary {
        val scopeText = if (jurisdiction == JurisdictionType.CENTRAL) {
            if (isHindi) "$district सहित संपूर्ण भारत" else "All India • Active in $district"
        } else {
            if (isHindi) "$state • $district जिला नोडल कार्यालय" else "$state • $district District Nodal Office"
        }
        return SchemeSummary(
            id = id,
            name = if (isHindi) nameHi else nameEn,
            department = if (isHindi) departmentHi else departmentEn,
            jurisdiction = jurisdiction,
            stateName = if (jurisdiction == JurisdictionType.STATE) state else null,
            districtScope = scopeText,
            category = category,
            benefitSummary = if (isHindi) benefitSummaryHi else benefitSummaryEn,
            eligibilitySummary = if (isHindi) eligibilitySummaryHi else eligibilitySummaryEn,
            matchLabel = if (isHindi) matchLabelHi else matchLabelEn,
            isRecommended = isRecommended,
            requiredDocuments = if (isHindi) requiredDocsHi else requiredDocsEn,
            officialPortalUrl = officialUrl,
            lastVerifiedDate = lastVerifiedDate
        )
    }

    private fun SchemeCatalogEntry.toDetail(
        state: String,
        district: String,
        isHindi: Boolean
    ): SchemeDetail = SchemeDetail(
        id = id,
        name = if (isHindi) nameHi else nameEn,
        department = if (isHindi) departmentHi else departmentEn,
        jurisdiction = jurisdiction,
        stateName = if (jurisdiction == JurisdictionType.STATE) state else null,
        districtName = district,
        category = category,
        description = if (isHindi) benefitSummaryHi else benefitSummaryEn,
        benefits = if (isHindi) benefitsListHi else benefitsListEn,
        eligibilityConditions = if (isHindi) conditionsHi else conditionsEn,
        requiredDocuments = if (isHindi) requiredDocsHi else requiredDocsEn,
        applicationProcedure = if (isHindi) stepsHi else stepsEn,
        officialSourceUrl = officialUrl,
        lastVerifiedDate = lastVerifiedDate,
        freshnessStatus = "VERIFIED"
    )

    private fun centralSchemes(): List<SchemeCatalogEntry> = listOf(
        SchemeCatalogEntry(
            id = "pm-kisan",
            nameEn = "PM-KISAN Samman Nidhi",
            nameHi = "पीएम-किसान सम्मान निधि",
            departmentEn = "Ministry of Agriculture & Farmers Welfare",
            departmentHi = "कृषि एवं किसान कल्याण मंत्रालय",
            jurisdiction = JurisdictionType.CENTRAL,
            category = SchemeCategory.AGRICULTURE,
            benefitSummaryEn = "₹6,000 per year in three equal installments directly to eligible farmer bank accounts.",
            benefitSummaryHi = "पात्र किसान परिवारों को ₹6,000 प्रति वर्ष तीन समान किस्तों में डीबीटी सहायता।",
            eligibilitySummaryEn = "Cultivable landholding farmer families subject to institutional exclusion rules.",
            eligibilitySummaryHi = "कृषि योग्य भूमि वाले लघु एवं सीमांत किसान परिवार।",
            matchLabelEn = "Likely Eligible",
            matchLabelHi = "संभावित पात्र",
            isRecommended = true,
            requiredDocsEn = listOf("Aadhaar e-KYC", "Land Ownership Record (Khatauni)", "Bank Account (DBT Seeded)"),
            requiredDocsHi = listOf("आधार ई-केवाईसी", "भूमि अभिलेख (खतौनी)", "बैंक खाता (DBT लिंक)"),
            benefitsListEn = listOf(
                "₹2,000 every four months (total ₹6,000/year)",
                "Direct Benefit Transfer to Aadhaar-seeded bank account"
            ),
            benefitsListHi = listOf(
                "प्रत्येक 4 माह में ₹2,000 (कुल ₹6,000 प्रति वर्ष)",
                "सीधे आधार-लिंक्ड बैंक खाते में अंतरण"
            ),
            conditionsEn = listOf(
                "Applicant family owns cultivable land recorded in district land registry",
                "No member is a current/former constitutional post holder or income-tax payee"
            ),
            conditionsHi = listOf(
                "आवेदक परिवार के नाम जिले के भू-अभिलेख में कृषि भूमि दर्ज हो",
                "परिवार का कोई सदस्य आयकर दाता या उच्च संवैधानिक पद पर न हो"
            ),
            stepsEn = listOf(
                "Verify Aadhaar e-KYC and land seeding via district agriculture portal or CSC",
                "Submit farmer registration with Khatauni and bank passbook",
                "Track installment approval from District Nodal Officer"
            ),
            stepsHi = listOf(
                "जिला कृषि पोर्टल या CSC से आधार ई-केवाईसी और भू-सत्यापन कराएं",
                "खतौनी और बैंक पासबुक के साथ किसान पंजीकरण जमा करें",
                "जिला नोडल अधिकारी द्वारा अनुमोदन के बाद किस्त स्थिति देखें"
            ),
            officialUrl = "https://pmkisan.gov.in/"
        ),
        SchemeCatalogEntry(
            id = "pmjay",
            nameEn = "Ayushman Bharat (PM-JAY)",
            nameHi = "आयुष्मान भारत (पीएम-जेएवाई)",
            departmentEn = "National Health Authority",
            departmentHi = "राष्ट्रीय स्वास्थ्य प्राधिकरण",
            jurisdiction = JurisdictionType.CENTRAL,
            category = SchemeCategory.HEALTHCARE,
            benefitSummaryEn = "Up to ₹5 lakh per family per year for cashless secondary and tertiary hospitalisation.",
            benefitSummaryHi = "सूचीबद्ध अस्पतालों में प्रति परिवार ₹5 लाख तक का कैशलेस स्वास्थ्य बीमा।",
            eligibilitySummaryEn = "SECC-2011 / NFSA Ration Card households and eligible senior citizens (70+).",
            eligibilitySummaryHi = "SECC-2011 / पात्र राशन कार्ड वाले परिवार एवं 70+ वरिष्ठ नागरिक।",
            matchLabelEn = "1 Check Pending",
            matchLabelHi = "1 शर्त जाँच शेष",
            isRecommended = true,
            requiredDocsEn = listOf("Aadhaar e-KYC", "Digital Ration Card (NFSA)"),
            requiredDocsHi = listOf("आधार ई-केवाईसी", "डिजिटल राशन कार्ड (NFSA)"),
            benefitsListEn = listOf(
                "₹5,00,000 annual family health coverage across empanelled hospitals",
                "Covers diagnostics, surgery, medicines, and pre/post-hospitalisation"
            ),
            benefitsListHi = listOf(
                "सूचीबद्ध अस्पतालों में प्रति परिवार ₹5,00,000 सालाना कैशलेस कवर",
                "जाँच, सर्जरी, दवाएं और भर्ती पूर्व/पश्चात खर्च शामिल"
            ),
            conditionsEn = listOf(
                "Household listed under SECC deprivation/occupational categories or state NFSA",
                "Aadhaar-based e-KYC completed for Ayushman Card issuance"
            ),
            conditionsHi = listOf(
                "परिवार SECC-2011 या राज्य NFSA राशन कार्ड सूची में शामिल हो",
                "आयुष्मान कार्ड हेतु आधार ई-केवाईसी पूर्ण हो"
            ),
            stepsEn = listOf(
                "Check family inclusion on beneficiary.nha.gov.in using Ration Card / Aadhaar",
                "Complete Aadhaar e-KYC and download Ayushman Card"
            ),
            stepsHi = listOf(
                "राशन कार्ड या आधार से beneficiary.nha.gov.in पर परिवार की पात्रता जाँचें",
                "आधार ई-केवाईसी पूर्ण कर आयुष्मान कार्ड डाउनलोड करें"
            ),
            officialUrl = "https://beneficiary.nha.gov.in/"
        ),
        SchemeCatalogEntry(
            id = "pmay",
            nameEn = "Pradhan Mantri Awas Yojana (PMAY)",
            nameHi = "प्रधानमंत्री आवास योजना (PMAY)",
            departmentEn = "Ministry of Housing & Urban Affairs / Rural Development",
            departmentHi = "आवास एवं शहरी कार्य / ग्रामीण विकास मंत्रालय",
            jurisdiction = JurisdictionType.CENTRAL,
            category = SchemeCategory.HOUSING,
            benefitSummaryEn = "Financial assistance & interest subsidy for constructing or upgrading a pucca house.",
            benefitSummaryHi = "पक्का मकान निर्माण या सुधार हेतु वित्तीय सहायता और ब्याज सब्सिडी।",
            eligibilitySummaryEn = "Houseless or kutcha-house families not owning a pucca house anywhere in India.",
            eligibilitySummaryHi = "भारत में पक्का मकान न रखने वाले आवासहीन या कच्चे घर वाले परिवार।",
            matchLabelEn = "Action Required",
            matchLabelHi = "कार्रवाई आवश्यक",
            isRecommended = true,
            requiredDocsEn = listOf("Aadhaar e-KYC", "Income Certificate", "Domicile Certificate"),
            requiredDocsHi = listOf("आधार ई-केवाईसी", "आय प्रमाणपत्र", "निवास प्रमाणपत्र"),
            benefitsListEn = listOf(
                "Direct milestone-based grant for pucca house construction",
                "Convergence with Swachh Bharat toilet & Ujjwala LPG support"
            ),
            benefitsListHi = listOf(
                "पक्के घर के निर्माण हेतु चरणबद्ध प्रत्यक्ष आर्थिक सहायता",
                "शौचालय एवं उज्ज्वला एलपीजी सहायता का अभिसरण"
            ),
            conditionsEn = listOf(
                "Household must not own an all-weather pucca house",
                "Annual household income within prescribed PMAY slab"
            ),
            conditionsHi = listOf(
                "परिवार के पास पहले से पक्का मकान नहीं होना चाहिए",
                "वार्षिक पारिवारिक आय निर्धारित सीमा के भीतर हो"
            ),
            stepsEn = listOf(
                "Verify listing / submit application at Gram Panchayat or ULB housing cell",
                "Upload Income Certificate and Aadhaar e-KYC for verification"
            ),
            stepsHi = listOf(
                "ग्राम पंचायत या शहरी निकाय आवास प्रकोष्ठ में आवेदन / सूची सत्यापन करें",
                "सत्यापन के लिए आय प्रमाणपत्र और आधार ई-केवाईसी संलग्न करें"
            ),
            officialUrl = "https://pmaymis.gov.in/"
        ),
        SchemeCatalogEntry(
            id = "pmmvy",
            nameEn = "Pradhan Mantri Matru Vandana Yojana",
            nameHi = "प्रधानमंत्री मातृ वंदना योजना (PMMVY)",
            departmentEn = "Ministry of Women & Child Development",
            departmentHi = "महिला एवं बाल विकास मंत्रालय",
            jurisdiction = JurisdictionType.CENTRAL,
            category = SchemeCategory.WOMEN_AND_CHILD,
            benefitSummaryEn = "₹5,000 maternity cash incentive (₹6,000 for second girl child) in installments.",
            benefitSummaryHi = "गर्भवती और स्तनपान कराने वाली माताओं को ₹5,000 (द्वितीय पुत्री पर ₹6,000) सहायता।",
            eligibilitySummaryEn = "Pregnant and lactating women aged 19+ from socially/economically disadvantaged groups.",
            eligibilitySummaryHi = "19 वर्ष+ की पात्र गर्भवती व धात्री महिलाएं।",
            isRecommended = false,
            requiredDocsEn = listOf("Aadhaar e-KYC", "MCP / Mother-Child Card", "Income Certificate"),
            requiredDocsHi = listOf("आधार ई-केवाईसी", "एमसीपी कार्ड", "आय प्रमाणपत्र"),
            benefitsListEn = listOf(
                "Direct bank transfer to support nutrition and wage-loss during pregnancy"
            ),
            benefitsListHi = listOf(
                "गर्भावस्था के दौरान पोषण व मजदूरी क्षतिपूर्ति हेतु सीधा बैंक अंतरण"
            ),
            conditionsEn = listOf(
                "Pregnancy registered at local Anganwadi / Health Sub-Centre"
            ),
            conditionsHi = listOf(
                "नजदीकी आंगनवाड़ी या स्वास्थ्य केंद्र में गर्भावस्था पंजीकृत हो"
            ),
            stepsEn = listOf(
                "Register via Anganwadi worker or pmmvy.wcd.gov.in citizen login"
            ),
            stepsHi = listOf(
                "आंगनवाड़ी केंद्र या pmmvy.wcd.gov.in पर ऑनलाइन पंजीकरण करें"
            ),
            officialUrl = "https://pmmvy.wcd.gov.in/"
        ),
        SchemeCatalogEntry(
            id = "nsp-scholarship",
            nameEn = "NSP Post-Matric Scholarship",
            nameHi = "राष्ट्रीय छात्रवृत्ति पोर्टल (पोस्ट-मैट्रिक)",
            departmentEn = "Ministry of Social Justice & Empowerment",
            departmentHi = "सामाजिक न्याय एवं अधिकारिता मंत्रालय",
            jurisdiction = JurisdictionType.CENTRAL,
            category = SchemeCategory.EDUCATION,
            benefitSummaryEn = "Tuition fee reimbursement and monthly maintenance allowance for eligible students.",
            benefitSummaryHi = "उच्च शिक्षा हेतु ट्यूशन शुल्क एवं मासिक रखरखाव भत्ता।",
            eligibilitySummaryEn = "Enrolled post-matric students meeting prescribed family income limits.",
            eligibilitySummaryHi = "मान्यता प्राप्त संस्थान में अध्ययनरत छात्र, पारिवारिक आय सीमा लागू।",
            isRecommended = false,
            requiredDocsEn = listOf("Aadhaar e-KYC", "Income Certificate", "Domicile Certificate", "Caste / Marksheet Certificate"),
            requiredDocsHi = listOf("आधार ई-केवाईसी", "आय प्रमाणपत्र", "निवास प्रमाणपत्र", "अंकपत्र / जाति प्रमाणपत्र"),
            benefitsListEn = listOf(
                "Compulsory non-refundable fees reimbursement + maintenance allowance"
            ),
            benefitsListHi = listOf(
                "अनिवार्य शिक्षण शुल्क प्रतिपूर्ति व मासिक भत्ता"
            ),
            conditionsEn = listOf(
                "Enrolled in Class 11 onwards in a recognised institution",
                "Family annual income within scholarship scheme cap"
            ),
            conditionsHi = listOf(
                "मान्यता प्राप्त संस्थान में कक्षा 11 या उच्चतर स्तर पर अध्ययनरत",
                "पारिवारिक आय निर्धारित सीमा से अधिक न हो"
            ),
            stepsEn = listOf(
                "Complete One Time Registration (OTR) on scholarships.gov.in",
                "Submit Income & Domicile Certificates via DigiLocker fetch"
            ),
            stepsHi = listOf(
                "scholarships.gov.in पर वन-टाइम रजिस्ट्रेशन (OTR) पूर्ण करें",
                "डिजिलॉकर से आय व निवास प्रमाणपत्र संलग्न कर आवेदन जमा करें"
            ),
            officialUrl = "https://scholarships.gov.in/"
        ),
        SchemeCatalogEntry(
            id = "pm-vishwakarma",
            nameEn = "PM Vishwakarma Artisan Support",
            nameHi = "पीएम विश्वकर्मा कारीगर सहायता योजना",
            departmentEn = "Ministry of Micro, Small & Medium Enterprises",
            departmentHi = "सूक्ष्म, लघु एवं मध्यम उद्यम मंत्रालय",
            jurisdiction = JurisdictionType.CENTRAL,
            category = SchemeCategory.SOCIAL_SECURITY,
            benefitSummaryEn = "Skill stipend, ₹15,000 toolkit grant, and collateral-free credit at 5% interest.",
            benefitSummaryHi = "कौशल प्रशिक्षण भत्ता, ₹15,000 टूलकिट अनुदान और 5% ब्याज पर ऋण सहायता।",
            eligibilitySummaryEn = "Traditional artisans and craftspeople engaged in 18 notified trades.",
            eligibilitySummaryHi = "18 पारंपरिक व्यवसायों से जुड़े कारीगर व शिल्पकार (न्यूनतम आयु 18 वर्ष)।",
            isRecommended = false,
            requiredDocsEn = listOf("Aadhaar e-KYC", "Digital Ration Card (NFSA)", "Bank Account Details"),
            requiredDocsHi = listOf("आधार ई-केवाईसी", "डिजिटल राशन कार्ड", "बैंक खाता विवरण"),
            benefitsListEn = listOf(
                "PM Vishwakarma Certificate & ID Card + ₹15,000 e-voucher toolkit grant",
                "Up to ₹3 lakh collateral-free enterprise credit in two tranches"
            ),
            benefitsListHi = listOf(
                "पीएम विश्वकर्मा प्रमाणपत्र व ₹15,000 टूलकिट ई-वाउचर",
                "दो चरणों में ₹3 लाख तक बिना गारंटी ऋण सुविधा"
            ),
            conditionsEn = listOf(
                "Applicant aged 18+ working on self-employment basis in eligible trade"
            ),
            conditionsHi = listOf(
                "आवेदक आयु 18+ वर्ष व स्व-रोजगार पारंपरिक कारीगर हो"
            ),
            stepsEn = listOf(
                "Apply at nearest CSC with Aadhaar biometric verification"
            ),
            stepsHi = listOf(
                "नजदीकी CSC केंद्र पर आधार सत्यापन के साथ पंजीकरण कराएं"
            ),
            officialUrl = "https://pmvishwakarma.gov.in/"
        )
    )

    private fun stateSchemesFor(state: String, district: String): List<SchemeCatalogEntry> {
        val flagship = curatedStateSchemes(state, district)
        val districtPortalScheme = SchemeCatalogEntry(
            id = "state-${slug(state)}-district-welfare",
            nameEn = "$state Social Security & Old-Age Pension ($district)",
            nameHi = "$state सामाजिक सुरक्षा एवं वृद्धावस्था पेंशन ($district)",
            departmentEn = "Dept. of Social Welfare, $state",
            departmentHi = "समाज कल्याण विभाग, $state",
            jurisdiction = JurisdictionType.STATE,
            stateKey = state,
            category = SchemeCategory.SOCIAL_SECURITY,
            benefitSummaryEn = "Monthly state DBT pension & district social-welfare relief for eligible residents in $district.",
            benefitSummaryHi = "$district के पात्र निवासियों हेतु मासिक राज्य डीबीटी पेंशन एवं समाज कल्याण सहायता।",
            eligibilitySummaryEn = "Permanent residents of $state ($district district) meeting state income/age criteria.",
            eligibilitySummaryHi = "$state ($district जिला) के निवासी जो निर्धारित आयु व आय शर्तें पूर्ण करते हों।",
            matchLabelEn = "$state Scheme",
            matchLabelHi = "$state योजना",
            isRecommended = true,
            requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate", "Income Certificate"),
            requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र", "आय प्रमाणपत्र"),
            benefitsListEn = listOf(
                "Direct monthly pension transfer processed via $district Social Welfare Office",
                "Priority linkage with district grievance redressal camp"
            ),
            benefitsListHi = listOf(
                "$district समाज कल्याण कार्यालय द्वारा मासिक डीबीटी पेंशन सहायता",
                "जिला जन-सुविधा शिविर के माध्यम से त्वरित निवारण"
            ),
            conditionsEn = listOf(
                "Domicile of $state with verified district residence in $district",
                "Verified annual household income within state BPL / social pension limits"
            ),
            conditionsHi = listOf(
                "$state का मूल निवासी तथा $district में पते का सत्यापन",
                "राज्य सामाजिक पेंशन आय सीमा के अंतर्गत"
            ),
            stepsEn = listOf(
                "Verify Domicile and Income Certificates in DigiLocker",
                "Apply through $state e-District / Social Welfare portal or $district Tehsil CSC"
            ),
            stepsHi = listOf(
                "डिजिलॉकर में निवास व आय प्रमाणपत्र सत्यापित करें",
                "$state ई-डिस्ट्रिक्ट पोर्टल या $district तहसील CSC केंद्र से आवेदन करें"
            ),
            officialUrl = "https://www.myscheme.gov.in/search"
        )
        return flagship + districtPortalScheme
    }

    private fun curatedStateSchemes(state: String, district: String): List<SchemeCatalogEntry> =
        when (state) {
            "Uttar Pradesh" -> listOf(
                SchemeCatalogEntry(
                    id = "up-women-pension",
                    nameEn = "UP Destitute Women Pension Scheme",
                    nameHi = "निराश्रित महिला पेंशन योजना (उ.प्र.)",
                    departmentEn = "Dept. of Women Welfare, Uttar Pradesh",
                    departmentHi = "महिला कल्याण विभाग, उत्तर प्रदेश",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.WOMEN_AND_CHILD,
                    benefitSummaryEn = "₹1,000 monthly DBT financial support for eligible women residents in $district.",
                    benefitSummaryHi = "$district की पात्र निराश्रित महिलाओं को ₹1,000 प्रतिमाह डीबीटी सहायता।",
                    eligibilitySummaryEn = "Uttar Pradesh resident women aged 18+ with annual income within state cap.",
                    eligibilitySummaryHi = "उत्तर प्रदेश निवासी महिला, आयु 18+ वर्ष, निर्धारित वार्षिक आय सीमा के भीतर।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Income Certificate", "Domicile Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "आय प्रमाणपत्र", "निवास प्रमाणपत्र"),
                    benefitsListEn = listOf("₹1,000/month quarterly DBT directly into bank account"),
                    benefitsListHi = listOf("₹1,000 प्रतिमाह तिमाही डीबीटी सहायता सीधे बैंक खाते में"),
                    conditionsEn = listOf("Permanent resident of $district, Uttar Pradesh", "Age 18 years or above"),
                    conditionsHi = listOf("$district, उत्तर प्रदेश की स्थायी निवासी", "आयु 18 वर्ष या अधिक"),
                    stepsEn = listOf("Apply on sspy-up.gov.in and verify Aadhaar & Income certificate"),
                    stepsHi = listOf("sspy-up.gov.in पर आवेदन करें और आधार व आय प्रमाणपत्र सत्यापित करें"),
                    officialUrl = "https://sspy-up.gov.in/"
                ),
                SchemeCatalogEntry(
                    id = "up-kanya-sumangala",
                    nameEn = "Mukhyamantri Kanya Sumangala Yojana",
                    nameHi = "मुख्यमंत्री कन्या सुमंगला योजना",
                    departmentEn = "Dept. of Women & Child Development, UP",
                    departmentHi = "महिला एवं बाल विकास विभाग, उ.प्र.",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.EDUCATION,
                    benefitSummaryEn = "₹25,000 total milestone grant across birth, immunisation, and schooling stages.",
                    benefitSummaryHi = "जन्म से स्नातक स्तर तक छह चरणों में कुल ₹25,000 की प्रोत्साहन राशि।",
                    eligibilitySummaryEn = "UP families with up to 2 girl children and annual income up to ₹3 lakh.",
                    eligibilitySummaryHi = "उ.प्र. निवासी परिवार, वार्षिक आय ₹3 लाख तक (अधिकतम 2 पुत्रियां)।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य योजना",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate", "Income Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र", "आय प्रमाणपत्र"),
                    benefitsListEn = listOf("₹25,000 across 6 education/health milestones verified in $district"),
                    benefitsListHi = listOf("$district में सत्यापन के साथ 6 चरणों में ₹25,000 सहायता"),
                    conditionsEn = listOf("Domicile of Uttar Pradesh", "Annual family income ≤ ₹3,00,000"),
                    conditionsHi = listOf("उत्तर प्रदेश का निवास प्रमाण", "वार्षिक पारिवारिक आय ₹3,00,000 से कम"),
                    stepsEn = listOf("Register on mksy.up.gov.in and attach Income & Domicile proof"),
                    stepsHi = listOf("mksy.up.gov.in पर पंजीकरण कर आय व निवास प्रमाणपत्र अपलोड करें"),
                    officialUrl = "https://mksy.up.gov.in/"
                )
            )

            "Maharashtra" -> listOf(
                SchemeCatalogEntry(
                    id = "mh-ladki-bahin",
                    nameEn = "Mukhyamantri Majhi Ladki Bahin Yojana",
                    nameHi = "मुख्यमंत्री माझी लाडकी बहीण योजना",
                    departmentEn = "Women & Child Development Dept., Maharashtra",
                    departmentHi = "महिला एवं बाल विकास विभाग, महाराष्ट्र",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.WOMEN_AND_CHILD,
                    benefitSummaryEn = "₹1,500 monthly DBT financial independence grant for eligible women in $district.",
                    benefitSummaryHi = "$district की पात्र महिलाओं को ₹1,500 प्रतिमाह डीबीटी आर्थिक सहायता।",
                    eligibilitySummaryEn = "Maharashtra resident women aged 21–65 with family income ≤ ₹2.5 lakh.",
                    eligibilitySummaryHi = "महाराष्ट्र निवासी 21–65 वर्ष की महिलाएं, पारिवारिक आय ₹2.5 लाख तक।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate", "Income Certificate", "Digital Ration Card (NFSA)"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र", "आय प्रमाणपत्र", "राशन कार्ड"),
                    benefitsListEn = listOf("₹1,500/month DBT into Aadhaar-linked bank account"),
                    benefitsListHi = listOf("आधार-लिंक्ड खाते में ₹1,500 प्रतिमाह डीबीटी सहायता"),
                    conditionsEn = listOf("Resident of Maharashtra ($district)", "Annual family income ≤ ₹2,50,000"),
                    conditionsHi = listOf("महाराष्ट्र ($district) की निवासी", "वार्षिक आय ₹2,50,000 से कम"),
                    stepsEn = listOf("Submit via ladakibahin.maharashtra.gov.in or Nari Shakti Doot"),
                    stepsHi = listOf("ladakibahin.maharashtra.gov.in या नारी शक्ति दूत ऐप से आवेदन करें"),
                    officialUrl = "https://ladakibahin.maharashtra.gov.in/"
                ),
                SchemeCatalogEntry(
                    id = "mh-namo-shetkari",
                    nameEn = "Namo Shetkari Mahasanman Nidhi",
                    nameHi = "नमो शेतकरी महासम्मान निधि योजना",
                    departmentEn = "Dept. of Agriculture, Maharashtra",
                    departmentHi = "कृषि विभाग, महाराष्ट्र",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.AGRICULTURE,
                    benefitSummaryEn = "Additional ₹6,000/year state support to PM-KISAN farmers in $district.",
                    benefitSummaryHi = "$district के पीएम-किसान किसानों को अतिरिक्त ₹6,000 प्रति वर्ष सहायता।",
                    eligibilitySummaryEn = "PM-KISAN verified landholding farmers domiciled in Maharashtra.",
                    eligibilitySummaryHi = "महाराष्ट्र के पीएम-किसान पंजीकृत भूमिधारक किसान।",
                    matchLabelEn = "Likely Eligible",
                    matchLabelHi = "संभावित पात्र",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र"),
                    benefitsListEn = listOf("₹6,000 state top-up over and above ₹6,000 PM-KISAN benefit"),
                    benefitsListHi = listOf("पीएम-किसान के ₹6,000 के अतिरिक्त ₹6,000 राज्य अनुदान"),
                    conditionsEn = listOf("Active PM-KISAN beneficiary in Maharashtra"),
                    conditionsHi = listOf("महाराष्ट्र में सक्रिय पीएम-किसान लाभार्थी"),
                    stepsEn = listOf("Linked automatically via District Agriculture Office once PM-KISAN e-KYC completes"),
                    stepsHi = listOf("पीएम-किसान ई-केवाईसी के बाद जिला कृषि कार्यालय द्वारा स्वचालित जुड़ाव"),
                    officialUrl = "https://nsmny.mahait.org/"
                )
            )

            "Karnataka" -> listOf(
                SchemeCatalogEntry(
                    id = "ka-gruha-lakshmi",
                    nameEn = "Gruha Lakshmi Guarantee Scheme",
                    nameHi = "गृह लक्ष्मी गारंटी योजना (कर्नाटक)",
                    departmentEn = "Dept. of Women & Child Development, Karnataka",
                    departmentHi = "महिला एवं बाल विकास विभाग, कर्नाटक",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.WOMEN_AND_CHILD,
                    benefitSummaryEn = "₹2,000 per month to women heads of Ration Card families in $district.",
                    benefitSummaryHi = "$district के राशन कार्ड परिवारों की महिला मुखिया को ₹2,000 प्रतिमाह सहायता।",
                    eligibilitySummaryEn = "Women listed as head of Antyodaya, BPL, or APL ration card in Karnataka.",
                    eligibilitySummaryHi = "कर्नाटक के BPL/APL/अंत्योदय राशन कार्ड में महिला मुखिया के रूप में दर्ज।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Digital Ration Card (NFSA)"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "डिजिटल राशन कार्ड"),
                    benefitsListEn = listOf("₹2,000 monthly DBT transferred to household head"),
                    benefitsListHi = listOf("₹2,000 मासिक डीबीटी सहायता"),
                    conditionsEn = listOf("Valid Karnataka ration card with woman family head"),
                    conditionsHi = listOf("कर्नाटक का वैध राशन कार्ड"),
                    stepsEn = listOf("Register via Seva Sindhu portal or $district KarnatakaOne centre"),
                    stepsHi = listOf("सेवा सिंधु पोर्टल या $district KarnatakaOne केंद्र से पंजीकरण करें"),
                    officialUrl = "https://sevasindhugs.karnataka.gov.in/"
                )
            )

            "Tamil Nadu" -> listOf(
                SchemeCatalogEntry(
                    id = "tn-kalaignar-magalir",
                    nameEn = "Kalaignar Magalir Urimai Thittam",
                    nameHi = "कलैग्नार मगलिर उरीमई थिट्टम (तमिलनाडु)",
                    departmentEn = "Special Programme Implementation Dept., Tamil Nadu",
                    departmentHi = "विशेष कार्यक्रम कार्यान्वयन विभाग, तमिलनाडु",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.WOMEN_AND_CHILD,
                    benefitSummaryEn = "₹1,000 monthly basic-income entitlement for eligible women family heads in $district.",
                    benefitSummaryHi = "$district की पात्र महिला परिवार मुखिया को ₹1,000 प्रतिमाह सहायता।",
                    eligibilitySummaryEn = "Tamil Nadu ration card households aged 21+ meeting income/land norms.",
                    eligibilitySummaryHi = "तमिलनाडु के पात्र राशन कार्ड परिवार (आयु 21+ वर्ष)।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Digital Ration Card (NFSA)", "Income Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "डिजिटल राशन कार्ड", "आय प्रमाणपत्र"),
                    benefitsListEn = listOf("₹1,000/month DBT on the 15th of every month"),
                    benefitsListHi = listOf("हर माह ₹1,000 सीधा बैंक खाते में"),
                    conditionsEn = listOf("Annual family income below ₹2.5 lakh"),
                    conditionsHi = listOf("वार्षिक पारिवारिक आय ₹2.5 लाख से कम"),
                    stepsEn = listOf("Apply at $district e-Sevai centre or fair-price shop camp"),
                    stepsHi = listOf("$district ई-सेवाई केंद्र में आवेदन जमा करें"),
                    officialUrl = "https://kmut.tn.gov.in/"
                )
            )

            "Bihar" -> listOf(
                SchemeCatalogEntry(
                    id = "br-student-credit",
                    nameEn = "Bihar Student Credit Card Scheme",
                    nameHi = "बिहार स्टूडेंट क्रेडिट कार्ड योजना",
                    departmentEn = "Education Dept., Government of Bihar",
                    departmentHi = "शिक्षा विभाग, बिहार सरकार",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.EDUCATION,
                    benefitSummaryEn = "Education loan up to ₹4 lakh at nominal interest for higher studies from $district.",
                    benefitSummaryHi = "$district के 12वीं पास छात्रों को उच्च शिक्षा हेतु ₹4 लाख तक शिक्षा ऋण सहायता।",
                    eligibilitySummaryEn = "Bihar permanent residents who passed Class 12 and secured admission in recognised college.",
                    eligibilitySummaryHi = "बिहार निवासी छात्र जिन्होंने मान्यता प्राप्त संस्थान में प्रवेश लिया हो।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य योजना",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate", "Income Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र", "आय प्रमाणपत्र"),
                    benefitsListEn = listOf("Up to ₹4,00,000 covering tuition, hostel, and books"),
                    benefitsListHi = listOf("ट्यूशन शुल्क, छात्रावास व पुस्तकों हेतु ₹4,00,000 तक सहायता"),
                    conditionsEn = listOf("Resident of $district, Bihar", "Age up to 25 years"),
                    conditionsHi = listOf("$district, बिहार का निवासी", "आयु 25 वर्ष तक"),
                    stepsEn = listOf("Apply on 7nishchay-yuvaupmission.bihar.gov.in and visit DRCC $district"),
                    stepsHi = listOf("पोर्टल पर आवेदन कर $district DRCC केंद्र में दस्तावेज़ सत्यापन कराएं"),
                    officialUrl = "https://www.7nishchay-yuvaupmission.bihar.gov.in/"
                )
            )

            "Rajasthan" -> listOf(
                SchemeCatalogEntry(
                    id = "rj-maa-yojana",
                    nameEn = "Mukhyamantri Ayushman Arogya (MAA) Yojana",
                    nameHi = "मुख्यमंत्री आयुष्मान आरोग्य योजना (राजस्थान)",
                    departmentEn = "Dept. of Medical & Health, Rajasthan",
                    departmentHi = "चिकित्सा एवं स्वास्थ्य विभाग, राजस्थान",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.HEALTHCARE,
                    benefitSummaryEn = "Up to ₹25 lakh cashless health insurance coverage in $district & Rajasthan.",
                    benefitSummaryHi = "$district व राजस्थान में ₹25 लाख तक कैशलेस स्वास्थ्य बीमा सुरक्षा।",
                    eligibilitySummaryEn = "Jan Aadhaar / NFSA eligible families of Rajasthan.",
                    eligibilitySummaryHi = "राजस्थान के जन आधार एवं NFSA पात्र परिवार।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Digital Ration Card (NFSA)"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "डिजिटल राशन कार्ड"),
                    benefitsListEn = listOf("Cashless treatment up to ₹25 lakh + ₹10 lakh accident cover"),
                    benefitsListHi = listOf("₹25 लाख तक कैशलेस उपचार व ₹10 लाख दुर्घटना बीमा"),
                    conditionsEn = listOf("Registered Rajasthan family under Jan Aadhaar"),
                    conditionsHi = listOf("जन आधार में पंजीकृत राजस्थान परिवार"),
                    stepsEn = listOf("Link Jan Aadhaar / Aadhaar via e-Mitra in $district"),
                    stepsHi = listOf("$district ई-मित्र केंद्र से जन आधार व आधार लिंक करें"),
                    officialUrl = "https://maa.rajasthan.gov.in/"
                )
            )

            "West Bengal" -> listOf(
                SchemeCatalogEntry(
                    id = "wb-lakshmir-bhandar",
                    nameEn = "Lakshmir Bhandar Scheme",
                    nameHi = "लक्ष्मी भंडार योजना (पश्चिम बंगाल)",
                    departmentEn = "Dept. of Women & Child Development, West Bengal",
                    departmentHi = "महिला एवं बाल विकास विभाग, पश्चिम बंगाल",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.WOMEN_AND_CHILD,
                    benefitSummaryEn = "Monthly basic income support (₹1,000 / ₹1,200) for women in $district.",
                    benefitSummaryHi = "$district की महिलाओं को ₹1,000 / ₹1,200 मासिक आर्थिक सहायता।",
                    eligibilitySummaryEn = "Permanent women residents of West Bengal aged 25–60.",
                    eligibilitySummaryHi = "पश्चिम बंगाल की 25–60 वर्ष की स्थायी महिला निवासी।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र"),
                    benefitsListEn = listOf("Direct monthly bank transfer via Swasthya Sathi linked profile"),
                    benefitsListHi = listOf("सीधे बैंक खाते में मासिक डीबीटी सहायता"),
                    conditionsEn = listOf("Resident of $district, West Bengal", "Age 25 to 60 years"),
                    conditionsHi = listOf("$district, पश्चिम बंगाल की निवासी", "आयु 25 से 60 वर्ष"),
                    stepsEn = listOf("Apply via Duare Sarkar camp or BDO / SDO office in $district"),
                    stepsHi = listOf("$district में दुआरे सरकार शिविर या BDO कार्यालय में आवेदन करें"),
                    officialUrl = "https://socialsecurity.wb.gov.in/"
                )
            )

            "Madhya Pradesh" -> listOf(
                SchemeCatalogEntry(
                    id = "mp-ladli-behna",
                    nameEn = "Mukhyamantri Ladli Behna Yojana",
                    nameHi = "मुख्यमंत्री लाड़ली बहना योजना (म.प्र.)",
                    departmentEn = "Dept. of Women & Child Development, Madhya Pradesh",
                    departmentHi = "महिला एवं बाल विकास विभाग, मध्य प्रदेश",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.WOMEN_AND_CHILD,
                    benefitSummaryEn = "₹1,250 monthly DBT financial support for eligible women in $district.",
                    benefitSummaryHi = "$district की पात्र महिलाओं को ₹1,250 प्रतिमाह डीबीटी सहायता।",
                    eligibilitySummaryEn = "MP local resident women aged 21–60 with family income ≤ ₹2.5 lakh.",
                    eligibilitySummaryHi = "म.प्र. निवासी 21–60 वर्ष की महिलाएं, आय ₹2.5 लाख तक।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate", "Income Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र", "आय प्रमाणपत्र"),
                    benefitsListEn = listOf("₹1,250/month directly transferred to DBT-enabled bank account"),
                    benefitsListHi = listOf("₹1,250 प्रतिमाह सीधे DBT बैंक खाते में"),
                    conditionsEn = listOf("Resident of $district, Madhya Pradesh", "Not an income tax payee"),
                    conditionsHi = listOf("$district, मध्य प्रदेश की निवासी", "आयकर दाता न हो"),
                    stepsEn = listOf("Verify Samagra e-KYC and apply via Gram Panchayat / Ward office"),
                    stepsHi = listOf("समग्र ई-केवाईसी पूर्ण कर ग्राम पंचायत / वार्ड कार्यालय में आवेदन करें"),
                    officialUrl = "https://cmladlibahna.mp.gov.in/"
                )
            )

            "Gujarat" -> listOf(
                SchemeCatalogEntry(
                    id = "gj-namo-lakshmi",
                    nameEn = "Namo Lakshmi Girls Education Grant",
                    nameHi = "नमो लक्ष्मी छात्रा शिक्षा सहायता योजना",
                    departmentEn = "Dept. of Education, Gujarat",
                    departmentHi = "शिक्षा विभाग, गुजरात",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.EDUCATION,
                    benefitSummaryEn = "Up to ₹50,000 scholarship assistance from Class 9 to 12 in $district.",
                    benefitSummaryHi = "$district में कक्षा 9 से 12 की छात्राओं को कुल ₹50,000 तक छात्रवृत्ति।",
                    eligibilitySummaryEn = "Girl students in Gujarat schools with family annual income ≤ ₹6 lakh.",
                    eligibilitySummaryHi = "गुजरात के विद्यालयों में अध्ययनरत छात्राएं (वार्षिक आय ₹6 लाख तक)।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य योजना",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Income Certificate", "Domicile Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "आय प्रमाणपत्र", "निवास प्रमाणपत्र"),
                    benefitsListEn = listOf("₹10,000/yr in Classes 9–10 and ₹15,000/yr in Classes 11–12"),
                    benefitsListHi = listOf("कक्षा 9–10 में ₹10,000/वर्ष तथा 11–12 में ₹15,000/वर्ष सहायता"),
                    conditionsEn = listOf("Enrolled in recognised school in $district, Gujarat"),
                    conditionsHi = listOf("$district, गुजरात के मान्यता प्राप्त विद्यालय में नामांकित"),
                    stepsEn = listOf("Verify income & school enrollment through school Vidya Samiksha portal"),
                    stepsHi = listOf("विद्यालय पोर्टल के माध्यम से आय व नामांकन सत्यापित कराएं"),
                    officialUrl = "https://www.myscheme.gov.in/"
                )
            )

            "Odisha" -> listOf(
                SchemeCatalogEntry(
                    id = "od-subhadra",
                    nameEn = "SUBHADRA Women Empowerment Scheme",
                    nameHi = "सुभद्रा महिला सशक्तिकरण योजना (ओडिशा)",
                    departmentEn = "Dept. of Women & Child Development, Odisha",
                    departmentHi = "महिला एवं बाल विकास विभाग, ओडिशा",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.WOMEN_AND_CHILD,
                    benefitSummaryEn = "₹10,000/year in two installments (₹50,000 over 5 years) for women in $district.",
                    benefitSummaryHi = "$district की महिलाओं को ₹10,000 प्रति वर्ष (5 वर्षों में ₹50,000) सहायता।",
                    eligibilitySummaryEn = "Odisha resident women aged 21–60 under NFSA/SFSS or income cap ≤ ₹2.5 lakh.",
                    eligibilitySummaryHi = "ओडिशा निवासी 21–60 वर्ष की महिलाएं (वार्षिक आय ₹2.5 लाख तक)।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Digital Ration Card (NFSA)"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "डिजिटल राशन कार्ड"),
                    benefitsListEn = listOf("₹5,000 on Raksha Bandhan + ₹5,000 on International Women's Day"),
                    benefitsListHi = listOf("रक्षाबंधन पर ₹5,000 एवं महिला दिवस पर ₹5,000 डीबीटी"),
                    conditionsEn = listOf("Aadhaar DBT enabled bank account in $district, Odisha"),
                    conditionsHi = listOf("$district, ओडिशा में आधार DBT बैंक खाता"),
                    stepsEn = listOf("Submit e-KYC at Mo Seba Kendra / CSC or subhadra.odisha.gov.in"),
                    stepsHi = listOf("Mo Seba Kendra या subhadra.odisha.gov.in पर e-KYC कराएं"),
                    officialUrl = "https://subhadra.odisha.gov.in/"
                )
            )

            "Telangana" -> listOf(
                SchemeCatalogEntry(
                    id = "ts-gruha-jyothi",
                    nameEn = "Telangana Gruha Jyothi & Rythu Bharosa",
                    nameHi = "तेलंगाना गृह ज्योति एवं रायतु भरोसा",
                    departmentEn = "Energy & Agriculture Dept., Telangana",
                    departmentHi = "ऊर्जा एवं कृषि विभाग, तेलंगाना",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.HOUSING,
                    benefitSummaryEn = "Up to 200 units free domestic electricity & farmer input support in $district.",
                    benefitSummaryHi = "$district में घरेलू उपभोक्ताओं को 200 यूनिट मुफ्त बिजली व किसान सहायता।",
                    eligibilitySummaryEn = "Telangana white ration card households domiciled in $district.",
                    eligibilitySummaryHi = "तेलंगाना ($district) के पात्र राशन कार्ड धारक परिवार।",
                    matchLabelEn = "State Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Digital Ration Card (NFSA)"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "डिजिटल राशन कार्ड"),
                    benefitsListEn = listOf("Zero-bill domestic electricity up to 200 units/month"),
                    benefitsListHi = listOf("200 यूनिट तक मासिक घरेलू बिजली बिल में पूर्ण छूट"),
                    conditionsEn = listOf("Resident of $district with active Telangana ration card"),
                    conditionsHi = listOf("$district का निवासी एवं वैध राशन कार्ड"),
                    stepsEn = listOf("Link consumer number & ration card via Praja Palana Seva Kendra"),
                    stepsHi = listOf("प्रजा पालन सेवा केंद्र में उपभोक्ता संख्या व राशन कार्ड लिंक करें"),
                    officialUrl = "https://prajapalana.telangana.gov.in/"
                )
            )

            else -> listOf(
                SchemeCatalogEntry(
                    id = "state-${slug(state)}-education-aid",
                    nameEn = "$state Chief Minister Scholarship & Skill Grant",
                    nameHi = "$state मुख्यमंत्री छात्रवृत्ति एवं कौशल अनुदान",
                    departmentEn = "Dept. of Higher & Technical Education, $state",
                    departmentHi = "उच्च एवं तकनीकी शिक्षा विभाग, $state",
                    jurisdiction = JurisdictionType.STATE,
                    stateKey = state,
                    category = SchemeCategory.EDUCATION,
                    benefitSummaryEn = "State tuition support & district skill-training stipend for students in $district.",
                    benefitSummaryHi = "$district के छात्रों हेतु राज्य शिक्षण शुल्क सहायता व कौशल प्रशिक्षण भत्ता।",
                    eligibilitySummaryEn = "Students domiciled in $state with verified family income & academic record.",
                    eligibilitySummaryHi = "$state के मूल निवासी छात्र जिनकी पारिवारिक आय निर्धारित सीमा में हो।",
                    matchLabelEn = "$state Match",
                    matchLabelHi = "राज्य अनुशंसित",
                    isRecommended = true,
                    requiredDocsEn = listOf("Aadhaar e-KYC", "Domicile Certificate", "Income Certificate"),
                    requiredDocsHi = listOf("आधार ई-केवाईसी", "निवास प्रमाणपत्र", "आय प्रमाणपत्र"),
                    benefitsListEn = listOf(
                        "Tuition fee reimbursement & skill stipend via $state e-Scholarship portal"
                    ),
                    benefitsListHi = listOf(
                        "$state ई-छात्रवृत्ति पोर्टल द्वारा शिक्षण शुल्क व कौशल भत्ता"
                    ),
                    conditionsEn = listOf(
                        "Permanent domicile of $state ($district district)",
                        "DigiLocker Income & Domicile certificate verified"
                    ),
                    conditionsHi = listOf(
                        "$state ($district जिला) का स्थायी निवास",
                        "डिजिलॉकर द्वारा आय व निवास प्रमाणपत्र सत्यापित"
                    ),
                    stepsEn = listOf(
                        "Connect DigiLocker to import Domicile & Income Certificates",
                        "Apply through $state State Portal / District Education Officer ($district)"
                    ),
                    stepsHi = listOf(
                        "डिजिलॉकर से निवास व आय प्रमाणपत्र जोड़ें",
                        "$state राज्य पोर्टल या जिला शिक्षा कार्यालय ($district) से आवेदन करें"
                    ),
                    officialUrl = "https://www.myscheme.gov.in/"
                )
            )
        }

    private fun slug(value: String): String =
        value.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
}

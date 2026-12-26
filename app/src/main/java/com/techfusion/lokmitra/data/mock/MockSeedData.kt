package com.techfusion.lokmitra.data.mock

import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.domain.model.ActivityItem
import com.techfusion.lokmitra.domain.model.ApplicationJourneySummary
import com.techfusion.lokmitra.domain.model.ApplicationWorkflowStatus
import com.techfusion.lokmitra.domain.model.CitizenProfile
import com.techfusion.lokmitra.domain.model.HomeDashboardData
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.PendingAction
import com.techfusion.lokmitra.domain.model.PendingActionType
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeSummary

/**
 * Sample localized mock data for offline-first MVP development before FastAPI backend integration.
 */
object MockSeedData {

    fun citizenProfile(language: AppLanguage): CitizenProfile =
        if (language == AppLanguage.HINDI) {
            CitizenProfile(
                citizenId = "cit-in-001",
                displayName = "आशा देवी",
                state = "उत्तर प्रदेश",
                district = "वाराणसी",
                preferredLanguage = language
            )
        } else {
            CitizenProfile(
                citizenId = "cit-in-001",
                displayName = "Asha Devi",
                state = "Uttar Pradesh",
                district = "Varanasi",
                preferredLanguage = language
            )
        }

    fun homeDashboard(language: AppLanguage): HomeDashboardData {
        val isHindi = language == AppLanguage.HINDI
        val schemes = sampleSchemes(isHindi)

        val pendingActions = if (isHindi) {
            listOf(
                PendingAction(
                    id = "act-1",
                    title = "आय प्रमाणपत्र पुनः अपलोड करें",
                    description = "अंतिम अपलोड धुंधला था। पीएम आवास पात्रता जाँच के लिए स्पष्ट PDF या फ़ोटो अपलोड करें।",
                    actionLabel = "दस्तावेज़ अपलोड करें",
                    type = PendingActionType.REUPLOAD_DOCUMENT,
                    targetId = "doc-income-01"
                ),
                PendingAction(
                    id = "act-2",
                    title = "आयुष्मान भारत परिवार शर्तें जांचें",
                    description = "राशन कार्ड श्रेणी के आधार पर 1 पात्रता शर्त का सत्यापन शेष है।",
                    actionLabel = "पात्रता देखें",
                    type = PendingActionType.VERIFY_ELIGIBILITY,
                    targetId = "pmjay"
                )
            )
        } else {
            listOf(
                PendingAction(
                    id = "act-1",
                    title = "Re-upload Income Certificate",
                    description = "Previous scan was unreadable. Upload a clear PDF or photo to verify PM Awas income criteria.",
                    actionLabel = "Upload Document",
                    type = PendingActionType.REUPLOAD_DOCUMENT,
                    targetId = "doc-income-01"
                ),
                PendingAction(
                    id = "act-2",
                    title = "Verify Ayushman Bharat family status",
                    description = "1 eligibility criterion needs ration card confirmation before final guidance.",
                    actionLabel = "Review Criteria",
                    type = PendingActionType.VERIFY_ELIGIBILITY,
                    targetId = "pmjay"
                )
            )
        }

        val activeApplications = if (isHindi) {
            listOf(
                ApplicationJourneySummary(
                    applicationId = "app-pmkisan-402",
                    schemeId = "pm-kisan",
                    schemeName = "पीएम-किसान सम्मान निधि",
                    referenceNumber = "LM-UP-2026-402",
                    status = ApplicationWorkflowStatus.DOCUMENT_PENDING,
                    statusLabel = "दस्तावेज़ लंबित",
                    completedSteps = 3,
                    totalSteps = 5,
                    pendingDocuments = listOf("खतौनी / भूमि अभिलेख"),
                    nextRecommendedAction = "भूमि स्वामित्व दस्तावेज़ अपलोड करें",
                    lastUpdatedLabel = "आज, सुबह 10:15"
                ),
                ApplicationJourneySummary(
                    applicationId = "app-pmay-118",
                    schemeId = "pmay-g",
                    schemeName = "पीएम आवास योजना (ग्रामीण)",
                    referenceNumber = "LM-UP-2026-118",
                    status = ApplicationWorkflowStatus.ACTION_REQUIRED,
                    statusLabel = "कार्रवाई आवश्यक",
                    completedSteps = 2,
                    totalSteps = 5,
                    pendingDocuments = listOf("आय प्रमाणपत्र"),
                    nextRecommendedAction = "स्पष्ट आय प्रमाणपत्र पुनः अपलोड करें",
                    lastUpdatedLabel = "कल"
                )
            )
        } else {
            listOf(
                ApplicationJourneySummary(
                    applicationId = "app-pmkisan-402",
                    schemeId = "pm-kisan",
                    schemeName = "PM-KISAN Samman Nidhi",
                    referenceNumber = "LM-UP-2026-402",
                    status = ApplicationWorkflowStatus.DOCUMENT_PENDING,
                    statusLabel = "Document Pending",
                    completedSteps = 3,
                    totalSteps = 5,
                    pendingDocuments = listOf("Land Record (Khatauni)"),
                    nextRecommendedAction = "Upload verified land ownership extract",
                    lastUpdatedLabel = "Today, 10:15 AM"
                ),
                ApplicationJourneySummary(
                    applicationId = "app-pmay-118",
                    schemeId = "pmay-g",
                    schemeName = "PM Awas Yojana (Gramin)",
                    referenceNumber = "LM-UP-2026-118",
                    status = ApplicationWorkflowStatus.ACTION_REQUIRED,
                    statusLabel = "Action Required",
                    completedSteps = 2,
                    totalSteps = 5,
                    pendingDocuments = listOf("Income Certificate"),
                    nextRecommendedAction = "Re-upload clear Income Certificate",
                    lastUpdatedLabel = "Yesterday"
                )
            )
        }

        val recentActivity = if (isHindi) {
            listOf(
                ActivityItem(
                    id = "hist-1",
                    title = "पीएम-किसान पात्रता मूल्यांकन",
                    subtitle = "4 में से 3 शर्तें पूर्ण • भूमि अभिलेख सत्यापन शेष",
                    timestampLabel = "2 घंटे पहले"
                ),
                ActivityItem(
                    id = "hist-2",
                    title = "आधार पते का डेटा निकाला गया",
                    subtitle = "वाराणसी, उत्तर प्रदेश मिलान सफल",
                    timestampLabel = "कल"
                ),
                ActivityItem(
                    id = "hist-3",
                    title = "आवास योजना आवेदन ड्राफ्ट सहेजा गया",
                    subtitle = "संदर्भ: LM-UP-2026-118",
                    timestampLabel = "3 दिन पहले"
                )
            )
        } else {
            listOf(
                ActivityItem(
                    id = "hist-1",
                    title = "PM-KISAN Eligibility Assessment",
                    subtitle = "3 of 4 criteria satisfied • Land record check pending",
                    timestampLabel = "2 hours ago"
                ),
                ActivityItem(
                    id = "hist-2",
                    title = "Aadhaar Address Extracted",
                    subtitle = "Matched Varanasi, Uttar Pradesh",
                    timestampLabel = "Yesterday"
                ),
                ActivityItem(
                    id = "hist-3",
                    title = "Saved PM Awas Application Journey",
                    subtitle = "Reference: LM-UP-2026-118",
                    timestampLabel = "3 days ago"
                )
            )
        }

        return HomeDashboardData(
            citizen = citizenProfile(language),
            pendingActions = pendingActions,
            discoverSchemes = schemes,
            recommendedSchemes = schemes.filter { it.isRecommended },
            activeApplications = activeApplications,
            recentActivity = recentActivity
        )
    }

    private fun sampleSchemes(isHindi: Boolean): List<SchemeSummary> =
        if (isHindi) {
            listOf(
                SchemeSummary(
                    id = "pm-kisan",
                    name = "पीएम-किसान सम्मान निधि",
                    department = "कृषि एवं किसान कल्याण मंत्रालय",
                    jurisdiction = JurisdictionType.CENTRAL,
                    category = SchemeCategory.AGRICULTURE,
                    benefitSummary = "पात्र किसान परिवारों को ₹6,000 प्रति वर्ष तीन किस्तों में सीधा बैंक अंतरण।",
                    eligibilitySummary = "कृषि योग्य भूमि वाले लघु एवं सीमांत किसान परिवार।",
                    matchLabel = "संभावित पात्र",
                    isRecommended = true
                ),
                SchemeSummary(
                    id = "pmjay",
                    name = "आयुष्मान भारत (पीएम-जेएवाई)",
                    department = "राष्ट्रीय स्वास्थ्य प्राधिकरण",
                    jurisdiction = JurisdictionType.CENTRAL,
                    category = SchemeCategory.HEALTHCARE,
                    benefitSummary = "सूचीबद्ध अस्पतालों में प्रति परिवार ₹5 लाख तक का कैशलेस स्वास्थ्य बीमा।",
                    eligibilitySummary = "SECC-2011 / पात्र राशन कार्ड वाले परिवार।",
                    matchLabel = "1 शर्त जाँच शेष",
                    isRecommended = true
                ),
                SchemeSummary(
                    id = "up-pension",
                    name = "निराश्रित महिला पेंशन योजना",
                    department = "महिला कल्याण विभाग, उ.प्र.",
                    jurisdiction = JurisdictionType.STATE,
                    stateName = "उत्तर प्रदेश",
                    category = SchemeCategory.SOCIAL_SECURITY,
                    benefitSummary = "पात्र महिलाओं को ₹1,000 प्रतिमाह डीबीटी सहायता।",
                    eligibilitySummary = "उत्तर प्रदेश निवासी, आयु 18+ वर्ष, आय सीमा के भीतर।",
                    matchLabel = "अनुशंसित",
                    isRecommended = true
                ),
                SchemeSummary(
                    id = "nsp-scholarship",
                    name = "राष्ट्रीय छात्रवृत्ति पोर्टल (पोस्ट-मैट्रिक)",
                    department = "सामाजिक न्याय एवं अधिकारिता मंत्रालय",
                    jurisdiction = JurisdictionType.CENTRAL,
                    category = SchemeCategory.EDUCATION,
                    benefitSummary = "उच्च शिक्षा हेतु ट्यूशन शुल्क एवं रखरखाव भत्ता।",
                    eligibilitySummary = "मान्यता प्राप्त संस्थान में अध्ययनरत छात्र, पारिवारिक आय सीमा लागू।",
                    isRecommended = false
                )
            )
        } else {
            listOf(
                SchemeSummary(
                    id = "pm-kisan",
                    name = "PM-KISAN Samman Nidhi",
                    department = "Ministry of Agriculture & Farmers Welfare",
                    jurisdiction = JurisdictionType.CENTRAL,
                    category = SchemeCategory.AGRICULTURE,
                    benefitSummary = "₹6,000 per year in three equal installments directly to eligible farmer bank accounts.",
                    eligibilitySummary = "Landholding farmer families subject to exclusion criteria.",
                    matchLabel = "Likely Eligible",
                    isRecommended = true
                ),
                SchemeSummary(
                    id = "pmjay",
                    name = "Ayushman Bharat (PM-JAY)",
                    department = "National Health Authority",
                    jurisdiction = JurisdictionType.CENTRAL,
                    category = SchemeCategory.HEALTHCARE,
                    benefitSummary = "Up to ₹5 lakh per family per year for secondary and tertiary hospital care.",
                    eligibilitySummary = "SECC-2011 deprived households and eligible ration card families.",
                    matchLabel = "1 Check Pending",
                    isRecommended = true
                ),
                SchemeSummary(
                    id = "up-pension",
                    name = "UP Destitute Women Pension Scheme",
                    department = "Dept. of Women Welfare, Uttar Pradesh",
                    jurisdiction = JurisdictionType.STATE,
                    stateName = "Uttar Pradesh",
                    category = SchemeCategory.SOCIAL_SECURITY,
                    benefitSummary = "₹1,000 monthly financial assistance via Direct Benefit Transfer.",
                    eligibilitySummary = "UP resident women aged 18+ within annual household income threshold.",
                    matchLabel = "Recommended",
                    isRecommended = true
                ),
                SchemeSummary(
                    id = "nsp-scholarship",
                    name = "NSP Post-Matric Scholarship",
                    department = "Ministry of Social Justice & Empowerment",
                    jurisdiction = JurisdictionType.CENTRAL,
                    category = SchemeCategory.EDUCATION,
                    benefitSummary = "Tuition fee reimbursement and monthly maintenance allowance for students.",
                    eligibilitySummary = "Enrolled post-matric students meeting prescribed family income limits.",
                    isRecommended = false
                )
            )
        }
}

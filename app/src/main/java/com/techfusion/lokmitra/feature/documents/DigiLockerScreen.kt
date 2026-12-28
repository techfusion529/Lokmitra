package com.techfusion.lokmitra.feature.documents

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.BlurLoadingBox
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.ShimmerCardSkeleton
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.core.design.theme.IndiaGreen600
import com.techfusion.lokmitra.data.remote.dto.UserDocumentDto
import java.io.ByteArrayOutputStream

private val UPLOAD_DOC_OPTIONS = listOf(
    "income_certificate" to R.string.doc_type_income,
    "caste_certificate" to R.string.doc_type_caste,
    "domicile_certificate" to R.string.doc_type_domicile,
    "academic_marksheet" to R.string.doc_type_marksheet,
    "bank_proof" to R.string.doc_type_bank,
    "aadhaar" to R.string.doc_title_aadhaar,
    "pan" to R.string.doc_title_pan,
    "driving_licence" to R.string.doc_title_dl
)

@Composable
fun DigiLockerRoute(
    schemeId: String?,
    schemeName: String?,
    onBack: (() -> Unit)? = null,
    viewModel: DigiLockerViewModel = hiltViewModel()
) {
    DocsVaultAuthGate(onCancel = onBack) {
        DigiLockerVaultContent(
            schemeId = schemeId,
            schemeName = schemeName,
            onBack = onBack,
            viewModel = viewModel
        )
    }
}

@Composable
private fun DigiLockerVaultContent(
    schemeId: String?,
    schemeName: String?,
    onBack: (() -> Unit)?,
    viewModel: DigiLockerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingReplaceDocId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(schemeId, schemeName) {
        viewModel.initialize(schemeId, schemeName)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val replaceId = pendingReplaceDocId
        pendingReplaceDocId = null
        if (uri == null) return@rememberLauncherForActivityResult
        val resolved = readPickedDocument(context, uri)
        if (resolved == null) {
            viewModel.reportLaunchError("Could not read selected file. Please try another PDF or image.")
            return@rememberLauncherForActivityResult
        }
        val (name, mime, bytes) = resolved
        if (replaceId != null) {
            viewModel.reuploadDocument(replaceId, name, mime, bytes)
        } else {
            viewModel.uploadManualDocument(name, mime, bytes)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        val bytes = out.toByteArray()
        viewModel.uploadManualDocument(
            filename = "${uiState.selectedUploadDocType}.jpg",
            mimeType = "image/jpeg",
            bytes = bytes
        )
    }

    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.onboarding_back))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.discover_verify_digilocker), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        uiState.schemeName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val isConnected = uiState.activeSession?.status == "succeeded"
            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_digilocker_logo),
                            contentDescription = "DigiLocker",
                            modifier = Modifier.size(36.dp)
                        )
                        Column {
                            Text(
                                if (isConnected) stringResource(R.string.auth_digilocker_title)
                                else stringResource(R.string.digilocker_supported_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isConnected) {
                                StatusBadge(text = stringResource(R.string.digilocker_status_connected), tone = BadgeTone.VERIFIED)
                            }
                        }
                    }
                    if (uiState.activeSession != null) {
                        IconButton(
                            onClick = viewModel::checkStatusAndRetrieve,
                            enabled = !uiState.isLoading
                        ) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.digilocker_refresh_cta),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (isConnected) stringResource(R.string.digilocker_already_connected_body)
                    else stringResource(R.string.digilocker_supported_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isConnected) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = uiState.consentGiven, onCheckedChange = viewModel::setConsent)
                        Text(
                            stringResource(R.string.digilocker_consent_checkbox),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.startDigiLockerSession { session ->
                                when (val res = SandboxDigiLockerSdkLauncher.launch(context, session.sdkInit)) {
                                    is SandboxLaunchResult.LaunchedHostedFlow -> Unit
                                    is SandboxLaunchResult.SdkIntegrationRequired -> viewModel.reportLaunchError(res.message)
                                    is SandboxLaunchResult.LaunchFailed -> viewModel.reportLaunchError(res.reason)
                                }
                            }
                        },
                        enabled = !uiState.isLoading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text(stringResource(R.string.digilocker_connect_cta))
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                viewModel.startDigiLockerSession { session ->
                                    when (val res = SandboxDigiLockerSdkLauncher.launch(context, session.sdkInit)) {
                                        is SandboxLaunchResult.LaunchedHostedFlow -> Unit
                                        is SandboxLaunchResult.SdkIntegrationRequired -> viewModel.reportLaunchError(res.message)
                                        is SandboxLaunchResult.LaunchFailed -> viewModel.reportLaunchError(res.reason)
                                    }
                                }
                            },
                            enabled = !uiState.isLoading
                        ) {
                            Text(stringResource(R.string.digilocker_reconnect_cta))
                        }
                    }
                }
            }

            // Manual Document Upload fallback powered by Sarvam Vision / Document AI
            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(stringResource(R.string.upload_section_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            stringResource(R.string.upload_section_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UPLOAD_DOC_OPTIONS.forEach { (code, labelRes) ->
                        FilterChip(
                            selected = uiState.selectedUploadDocType == code,
                            onClick = { viewModel.selectUploadDocType(code) },
                            label = { Text(stringResource(labelRes), maxLines = 1) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            pendingReplaceDocId = null
                            filePickerLauncher.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
                        },
                        enabled = !uiState.isUploading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (uiState.isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.upload_pick_file_cta),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { cameraLauncher.launch(null) },
                        enabled = !uiState.isUploading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.upload_camera_cta),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.upload_formats_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!uiState.statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IndiaGreen600.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(uiState.statusMessage.orEmpty(), color = IndiaGreen600, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }

            if (!uiState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(uiState.errorMessage.orEmpty(), color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }

            if (uiState.isDocumentsLoading && uiState.retrievedDocuments.isEmpty() && uiState.uploadedDocuments.isEmpty()) {
                ShimmerCardSkeleton(lines = 3)
                ShimmerCardSkeleton(lines = 3)
            } else {
                BlurLoadingBox(isLoading = uiState.isUploading || uiState.isLoading) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (uiState.retrievedDocuments.isNotEmpty()) {
                            Text(
                                stringResource(R.string.digilocker_issued_docs_title, uiState.retrievedDocuments.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            uiState.retrievedDocuments.forEach { doc ->
                                DocumentRowCard(
                                    doc = doc,
                                    badgeText = stringResource(R.string.digilocker_verified_badge),
                                    badgeTone = BadgeTone.VERIFIED,
                                    onReplace = null,
                                    onDelete = { viewModel.deleteDocument(doc.id) }
                                )
                            }
                        }

                        if (uiState.uploadedDocuments.isNotEmpty()) {
                            Text(
                                stringResource(R.string.upload_list_title, uiState.uploadedDocuments.size),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            uiState.uploadedDocuments.forEach { doc ->
                                val (statusLabelRes, statusTone) = documentStatusBadge(doc.status, doc.source)
                                DocumentRowCard(
                                    doc = doc,
                                    badgeText = stringResource(statusLabelRes),
                                    badgeTone = statusTone,
                                    onReplace = {
                                        pendingReplaceDocId = doc.id
                                        filePickerLauncher.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
                                    },
                                    onDelete = { viewModel.deleteDocument(doc.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentRowCard(
    doc: UserDocumentDto,
    badgeText: String,
    badgeTone: BadgeTone,
    onReplace: (() -> Unit)?,
    onDelete: () -> Unit
) {
    LokMitraCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    val docTitleRes = documentTitleRes(doc.documentType)
                    Text(
                        text = if (docTitleRes != null) stringResource(docTitleRes) else doc.documentType.replace('_', ' ').uppercase(),
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        doc.originalFilename ?: doc.issuerName ?: stringResource(R.string.doc_issuer_digilocker),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusBadge(text = badgeText, tone = badgeTone)
        }
        val actionableErrors = doc.validationErrors.orEmpty().filter { msg ->
            msg.isNotBlank() && !msg.startsWith("Extracted via ", ignoreCase = true)
        }
        val needsAction = doc.status.equals("needs_correction", ignoreCase = true) ||
            doc.status.equals("rejected", ignoreCase = true)
        if (needsAction || actionableErrors.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = stringResource(R.string.doc_correction_title),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    actionableErrors.forEach { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                    Text(
                        text = stringResource(R.string.doc_correction_how_to),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }
        val displayFields = formatExtractedFieldsLocalized(doc.extractedData)
        if (displayFields.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    displayFields.forEach { (label, value) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.44f)
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(0.56f)
                            )
                        }
                    }
                    if (doc.source != "digilocker") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.upload_section_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onReplace != null) {
                TextButton(onClick = onReplace) {
                    Text(stringResource(R.string.upload_replace_cta))
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.upload_remove_cd),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private fun documentTitleRes(docType: String): Int? = when (docType.lowercase().trim()) {
    "aadhaar" -> R.string.doc_title_aadhaar
    "pan" -> R.string.doc_title_pan
    "driving_licence", "driving_license" -> R.string.doc_title_dl
    "income_certificate" -> R.string.doc_type_income
    "caste_certificate" -> R.string.doc_type_caste
    "domicile_certificate" -> R.string.doc_type_domicile
    "academic_marksheet" -> R.string.doc_type_marksheet
    "bank_proof" -> R.string.doc_type_bank
    "land_record" -> R.string.doc_type_land
    "ration_card" -> R.string.doc_type_ration
    else -> null
}

@Composable
private fun formatExtractedFieldsLocalized(raw: Map<String, kotlinx.serialization.json.JsonElement>?): List<Pair<String, String>> {
    if (raw.isNullOrEmpty()) return emptyList()
    val labels = linkedMapOf(
        "holder_name" to R.string.doc_field_holder_name,
        "father_name" to R.string.profile_field_father_name,
        "annual_family_income" to R.string.doc_field_annual_income,
        "academic_percentage" to R.string.doc_field_percentage,
        "total_marks" to R.string.doc_field_total_marks,
        "max_marks" to R.string.doc_field_max_marks,
        "exam_name" to R.string.doc_field_exam,
        "board_or_institution" to R.string.doc_field_board_school,
        "board_state" to R.string.doc_field_board_state,
        "result_status" to R.string.doc_field_result,
        "domicile_state" to R.string.doc_field_state_ut,
        "district" to R.string.doc_field_district,
        "category" to R.string.doc_field_category,
        "community" to R.string.doc_field_community,
        "certificate_number" to R.string.doc_field_certificate_no,
        "pan_number" to R.string.doc_field_pan_number,
        "dl_number" to R.string.doc_field_dl_number,
        "aadhaar_masked" to R.string.doc_field_aadhaar,
        "masked_aadhaar" to R.string.doc_field_aadhaar,
        "masked_account_number" to R.string.doc_field_account,
        "bank_name" to R.string.doc_field_bank,
        "ifsc_code" to R.string.doc_field_ifsc,
        "date_of_birth" to R.string.doc_field_dob,
        "dob" to R.string.doc_field_dob,
        "gender" to R.string.doc_field_gender,
        "issued_at" to R.string.doc_field_issued_on,
        "expiry_date" to R.string.doc_field_valid_upto
    )
    val ordered = mutableListOf<Pair<String, String>>()
    val handled = mutableSetOf<String>()
    labels.forEach { (key, labelRes) ->
        val value = raw[key]?.toString()?.trim('"')?.takeIf { it.isNotBlank() && it != "null" } ?: return@forEach
        handled.add(key)
        val formatted = when (key) {
            "annual_family_income" -> "₹$value"
            "academic_percentage" -> if (value.endsWith("%")) value else "$value%"
            "aadhaar_masked", "masked_aadhaar", "aadhaar", "aadhaar_number", "uid" -> maskIdValue(value, keepLast = 4, groupAadhaar = true)
            "pan_number", "pan", "certificate_number", "dl_number", "masked_account_number", "account_number" -> maskIdValue(value, keepLast = 4)
            else -> value
        }
        ordered.add(stringResource(labelRes) to formatted)
    }
    raw.entries.forEach { (key, jsonVal) ->
        if (key in handled) return@forEach
        val value = jsonVal.toString().trim('"').takeIf { it.isNotBlank() && it != "null" } ?: return@forEach
        val kl = key.lowercase()
        val display = if (kl.contains("aadhaar") || kl.contains("pan") || kl.contains("cert") || kl.contains("account") || kl.contains("dl_no") || kl.contains("license") || kl.contains("licence")) {
            maskIdValue(value, keepLast = 4, groupAadhaar = kl.contains("aadhaar"))
        } else {
            value
        }
        val pretty = key.replace('_', ' ').replaceFirstChar { it.uppercase() }
        ordered.add(pretty to display)
    }
    return ordered
}

internal fun maskIdValue(raw: String, keepLast: Int = 4, groupAadhaar: Boolean = false): String {
    val compact = raw.replace(" ", "").trim()
    if (compact.isEmpty()) return ""
    if (groupAadhaar) {
        val digits = compact.filter { it.isDigit() }
        return if (digits.length >= keepLast) "XXXX-XXXX-${digits.takeLast(keepLast)}" else "XXXX-XXXX-XXXX"
    }
    val alnum = compact.filter { it.isLetterOrDigit() }
    if (alnum.length <= keepLast) return "XXXX"
    return "XXXX-${alnum.takeLast(keepLast)}"
}

private fun readPickedDocument(context: Context, uri: Uri): Triple<String, String, ByteArray>? {
    return runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "document"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        Triple(name, mime, bytes)
    }.getOrNull()
}

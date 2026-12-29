package com.techfusion.lokmitra.feature.documents

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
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

private data class UploadDocTypeOption(
    val code: String,
    val labelRes: Int,
    val categoryRes: Int,
    val icon: ImageVector,
    val accent: Color
)

private val UPLOAD_DOC_OPTIONS = listOf(
    // Identity & KYC
    UploadDocTypeOption("aadhaar", R.string.doc_title_aadhaar, R.string.doc_cat_identity, Icons.Outlined.Badge, Color(0xFFFF9933)),
    UploadDocTypeOption("pan", R.string.doc_title_pan, R.string.doc_cat_identity, Icons.Outlined.Badge, Color(0xFFFF9933)),
    UploadDocTypeOption("driving_licence", R.string.doc_title_dl, R.string.doc_cat_identity, Icons.Outlined.Badge, Color(0xFFFF9933)),
    UploadDocTypeOption("voter_id", R.string.doc_type_voter_id, R.string.doc_cat_identity, Icons.Outlined.Badge, Color(0xFFFF9933)),
    UploadDocTypeOption("passport", R.string.doc_type_passport, R.string.doc_cat_identity, Icons.Outlined.Badge, Color(0xFFFF9933)),
    // Government Certificates
    UploadDocTypeOption("income_certificate", R.string.doc_type_income, R.string.doc_cat_certificates, Icons.Outlined.Verified, Color(0xFF22C55E)),
    UploadDocTypeOption("caste_certificate", R.string.doc_type_caste, R.string.doc_cat_certificates, Icons.Outlined.Verified, Color(0xFF22C55E)),
    UploadDocTypeOption("domicile_certificate", R.string.doc_type_domicile, R.string.doc_cat_certificates, Icons.Outlined.Verified, Color(0xFF22C55E)),
    UploadDocTypeOption("birth_certificate", R.string.doc_type_birth, R.string.doc_cat_certificates, Icons.Outlined.Verified, Color(0xFF22C55E)),
    UploadDocTypeOption("disability_certificate", R.string.doc_type_disability, R.string.doc_cat_certificates, Icons.Outlined.Verified, Color(0xFF22C55E)),
    UploadDocTypeOption("marriage_certificate", R.string.doc_type_marriage, R.string.doc_cat_certificates, Icons.Outlined.Verified, Color(0xFF22C55E)),
    // Education
    UploadDocTypeOption("academic_marksheet", R.string.doc_type_marksheet, R.string.doc_cat_education, Icons.Outlined.School, Color(0xFF60A5FA)),
    UploadDocTypeOption("enrollment_proof", R.string.doc_type_enrollment, R.string.doc_cat_education, Icons.Outlined.School, Color(0xFF60A5FA)),
    // Financial & Land
    UploadDocTypeOption("bank_proof", R.string.doc_type_bank, R.string.doc_cat_financial, Icons.Outlined.AccountBalance, Color(0xFFFB923C)),
    UploadDocTypeOption("land_record", R.string.doc_type_land, R.string.doc_cat_financial, Icons.Outlined.AccountBalance, Color(0xFFFB923C)),
    UploadDocTypeOption("ration_card", R.string.doc_type_ration, R.string.doc_cat_financial, Icons.Outlined.AccountBalance, Color(0xFFFB923C)),
    // Health & Welfare
    UploadDocTypeOption("health_card", R.string.doc_type_health_card, R.string.doc_cat_welfare, Icons.Outlined.HealthAndSafety, Color(0xFF34D399)),
    UploadDocTypeOption("bpl_card", R.string.doc_type_bpl, R.string.doc_cat_welfare, Icons.Outlined.HealthAndSafety, Color(0xFF34D399)),
    UploadDocTypeOption("other_document", R.string.doc_type_other, R.string.doc_cat_welfare, Icons.Outlined.Description, Color(0xFF94A3B8))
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

            // Manual Document Upload powered by Sarvam Vision / Document AI with Searchable Grouped Picker
            var showDocTypePicker by rememberSaveable { mutableStateOf(false) }
            val selectedDocOption = UPLOAD_DOC_OPTIONS.firstOrNull { it.code == uiState.selectedUploadDocType }
                ?: UPLOAD_DOC_OPTIONS.first()

            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFFF9933), Color(0xFF1D4ED8), Color(0xFF138808))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.UploadFile,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            stringResource(R.string.upload_section_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.upload_section_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                // Sleek Searchable Document Type Selector Row (replaces cramped horizontal chip bar)
                Surface(
                    onClick = { showDocTypePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(selectedDocOption.accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = selectedDocOption.icon,
                                contentDescription = null,
                                tint = selectedDocOption.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(selectedDocOption.labelRes),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${stringResource(selectedDocOption.categoryRes)} · ${stringResource(R.string.doc_picker_tap_change)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            pendingReplaceDocId = null
                            filePickerLauncher.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
                        },
                        enabled = !uiState.isUploading,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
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
                        modifier = Modifier.weight(1f).height(46.dp)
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

            if (showDocTypePicker) {
                val dlVerifiedTypes = remember(uiState.retrievedDocuments) {
                    uiState.retrievedDocuments
                        .filter { it.source.equals("digilocker", ignoreCase = true) }
                        .map {
                            val raw = it.documentType.lowercase().trim()
                            if (raw == "driving_license") "driving_licence" else raw
                        }
                        .toSet()
                }
                DocumentTypePickerSheet(
                    selectedCode = uiState.selectedUploadDocType,
                    digiLockerVerifiedTypes = dlVerifiedTypes,
                    onSelect = { code ->
                        viewModel.selectUploadDocType(code)
                        showDocTypePicker = false
                    },
                    onDismiss = { showDocTypePicker = false }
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
    val actionableErrors = doc.validationErrors.orEmpty().filter { msg ->
        msg.isNotBlank() && !msg.startsWith("Extracted via ", ignoreCase = true)
    }
    val needsAction = doc.status.equals("needs_correction", ignoreCase = true) ||
        doc.status.equals("rejected", ignoreCase = true)
    var expanded by rememberSaveable(doc.id) { mutableStateOf(needsAction) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "doc_expand_chevron"
    )
    val docOption = UPLOAD_DOC_OPTIONS.firstOrNull { it.code == doc.documentType.lowercase().trim() }

    LokMitraCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background((docOption?.accent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        docOption?.icon ?: Icons.Outlined.Description,
                        contentDescription = null,
                        tint = docOption?.accent ?: MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    val docTitleRes = documentTitleRes(doc.documentType)
                    Text(
                        text = if (docTitleRes != null) stringResource(docTitleRes) else doc.documentType.replace('_', ' ').uppercase(),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        doc.originalFilename ?: doc.issuerName ?: stringResource(R.string.doc_issuer_digilocker),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            StatusBadge(text = badgeText, tone = badgeTone)
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(20.dp)
                    .rotate(chevronRotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocumentTypePickerSheet(
    selectedCode: String,
    digiLockerVerifiedTypes: Set<String> = emptySet(),
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val allLabels = UPLOAD_DOC_OPTIONS.associate { it.code to stringResource(it.labelRes) }
    val filtered = remember(query, allLabels) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) UPLOAD_DOC_OPTIONS
        else UPLOAD_DOC_OPTIONS.filter { opt ->
            allLabels[opt.code].orEmpty().lowercase().contains(q) || opt.code.lowercase().contains(q)
        }
    }
    val grouped = remember(filtered) { filtered.groupBy { it.categoryRes } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E172B)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.doc_picker_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.doc_picker_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                grouped.forEach { (catRes, itemsInCat) ->
                    item(key = "cat_$catRes") {
                        Text(
                            text = stringResource(catRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFFF9933),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(itemsInCat, key = { it.code }) { opt ->
                        val isVerifiedDl = opt.code in digiLockerVerifiedTypes
                        val isSelected = !isVerifiedDl && opt.code == selectedCode
                        Surface(
                            onClick = { if (!isVerifiedDl) onSelect(opt.code) },
                            enabled = !isVerifiedDl,
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isVerifiedDl -> Color(0xFF138808).copy(alpha = 0.12f)
                                isSelected -> opt.accent.copy(alpha = 0.20f)
                                else -> Color.White.copy(alpha = 0.06f)
                            },
                            border = when {
                                isVerifiedDl -> BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.45f))
                                isSelected -> BorderStroke(1.4.dp, opt.accent)
                                else -> null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isVerifiedDl) Color(0xFF22C55E).copy(alpha = 0.18f)
                                            else opt.accent.copy(alpha = 0.18f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        if (isVerifiedDl) Icons.Outlined.VerifiedUser else opt.icon,
                                        contentDescription = null,
                                        tint = if (isVerifiedDl) Color(0xFF34D399) else opt.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(opt.labelRes),
                                    color = if (isVerifiedDl) Color.White.copy(alpha = 0.65f) else Color.White,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isVerifiedDl) {
                                    StatusBadge(
                                        text = stringResource(R.string.digilocker_verified_badge),
                                        tone = BadgeTone.VERIFIED
                                    )
                                } else if (isSelected) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = opt.accent, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.doc_picker_empty),
                            color = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun documentTitleRes(docType: String): Int? = when (docType.lowercase().trim()) {
    "aadhaar" -> R.string.doc_title_aadhaar
    "pan" -> R.string.doc_title_pan
    "driving_licence", "driving_license" -> R.string.doc_title_dl
    "voter_id" -> R.string.doc_type_voter_id
    "passport" -> R.string.doc_type_passport
    "income_certificate" -> R.string.doc_type_income
    "caste_certificate" -> R.string.doc_type_caste
    "domicile_certificate" -> R.string.doc_type_domicile
    "birth_certificate" -> R.string.doc_type_birth
    "disability_certificate" -> R.string.doc_type_disability
    "marriage_certificate" -> R.string.doc_type_marriage
    "academic_marksheet" -> R.string.doc_type_marksheet
    "enrollment_proof" -> R.string.doc_type_enrollment
    "bank_proof" -> R.string.doc_type_bank
    "land_record" -> R.string.doc_type_land
    "ration_card" -> R.string.doc_type_ration
    "health_card" -> R.string.doc_type_health_card
    "bpl_card" -> R.string.doc_type_bpl
    "other_document" -> R.string.doc_type_other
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
        if (key in handled || key == "photo_data_url" || key == "photo") return@forEach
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

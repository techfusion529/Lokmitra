package com.techfusion.lokmitra.feature.applications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.common.UiState
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.BlurLoadingBox
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.ShimmerCardSkeleton
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.data.remote.dto.BenefitApplicationDto
import com.techfusion.lokmitra.feature.discovery.DiscoverViewModel
import com.techfusion.lokmitra.feature.documents.DigiLockerViewModel
import com.techfusion.lokmitra.feature.documents.DocumentReadinessCard
import com.techfusion.lokmitra.feature.documents.EligibilityReportCard
import com.techfusion.lokmitra.feature.documents.EligibilitySchemeSelectorCard
import com.techfusion.lokmitra.feature.documents.SchemeChecklistCard

/**
 * Dedicated Applications & Eligibility Hub separated from the protected Docs Vault.
 * Citizens check scheme readiness, start/resume persisted applications (never duplicated),
 * track submitted reference numbers, and jump to Docs Vault to upload certificates.
 */
@Composable
fun ApplicationsHubRoute(
    onOpenDiscover: () -> Unit,
    onOpenDocuments: () -> Unit,
    viewModel: DigiLockerViewModel = hiltViewModel(),
    discoverViewModel: DiscoverViewModel = hiltViewModel(),
    applicationsViewModel: ApplicationsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val discoverState by discoverViewModel.uiState.collectAsStateWithLifecycle()
    val appsState by applicationsViewModel.uiState.collectAsStateWithLifecycle()

    val availableSchemes = (discoverState.catalogState as? UiState.Success)
        ?.data
        ?.schemes
        .orEmpty()
        .map { it.id to it.name }

    val activeLangCode = discoverState.selectedLanguage.code
    LaunchedEffect(activeLangCode) {
        applicationsViewModel.loadApplications(activeLangCode)
    }
    LaunchedEffect(availableSchemes, activeLangCode) {
        if (availableSchemes.isNotEmpty()) {
            val current = uiState.selectedAssessmentSchemeId
            if (current == null || availableSchemes.none { it.first == current }) {
                viewModel.selectAssessmentScheme(availableSchemes.first().first, activeLangCode)
            } else {
                viewModel.refreshSchemeAssessment(current, activeLangCode)
            }
        }
    }

    val selectedSchemeId = uiState.selectedAssessmentSchemeId
    val existingAppForSelected = appsState.applications.firstOrNull { it.schemeId == selectedSchemeId }

    AmbientGlassCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.apps_hub_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.apps_hub_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = {
                        discoverViewModel.refresh()
                        applicationsViewModel.loadApplications(activeLangCode)
                        viewModel.refreshSchemeAssessment(language = activeLangCode)
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.discover_refresh_cd),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Feedback banner
            val feedbackText = when (appsState.statusMessage) {
                "started" -> stringResource(R.string.apps_started_msg)
                "resumed" -> stringResource(R.string.apps_resumed_msg)
                "submitted" -> stringResource(R.string.apps_submitted_msg)
                "withdrawn" -> stringResource(R.string.apps_withdrawn_msg)
                else -> null
            }
            if (feedbackText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF138808).copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = feedbackText,
                        color = Color(0xFF34D399),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
            if (!appsState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFDC2626).copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = appsState.errorMessage.orEmpty(),
                        color = Color(0xFFF87171),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Persisted Saved / Tracked Applications List
            if (appsState.applications.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.apps_tracked_title, appsState.applications.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                appsState.applications.forEach { app ->
                    TrackedApplicationCard(
                        app = app,
                        enabled = !appsState.isMutating,
                        onOpen = { viewModel.selectAssessmentScheme(app.schemeId, activeLangCode) },
                        onMarkSubmitted = { applicationsViewModel.markSubmitted(app.id) },
                        onWithdraw = { applicationsViewModel.withdraw(app.id) },
                        onDelete = { applicationsViewModel.deleteDraft(app.id) }
                    )
                }
            }

            val isRefreshing = uiState.isAssessmentLoading || discoverState.catalogState is UiState.Loading
            if (availableSchemes.isNotEmpty()) {
                EligibilitySchemeSelectorCard(
                    schemes = availableSchemes,
                    selectedSchemeId = uiState.selectedAssessmentSchemeId,
                    onSelectScheme = { viewModel.selectAssessmentScheme(it, activeLangCode) }
                )
            } else if (isRefreshing) {
                ShimmerCardSkeleton(lines = 1)
            }

            if (selectedSchemeId != null) {
                Button(
                    onClick = { applicationsViewModel.startOrResume(selectedSchemeId) },
                    enabled = !appsState.isMutating,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (existingAppForSelected != null) Color(0xFF138808) else Color(0xFFFF9933),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(
                        imageVector = if (existingAppForSelected != null) Icons.Outlined.CheckCircle else Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (existingAppForSelected != null) R.string.apps_resume_cta
                            else R.string.apps_start_cta
                        ),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (uiState.readiness == null && uiState.checklist == null && uiState.eligibilityReport == null && isRefreshing) {
                ShimmerCardSkeleton(lines = 2)
                ShimmerCardSkeleton(lines = 4)
                ShimmerCardSkeleton(lines = 3)
            } else {
                BlurLoadingBox(
                    isLoading = isRefreshing,
                    label = stringResource(R.string.sarvam_translating_label)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        uiState.readiness?.let { DocumentReadinessCard(it) }

                        uiState.checklist?.let { checklist ->
                            SchemeChecklistCard(
                                checklist = checklist,
                                onSelectDocForUpload = {
                                    viewModel.selectUploadDocType(it)
                                    onOpenDocuments()
                                }
                            )
                        }

                        uiState.eligibilityReport?.let { EligibilityReportCard(it) }
                    }
                }
            }

            if (appsState.applications.isEmpty()) {
                LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.apps_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.apps_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onOpenDiscover,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.nav_discover),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenDocuments,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.nav_documents),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackedApplicationCard(
    app: BenefitApplicationDto,
    enabled: Boolean,
    onOpen: () -> Unit,
    onMarkSubmitted: () -> Unit,
    onWithdraw: () -> Unit,
    onDelete: () -> Unit
) {
    val (labelRes, tone) = when (app.status.lowercase()) {
        "submitted" -> R.string.apps_status_submitted to BadgeTone.VERIFIED
        "in_progress" -> R.string.apps_status_in_progress to BadgeTone.SAFFRON
        "withdrawn" -> R.string.apps_status_withdrawn to BadgeTone.DANGER
        else -> R.string.apps_status_draft to BadgeTone.PRIMARY
    }

    LokMitraCard(modifier = Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.schemeName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.elig_readiness_progress,
                        app.readiness.verifiedDocuments,
                        app.readiness.requiredDocuments
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                app.referenceNumber?.takeIf { it.isNotBlank() }?.let { ref ->
                    Text(
                        text = stringResource(R.string.apps_ref_number, ref),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF34D399),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            StatusBadge(text = stringResource(labelRes), tone = tone)
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (app.status == "draft" || app.status == "in_progress") {
                OutlinedButton(
                    onClick = onMarkSubmitted,
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(stringResource(R.string.apps_submit_cta), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (app.status == "submitted") {
                TextButton(onClick = onWithdraw, enabled = enabled) {
                    Text(stringResource(R.string.apps_withdraw_cta), color = Color(0xFFFBBF24))
                }
            }
            if (app.status == "draft" || app.status == "withdrawn") {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.apps_delete_cta),
                        tint = Color(0xFFF87171),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

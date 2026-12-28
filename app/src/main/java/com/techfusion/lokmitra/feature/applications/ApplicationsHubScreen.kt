package com.techfusion.lokmitra.feature.applications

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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.common.UiState
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.BlurLoadingBox
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.ShimmerCardSkeleton
import com.techfusion.lokmitra.feature.discovery.DiscoverViewModel
import com.techfusion.lokmitra.feature.documents.DigiLockerViewModel
import com.techfusion.lokmitra.feature.documents.DocumentReadinessCard
import com.techfusion.lokmitra.feature.documents.EligibilityReportCard
import com.techfusion.lokmitra.feature.documents.EligibilitySchemeSelectorCard
import com.techfusion.lokmitra.feature.documents.SchemeChecklistCard

/**
 * Dedicated Applications & Eligibility Hub separated from the protected Docs Vault.
 * Citizens check scheme readiness, required document checklists, and deterministic
 * eligibility assessments here while storing/managing files inside the Docs tab.
 */
@Composable
fun ApplicationsHubRoute(
    onOpenDiscover: () -> Unit,
    onOpenDocuments: () -> Unit,
    viewModel: DigiLockerViewModel = hiltViewModel(),
    discoverViewModel: DiscoverViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val discoverState by discoverViewModel.uiState.collectAsStateWithLifecycle()

    val availableSchemes = (discoverState.catalogState as? UiState.Success)
        ?.data
        ?.schemes
        .orEmpty()
        .map { it.id to it.name }

    val activeLangCode = discoverState.selectedLanguage.code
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

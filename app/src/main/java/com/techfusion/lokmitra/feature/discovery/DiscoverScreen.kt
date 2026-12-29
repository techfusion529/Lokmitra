package com.techfusion.lokmitra.feature.discovery

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.techfusion.lokmitra.R
import com.techfusion.lokmitra.core.common.AppLanguage
import com.techfusion.lokmitra.core.common.UiState
import com.techfusion.lokmitra.core.common.rememberSarvamScriptText
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.LokMitraErrorView
import com.techfusion.lokmitra.core.design.components.ShimmerScreenSkeleton
import com.techfusion.lokmitra.core.design.components.StateDistrictDropdownPair
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDataSource
import com.techfusion.lokmitra.feature.voice.DictateMicButton
import com.techfusion.lokmitra.domain.model.SchemeDetail

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoverRoute(
    onVerifyWithDigiLocker: (schemeId: String, schemeName: String) -> Unit = { _, _ -> },
    viewModel: DiscoverViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showLocationSheet by rememberSaveable { mutableStateOf(false) }
    val localizedDistrict = rememberSarvamScriptText(uiState.selectedDistrict, uiState.selectedLanguage)
    val localizedState = rememberSarvamScriptText(uiState.selectedState, uiState.selectedLanguage)

    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.discover_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.discover_subtitle_location, localizedDistrict, localizedState),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = viewModel::refresh) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.discover_refresh_cd))
                }
            }

            LokMitraCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.discover_location_banner, localizedDistrict, localizedState), fontWeight = FontWeight.SemiBold)
                        val sourceLabel = (uiState.catalogState as? UiState.Success)?.data?.dataSource
                        StatusBadge(
                            text = stringResource(
                                if (sourceLabel == SchemeDataSource.FASTAPI_BACKEND) R.string.discover_source_backend
                                else R.string.discover_source_curated
                            ),
                            tone = BadgeTone.VERIFIED
                        )
                    }
                    TextButton(onClick = { showLocationSheet = true }) { Text(stringResource(R.string.discover_change_location)) }
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::updateSearch,
                placeholder = { Text(stringResource(R.string.discover_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    DictateMicButton(
                        contextType = "search",
                        languageCode = uiState.selectedLanguage.bcp47Code,
                        onResult = { viewModel.updateSearch(it) }
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))

            val catalog = (uiState.catalogState as? UiState.Success)?.data
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = uiState.selectedJurisdiction == null,
                    onClick = { viewModel.selectJurisdiction(null) },
                    label = { Text(stringResource(R.string.discover_filter_all_count, (catalog?.centralCount ?: 0) + (catalog?.stateCount ?: 0))) }
                )
                FilterChip(
                    selected = uiState.selectedJurisdiction == JurisdictionType.CENTRAL,
                    onClick = { viewModel.selectJurisdiction(JurisdictionType.CENTRAL) },
                    label = { Text(stringResource(R.string.discover_filter_central_count, catalog?.centralCount ?: 0)) }
                )
                FilterChip(
                    selected = uiState.selectedJurisdiction == JurisdictionType.STATE,
                    onClick = { viewModel.selectJurisdiction(JurisdictionType.STATE) },
                    label = { Text(stringResource(R.string.discover_filter_state_count, catalog?.stateCount ?: 0)) }
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                item {
                    FilterChip(
                        selected = uiState.selectedCategory == null,
                        onClick = { viewModel.selectCategory(null) },
                        label = { Text(stringResource(R.string.home_filter_all)) }
                    )
                }
                items(SchemeCategory.entries) { cat ->
                    val labelRes = when (cat) {
                        SchemeCategory.AGRICULTURE -> R.string.home_filter_agriculture
                        SchemeCategory.HEALTHCARE -> R.string.home_filter_health
                        SchemeCategory.HOUSING -> R.string.discover_filter_housing
                        SchemeCategory.EDUCATION -> R.string.home_filter_education
                        SchemeCategory.WOMEN_AND_CHILD -> R.string.discover_filter_women
                        SchemeCategory.SOCIAL_SECURITY -> R.string.home_filter_social
                    }
                    FilterChip(
                        selected = uiState.selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(stringResource(labelRes)) }
                    )
                }
            }

            when (val state = uiState.catalogState) {
                is UiState.Loading -> ShimmerScreenSkeleton(cardCount = 4)
                is UiState.Error -> LokMitraErrorView(message = state.message, onRetry = viewModel::refresh)
                is UiState.Empty -> Text(stringResource(R.string.discover_empty_title))
                is UiState.Success -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 112.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.data.schemes, key = { it.id }) { scheme ->
                            LokMitraCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { viewModel.openSchemeDetail(scheme.id) }
                            ) {
                                StatusBadge(
                                    text = if (scheme.jurisdiction == JurisdictionType.STATE) {
                                        scheme.stateName ?: stringResource(R.string.home_jurisdiction_state)
                                    } else {
                                        stringResource(R.string.home_jurisdiction_central)
                                    },
                                    tone = if (scheme.jurisdiction == JurisdictionType.STATE) BadgeTone.SAFFRON else BadgeTone.PRIMARY
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(scheme.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(scheme.department, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(4.dp))
                                Text(scheme.benefitSummary, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    scheme.eligibilitySummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLocationSheet) {
        var st by rememberSaveable { mutableStateOf(uiState.selectedState) }
        var dt by rememberSaveable { mutableStateOf(uiState.selectedDistrict) }
        ModalBottomSheet(
            onDismissRequest = { showLocationSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(stringResource(R.string.discover_change_location_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                StateDistrictDropdownPair(
                    selectedState = st,
                    selectedDistrict = dt,
                    onStateSelected = { st = it },
                    onDistrictSelected = { dt = it }
                )
                Button(
                    onClick = {
                        viewModel.selectLocation(st, dt)
                        showLocationSheet = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text(stringResource(R.string.discover_apply_location)) }
            }
        }
    }

    val detail = uiState.activeDetail
    if (detail != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissDetail,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            SchemeDetailSheet(
                detail = detail,
                language = uiState.selectedLanguage,
                onVerifyWithDigiLocker = {
                    viewModel.dismissDetail()
                    onVerifyWithDigiLocker(detail.id, detail.name)
                },
                onOpenOfficial = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                }
            )
        }
    }
}

@Composable
private fun SchemeDetailSheet(
    detail: SchemeDetail,
    language: AppLanguage,
    onVerifyWithDigiLocker: () -> Unit,
    onOpenOfficial: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatusBadge(text = stringResource(R.string.discover_official_badge, detail.freshnessStatus), tone = BadgeTone.VERIFIED)
        Text(detail.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(detail.department, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        Text(detail.description, style = MaterialTheme.typography.bodyMedium)
        SchemeExplainerCard(schemeId = detail.id, language = language)
        Text(stringResource(R.string.discover_conditions_label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        detail.eligibilityConditions.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        Text(stringResource(R.string.discover_required_docs_label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        detail.requiredDocuments.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        detail.lastVerifiedDate?.let {
            Text(stringResource(R.string.discover_last_verified, it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(
            onClick = onVerifyWithDigiLocker,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(stringResource(R.string.discover_verify_digilocker))
        }
        detail.officialSourceUrl?.takeIf { it.isNotBlank() }?.let { url ->
            Button(
                onClick = { onOpenOfficial(url) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.discover_open_portal))
            }
        }
    }
}

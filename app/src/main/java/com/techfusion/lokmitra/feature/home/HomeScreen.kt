package com.techfusion.lokmitra.feature.home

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.techfusion.lokmitra.core.common.rememberSarvamScriptText
import com.techfusion.lokmitra.core.design.components.AmbientGlassCanvas
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.LanguageSelectorPill
import com.techfusion.lokmitra.core.design.components.LokMitraBannerLogoImage
import com.techfusion.lokmitra.core.design.components.LokMitraCard
import com.techfusion.lokmitra.core.design.components.LokMitraErrorView
import com.techfusion.lokmitra.core.design.components.LokMitraLoadingView
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDataSource
import com.techfusion.lokmitra.domain.model.SchemeSummary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeRoute(
    onOpenDiscover: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        when (val dash = uiState.dashboardState) {
            is UiState.Loading -> LokMitraLoadingView(modifier = Modifier.fillMaxSize())
            is UiState.Error -> LokMitraErrorView(
                message = dash.message,
                onRetry = viewModel::refresh,
                modifier = Modifier.fillMaxSize()
            )
            is UiState.Empty -> LokMitraErrorView(
                message = stringResource(R.string.discover_empty_title),
                onRetry = viewModel::refresh,
                modifier = Modifier.fillMaxSize()
            )
            is UiState.Success -> {
                val data = dash.data
                val localizedName = rememberSarvamScriptText(data.citizen.displayName, uiState.selectedLanguage)
                val localizedLoc = rememberSarvamScriptText("${data.citizen.district}, ${data.citizen.state}", uiState.selectedLanguage)
                val filteredSchemes = data.discoverSchemes.filter {
                    uiState.selectedCategory == null || it.category == uiState.selectedCategory
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LokMitraBannerLogoImage(modifier = Modifier.height(34.dp))
                            LanguageSelectorPill(
                                selectedLanguage = uiState.selectedLanguage,
                                onLanguageSelected = viewModel::selectLanguage
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Namaste, $localizedName",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = localizedLoc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusBadge(
                                text = if (data.dataSource == SchemeDataSource.FASTAPI_BACKEND) "Live Catalog" else "Curated Offline",
                                tone = if (data.dataSource == SchemeDataSource.FASTAPI_BACKEND) BadgeTone.VERIFIED else BadgeTone.PRIMARY
                            )
                        }
                    }

                    item(key = "discover_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.discover_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = onOpenDiscover) {
                                Text("See all →")
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.selectedCategory == null,
                                onClick = { viewModel.selectCategory(null) },
                                label = { Text("All") }
                            )
                            listOf(
                                SchemeCategory.AGRICULTURE to "Agriculture",
                                SchemeCategory.HEALTHCARE to "Healthcare",
                                SchemeCategory.EDUCATION to "Education",
                                SchemeCategory.HOUSING to "Housing"
                            ).forEach { (cat, label) ->
                                FilterChip(
                                    selected = uiState.selectedCategory == cat,
                                    onClick = { viewModel.selectCategory(cat) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    item(key = "carousel") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(filteredSchemes.take(6), key = { it.id }) { scheme ->
                                HomeSchemeCard(
                                    scheme = scheme,
                                    isBookmarked = scheme.id in uiState.bookmarkedSchemeIds,
                                    onToggleBookmark = { viewModel.toggleBookmark(scheme.id) },
                                    onClick = onOpenDiscover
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
private fun HomeSchemeCard(
    scheme: SchemeSummary,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onClick: () -> Unit
) {
    LokMitraCard(
        modifier = Modifier.width(268.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusBadge(
                text = if (scheme.jurisdiction == JurisdictionType.STATE) scheme.stateName ?: "State Govt" else "Central Govt",
                tone = if (scheme.jurisdiction == JurisdictionType.STATE) BadgeTone.SAFFRON else BadgeTone.PRIMARY
            )
            IconButton(onClick = onToggleBookmark) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = "Bookmark"
                )
            }
        }
        Text(
            text = scheme.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = scheme.department,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = scheme.benefitSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

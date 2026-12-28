package com.techfusion.lokmitra.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.techfusion.lokmitra.core.design.components.ShimmerScreenSkeleton
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDataSource
import com.techfusion.lokmitra.domain.model.SchemeSummary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeRoute(
    onOpenDiscover: () -> Unit,
    onOpenVoice: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AmbientGlassCanvas(modifier = Modifier.fillMaxSize()) {
        when (val dash = uiState.dashboardState) {
            is UiState.Loading -> ShimmerScreenSkeleton(cardCount = 4)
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
                        val greetingPrefix = when (java.time.LocalTime.now().hour) {
                            in 4..11 -> stringResource(R.string.home_greeting_morning)
                            in 12..16 -> stringResource(R.string.home_greeting_afternoon)
                            else -> stringResource(R.string.home_greeting_evening)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.home_greeting_named, greetingPrefix, localizedName),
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
                                text = stringResource(
                                    if (data.dataSource == SchemeDataSource.FASTAPI_BACKEND) R.string.home_source_live
                                    else R.string.home_source_offline
                                ),
                                tone = if (data.dataSource == SchemeDataSource.FASTAPI_BACKEND) BadgeTone.VERIFIED else BadgeTone.PRIMARY
                            )
                        }
                    }

                    item(key = "voice_hero") {
                        LokMitraCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onOpenVoice
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFFB923C))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Saarthi · AI Guide & Live Call",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "A2UI rich chat with KPIs, tables & portals — or hands-free Live Call with interruptions.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "saaras:v4 · sarvam-prism · 105B · bulbul:v3",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(
                                    onClick = onOpenVoice,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Talk to Saarthi")
                                }
                            }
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
                                Text("${stringResource(R.string.home_see_all)} →")
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.selectedCategory == null,
                                onClick = { viewModel.selectCategory(null) },
                                label = { Text(stringResource(R.string.home_filter_all)) }
                            )
                            listOf(
                                SchemeCategory.AGRICULTURE to R.string.home_filter_agriculture,
                                SchemeCategory.HEALTHCARE to R.string.home_filter_health,
                                SchemeCategory.EDUCATION to R.string.home_filter_education,
                                SchemeCategory.HOUSING to R.string.discover_filter_housing
                            ).forEach { (cat, labelRes) ->
                                FilterChip(
                                    selected = uiState.selectedCategory == cat,
                                    onClick = { viewModel.selectCategory(cat) },
                                    label = { Text(stringResource(labelRes)) }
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
                text = if (scheme.jurisdiction == JurisdictionType.STATE) {
                    scheme.stateName ?: stringResource(R.string.home_jurisdiction_state)
                } else {
                    stringResource(R.string.home_jurisdiction_central)
                },
                tone = if (scheme.jurisdiction == JurisdictionType.STATE) BadgeTone.SAFFRON else BadgeTone.PRIMARY
            )
            IconButton(onClick = onToggleBookmark) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.home_bookmark_cd)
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

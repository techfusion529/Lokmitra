package com.techfusion.lokmitra.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val SAARTHI_QUICK_PROMPTS = listOf(
    "PM-KISAN status" to "Check my PM-KISAN eligibility",
    "Health cover ₹5L" to "Ayushman Bharat (PM-JAY) details",
    "Student grants" to "Show education scholarships for me"
)

private fun formatCitizenGreetingName(raw: String): String {
    val clean = raw.trim()
    if (clean.isEmpty()) return "Citizen"
    val beforeAt = clean.substringBefore('@')
    if (clean.contains(' ') && beforeAt == clean) return clean
    val stripped = beforeAt
        .replace(Regex("[._-]+"), " ")
        .replace(Regex("\\d+$"), "")
        .trim()
    if (stripped.isEmpty()) return beforeAt
    return stripped.split(Regex("\\s+")).joinToString(" ") { part ->
        part.lowercase().replaceFirstChar { it.uppercase() }
    }
}

@Composable
fun HomeRoute(
    onOpenDiscover: () -> Unit,
    onOpenDocs: () -> Unit = {},
    onOpenApps: () -> Unit = {},
    onOpenVoice: (mode: String, prompt: String?) -> Unit = { _, _ -> },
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
                val friendlyName = formatCitizenGreetingName(data.citizen.displayName)
                val localizedName = rememberSarvamScriptText(friendlyName, uiState.selectedLanguage)
                val localizedLoc = rememberSarvamScriptText(
                    "${data.citizen.district}, ${data.citizen.state}",
                    uiState.selectedLanguage
                )
                val filteredSchemes = data.discoverSchemes.filter {
                    uiState.selectedCategory == null || it.category == uiState.selectedCategory
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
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
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.home_greeting_named, greetingPrefix, localizedName),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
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

                    // Elevated Gemini-inspired Saarthi Hero Card
                    item(key = "saarthi_hero") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                            border = BorderStroke(
                                1.dp,
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF60A5FA).copy(alpha = 0.55f),
                                        Color(0xFF8B5CF6).copy(alpha = 0.45f),
                                        Color(0xFFFB923C).copy(alpha = 0.45f)
                                    )
                                )
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFF3B82F6).copy(alpha = 0.16f),
                                                Color(0xFF8B5CF6).copy(alpha = 0.08f),
                                                Color.Transparent
                                            ),
                                            radius = 650f
                                        )
                                    )
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFFB923C))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Saarthi",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFF60A5FA).copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "AI Guide",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color(0xFF93C5FD),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Ask schemes in 23 languages or talk hands-free",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Dual CTA Row: Ask Saarthi (Chat) | Live Call
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onOpenVoice("chat", null) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF60A5FA),
                                            contentColor = Color(0xFF060C1A)
                                        )
                                    ) {
                                        Icon(
                                            Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Ask Saarthi",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onOpenVoice("call", null) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, Color(0xFFFB923C).copy(alpha = 0.65f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = Color(0xFFFB923C)
                                        )
                                    ) {
                                        Icon(
                                            Icons.Outlined.GraphicEq,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Live Call",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                // Interactive Quick Prompt Chips
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(end = 2.dp)
                                ) {
                                    items(SAARTHI_QUICK_PROMPTS) { (label, prompt) ->
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                                            border = BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                            ),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onOpenVoice("chat", prompt) }
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3 Interactive Quick-Shortcut Tiles
                    item(key = "quick_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HomeShortcutTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Explore,
                                accent = Color(0xFF60A5FA),
                                title = stringResource(R.string.nav_discover),
                                subtitle = "${data.discoverSchemes.size} schemes",
                                onClick = onOpenDiscover
                            )
                            HomeShortcutTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Description,
                                accent = Color(0xFF34D399),
                                title = "Docs Vault",
                                subtitle = "Protected",
                                onClick = onOpenDocs
                            )
                            HomeShortcutTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.FolderOpen,
                                accent = Color(0xFFFB923C),
                                title = stringResource(R.string.nav_applications),
                                subtitle = "Eligibility",
                                onClick = onOpenApps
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
                                Text("${stringResource(R.string.home_see_all)} →")
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        // Single-row horizontally scrollable category chips (never wraps Housing awkwardly)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "all") {
                                FilterChip(
                                    selected = uiState.selectedCategory == null,
                                    onClick = { viewModel.selectCategory(null) },
                                    label = { Text(stringResource(R.string.home_filter_all), maxLines = 1) }
                                )
                            }
                            items(
                                listOf(
                                    SchemeCategory.AGRICULTURE to R.string.home_filter_agriculture,
                                    SchemeCategory.HEALTHCARE to R.string.home_filter_health,
                                    SchemeCategory.EDUCATION to R.string.home_filter_education,
                                    SchemeCategory.HOUSING to R.string.discover_filter_housing
                                ),
                                key = { it.first.name }
                            ) { (cat, labelRes) ->
                                FilterChip(
                                    selected = uiState.selectedCategory == cat,
                                    onClick = { viewModel.selectCategory(cat) },
                                    label = { Text(stringResource(labelRes), maxLines = 1) }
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
private fun HomeShortcutTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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

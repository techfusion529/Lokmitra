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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
    "Find my schemes" to "Help me discover government schemes based on my profile and needs",
    "Student grants" to "I am a student looking for education scholarships or support",
    "Health cover" to "Tell me about health insurance schemes for my family"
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
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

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
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Prominent LokMitra Brand Header
                    item(key = "header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LokMitraBannerLogoImage(
                                bannerHeight = 46.dp,
                                contentAlignment = Alignment.CenterStart
                            )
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
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.home_greeting_named, greetingPrefix, localizedName),
                            style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = (-0.3).sp),
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(5.dp))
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

                    // Modern Glassmorphic Saarthi Hero Card
                    item(key = "saarthi_hero") {
                        val heroShape = RoundedCornerShape(28.dp)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = if (isDark) 16.dp else 8.dp,
                                    shape = heroShape,
                                    ambientColor = Color(0xFF3B82F6).copy(alpha = 0.25f),
                                    spotColor = Color(0xFF8B5CF6).copy(alpha = 0.28f)
                                ),
                            shape = heroShape,
                            color = if (isDark) Color(0xFF0E1B36).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.92f),
                            border = BorderStroke(
                                1.2.dp,
                                Brush.linearGradient(
                                    listOf(
                                        Color(0xFF60A5FA).copy(alpha = 0.65f),
                                        Color(0xFFA78BFA).copy(alpha = 0.50f),
                                        Color(0xFFFB923C).copy(alpha = 0.55f)
                                    )
                                )
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                Color(0xFF3B82F6).copy(alpha = if (isDark) 0.18f else 0.08f),
                                                Color(0xFF8B5CF6).copy(alpha = if (isDark) 0.10f else 0.04f),
                                                Color(0xFFFB923C).copy(alpha = if (isDark) 0.10f else 0.05f)
                                            )
                                        )
                                    )
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .background(
                                                Brush.radialGradient(
                                                    listOf(Color(0xFF8B5CF6).copy(alpha = 0.35f), Color.Transparent)
                                                ),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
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
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Saarthi",
                                                style = MaterialTheme.typography.titleLarge.copy(letterSpacing = (-0.2).sp),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFF34D399).copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = "LIVE · 23 LANGS",
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.4.sp,
                                                    color = Color(0xFF34D399),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Tell me what you need — I’ll match schemes for you.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Vibrant Gradient Dual Pill CTAs
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .shadow(
                                                elevation = 10.dp,
                                                shape = CircleShape,
                                                ambientColor = Color(0xFF4F46E5).copy(alpha = 0.45f),
                                                spotColor = Color(0xFF7C3AED).copy(alpha = 0.45f)
                                            )
                                            .clip(CircleShape)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF2563EB), Color(0xFF4F46E5), Color(0xFF7C3AED))
                                                )
                                            )
                                            .clickable { onOpenVoice("chat", null) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Text(
                                                "Ask Saarthi",
                                                color = Color.White,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .shadow(
                                                elevation = 10.dp,
                                                shape = CircleShape,
                                                ambientColor = Color(0xFFF97316).copy(alpha = 0.45f),
                                                spotColor = Color(0xFFEA580C).copy(alpha = 0.45f)
                                            )
                                            .clip(CircleShape)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFFF97316), Color(0xFFFB7185), Color(0xFFEA580C))
                                                )
                                            )
                                            .clickable { onOpenVoice("call", null) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.GraphicEq,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                "Live Call",
                                                color = Color.White,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                // Soft-tinted starter pills
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(end = 2.dp)
                                ) {
                                    items(SAARTHI_QUICK_PROMPTS) { (label, prompt) ->
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFF1F5F9),
                                            border = BorderStroke(1.dp, if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFE2E8F0)),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onOpenVoice("chat", prompt) }
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3 Modern Interactive Quick-Shortcut Tiles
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
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = onOpenDiscover) {
                                Text("${stringResource(R.string.home_see_all)} →")
                            }
                        }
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
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (isDark) Color(0xFF0E1A33).copy(alpha = 0.70f) else Color.White.copy(alpha = 0.88f),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(accent.copy(alpha = 0.35f), Color.White.copy(alpha = if (isDark) 0.08f else 0.4f)))
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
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
            color = MaterialTheme.colorScheme.onSurface,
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

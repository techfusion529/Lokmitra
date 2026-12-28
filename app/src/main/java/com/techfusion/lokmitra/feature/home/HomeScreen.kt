package com.techfusion.lokmitra.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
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
import com.techfusion.lokmitra.core.design.components.glassdropSurface
import com.techfusion.lokmitra.domain.model.JurisdictionType
import com.techfusion.lokmitra.domain.model.SchemeCategory
import com.techfusion.lokmitra.domain.model.SchemeDataSource
import com.techfusion.lokmitra.domain.model.SchemeSummary

private val SAARTHI_QUICK_PROMPTS = listOf(
    R.string.saarthi_chip_find_schemes to R.string.saarthi_starter_1,
    R.string.saarthi_chip_student_grants to R.string.saarthi_starter_2,
    R.string.saarthi_chip_health_cover to R.string.saarthi_starter_3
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

                    // Modern Liquid Glassdrop Saarthi Hero Card
                    item(key = "saarthi_hero") {
                        val heroShape = RoundedCornerShape(28.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = if (isDark) 20.dp else 10.dp,
                                    shape = heroShape,
                                    ambientColor = Color(0xFFFF9933).copy(alpha = 0.24f),
                                    spotColor = Color(0xFF138808).copy(alpha = 0.26f)
                                )
                                .glassdropSurface(
                                    shape = heroShape,
                                    isDark = isDark,
                                    accentRim = Color(0xFFFF9933),
                                    cornerRadiusDp = 28.dp,
                                    borderWidth = 1.2.dp
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.saarthi_avatar),
                                        contentDescription = "Saarthi",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.saarthi_name),
                                                style = MaterialTheme.typography.titleLarge.copy(letterSpacing = (-0.2).sp),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFF34D399).copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.saarthi_live_langs_badge),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.4.sp,
                                                    color = Color(0xFF34D399),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = stringResource(R.string.saarthi_hero_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Indian Tricolor Gradient Dual Pill CTAs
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
                                                ambientColor = Color(0xFFFF9933).copy(alpha = 0.38f),
                                                spotColor = Color(0xFFEA580C).copy(alpha = 0.42f)
                                            )
                                            .clip(CircleShape)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFFEA580C), Color(0xFFFF9933))
                                                )
                                            )
                                            .clickable { onOpenVoice("chat", null) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                stringResource(R.string.saarthi_ask_cta),
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
                                                ambientColor = Color(0xFF138808).copy(alpha = 0.38f),
                                                spotColor = Color(0xFF16A34A).copy(alpha = 0.42f)
                                            )
                                            .clip(CircleShape)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF138808), Color(0xFF22C55E))
                                                )
                                            )
                                            .clickable { onOpenVoice("call", null) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.GraphicEq,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Text(
                                                stringResource(R.string.saarthi_live_call_cta),
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                // Soft-tinted starter pills
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(end = 2.dp)
                                ) {
                                    items(SAARTHI_QUICK_PROMPTS) { (labelRes, promptRes) ->
                                        val promptText = stringResource(promptRes)
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFF1F5F9),
                                            border = BorderStroke(1.dp, if (isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFE2E8F0)),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onOpenVoice("chat", promptText) }
                                        ) {
                                            Text(
                                                text = stringResource(labelRes),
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
                                subtitle = stringResource(R.string.home_shortcut_schemes_count, data.discoverSchemes.size),
                                onClick = onOpenDiscover
                            )
                            HomeShortcutTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.Description,
                                accent = Color(0xFF34D399),
                                title = stringResource(R.string.home_shortcut_docs_vault),
                                subtitle = stringResource(R.string.home_shortcut_protected),
                                onClick = onOpenDocs
                            )
                            HomeShortcutTile(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Outlined.FolderOpen,
                                accent = Color(0xFFFB923C),
                                title = stringResource(R.string.nav_applications),
                                subtitle = stringResource(R.string.home_shortcut_eligibility),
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
                        Spacer(Modifier.height(6.dp))
                        // Modern tricolor pill category selector
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val categories = listOf(
                                null to R.string.home_filter_all,
                                SchemeCategory.AGRICULTURE to R.string.home_filter_agriculture,
                                SchemeCategory.HEALTHCARE to R.string.home_filter_health,
                                SchemeCategory.EDUCATION to R.string.home_filter_education,
                                SchemeCategory.HOUSING to R.string.discover_filter_housing
                            )
                            items(categories, key = { it.first?.name ?: "ALL" }) { (cat, labelRes) ->
                                val selected = uiState.selectedCategory == cat
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .then(
                                            if (selected) {
                                                Modifier.background(
                                                    Brush.horizontalGradient(
                                                        listOf(Color(0xFFEA580C), Color(0xFFFF9933))
                                                    )
                                                )
                                            } else {
                                                Modifier.glassdropSurface(
                                                    shape = CircleShape,
                                                    isDark = isDark,
                                                    cornerRadiusDp = 999.dp
                                                )
                                            }
                                        )
                                        .clickable { viewModel.selectCategory(cat) }
                                        .padding(horizontal = 16.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    item(key = "carousel") {
                        if (filteredSchemes.isEmpty()) {
                            val emptyShape = RoundedCornerShape(24.dp)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .glassdropSurface(
                                        shape = emptyShape,
                                        isDark = isDark,
                                        accentRim = Color(0xFFFF9933),
                                        cornerRadiusDp = 24.dp
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 26.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF9933).copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Explore,
                                            contentDescription = null,
                                            tint = Color(0xFFFF9933),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.home_empty_category_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.home_empty_category_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Surface(
                                            onClick = { viewModel.selectCategory(null) },
                                            shape = CircleShape,
                                            color = Color(0xFFFF9933),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_empty_show_all),
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                                maxLines = 1
                                            )
                                        }
                                        Surface(
                                            onClick = { onOpenVoice("chat", null) },
                                            shape = CircleShape,
                                            color = Color(0xFF138808).copy(alpha = 0.22f),
                                            border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.55f))
                                        ) {
                                            Text(
                                                text = stringResource(R.string.saarthi_ask_cta),
                                                color = Color(0xFF34D399),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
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
    val tileShape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .glassdropSurface(
                shape = tileShape,
                isDark = isDark,
                accentRim = accent,
                cornerRadiusDp = 22.dp
            )
            .clickable(onClick = onClick)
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

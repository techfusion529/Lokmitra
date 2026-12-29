package com.techfusion.lokmitra.feature.voice

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Agriculture
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.techfusion.lokmitra.data.remote.dto.A2UISurfaceDto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Gemini-inspired airy A2UI renderer — minimal boxes, soft tonal pills, hairline tables,
 * and crisp portal chips directly on the ambient canvas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun A2UISurfaceRenderer(
    surface: A2UISurfaceDto,
    onSuggestionClick: (String) -> Unit
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    if (surface.components.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        surface.components.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            when (obj["type"]?.jsonPrimitive?.content.orEmpty()) {
                "image" -> A2UICleanBanner(obj)
                "kpi_row" -> A2UIMetricStrip(obj["items"]?.jsonArray ?: JsonArray(emptyList()))
                "table" -> A2UIHairlineTable(obj)
                "links" -> A2UIPortalChips(obj) { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                }
                "suggestions" -> {
                    val items = obj["items"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
                    if (items.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items.forEach { label ->
                                Surface(
                                    onClick = { onSuggestionClick(label) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD8EB))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDark) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurface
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
}

@Composable
private fun A2UICleanBanner(obj: JsonObject) {
    val imageKey = obj["image_key"]?.jsonPrimitive?.content.orEmpty()
    val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
    val subtitle = obj["subtitle"]?.jsonPrimitive?.content.orEmpty()
    val (colors, icon) = when (imageKey) {
        "agriculture" -> listOf(Color(0xFF0D3B2A), Color(0xFF0B1429)) to Icons.Outlined.Agriculture
        "healthcare" -> listOf(Color(0xFF0C2D57), Color(0xFF0B1429)) to Icons.Outlined.HealthAndSafety
        "education" -> listOf(Color(0xFF1E1B4B), Color(0xFF0B1429)) to Icons.Outlined.School
        else -> listOf(Color(0xFF431407), Color(0xFF0B1429)) to Icons.Outlined.Shield
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.horizontalGradient(colors), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(28.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun A2UIMetricStrip(items: JsonArray) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val label = obj["label"]?.jsonPrimitive?.content.orEmpty()
            val value = obj["value"]?.jsonPrimitive?.content.orEmpty()
            val tone = obj["tone"]?.jsonPrimitive?.content.orEmpty()
            val accent = when (tone) {
                "verified" -> if (isDark) Color(0xFF34D399) else Color(0xFF138808)
                "saffron" -> if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C)
                "danger" -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                "primary" -> if (isDark) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
                else -> if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155)
            }
            Column(
                modifier = Modifier
                    .background(
                        if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFEAF1FB),
                        RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 11.dp, vertical = 7.dp)
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDark) Color.White.copy(alpha = 0.56f) else Color(0xFF64748B)
                )
                Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
            }
        }
    }
}

@Composable
private fun A2UIHairlineTable(obj: JsonObject) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val onBg = MaterialTheme.colorScheme.onSurface
    val onBgMuted = MaterialTheme.colorScheme.onSurfaceVariant
    val dividerStrong = if (isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFCBD8EB)
    val dividerSoft = if (isDark) Color.White.copy(alpha = 0.06f) else Color(0xFFE2E8F0)
    val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
    val cols = obj["columns"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
    val rows = obj["rows"]?.jsonArray?.map { row -> row.jsonArray.map { it.jsonPrimitive.content } } ?: emptyList()
    if (rows.isEmpty()) return

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = onBg.copy(alpha = 0.9f))
        if (cols.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)) {
                cols.forEachIndexed { idx, col ->
                    Text(
                        col,
                        style = MaterialTheme.typography.labelSmall,
                        color = onBgMuted,
                        modifier = Modifier.weight(if (idx == 0) 1.5f else 1f)
                    )
                }
            }
        }
        HorizontalDivider(color = dividerStrong)
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEachIndexed { idx, cell ->
                    Text(
                        cell,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (idx == 0) onBg else onBgMuted,
                        modifier = Modifier.weight(if (idx == 0) 1.5f else 1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider(color = dividerSoft)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun A2UIPortalChips(obj: JsonObject, onOpenUrl: (String) -> Unit) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val items = obj["items"]?.jsonArray ?: return
    if (items.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { el ->
            val link = el.jsonObject
            val label = link["label"]?.jsonPrimitive?.content.orEmpty()
            val url = link["url"]?.jsonPrimitive?.content.orEmpty()
            if (url.isBlank()) return@forEach
            Surface(
                onClick = { onOpenUrl(url) },
                shape = RoundedCornerShape(999.dp),
                color = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.14f) else Color(0xFFDBEAFE)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDark) Color(0xFFBFDBFE) else Color(0xFF163268),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = "Open",
                        tint = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

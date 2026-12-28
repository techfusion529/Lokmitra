package com.techfusion.lokmitra.feature.voice

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.techfusion.lokmitra.core.design.components.BadgeTone
import com.techfusion.lokmitra.core.design.components.StatusBadge
import com.techfusion.lokmitra.data.remote.dto.A2UISurfaceDto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun A2UISurfaceRenderer(
    surface: A2UISurfaceDto,
    onSuggestionClick: (String) -> Unit
) {
    val context = LocalContext.current
    if (surface.components.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        surface.components.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            when (obj["type"]?.jsonPrimitive?.content.orEmpty()) {
                "image" -> A2UIImageCard(obj)
                "kpi_row" -> A2UIKpiRow(obj["items"]?.jsonArray ?: JsonArray(emptyList()))
                "table" -> A2UITableCard(obj)
                "links" -> A2UILinksSection(obj) { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                }
                "suggestions" -> {
                    val items = obj["items"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
                    if (items.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items.forEach { label ->
                                Surface(
                                    onClick = { onSuggestionClick(label) },
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color(0xFFFB923C),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Text(
            text = "Rendered via ${surface.version} · ${surface.agentName}",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun A2UIImageCard(obj: JsonObject) {
    val imageKey = obj["image_key"]?.jsonPrimitive?.content.orEmpty()
    val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
    val subtitle = obj["subtitle"]?.jsonPrimitive?.content.orEmpty()
    val badge = obj["badge"]?.jsonPrimitive?.content.orEmpty()
    val summary = obj["summary"]?.jsonPrimitive?.content.orEmpty()

    val (colors, icon) = when (imageKey) {
        "agriculture" -> listOf(Color(0xFF0D3B2A), Color(0xFF166534)) to Icons.Outlined.Agriculture
        "healthcare" -> listOf(Color(0xFF0C2D57), Color(0xFF155E75)) to Icons.Outlined.HealthAndSafety
        "education" -> listOf(Color(0xFF1E1B4B), Color(0xFF1D4ED8)) to Icons.Outlined.School
        else -> listOf(Color(0xFF431407), Color(0xFF1E3566)) to Icons.Outlined.Shield
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0B1429),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(colors))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (badge.isNotBlank()) StatusBadge(text = badge, tone = BadgeTone.SAFFRON)
                }
            }
            if (summary.isNotBlank()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun A2UIKpiRow(items: JsonArray) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val label = obj["label"]?.jsonPrimitive?.content.orEmpty()
            val value = obj["value"]?.jsonPrimitive?.content.orEmpty()
            val tone = obj["tone"]?.jsonPrimitive?.content.orEmpty()
            val (bg, fg) = when (tone) {
                "verified" -> Color(0xFF0D3B2A) to Color(0xFF34D399)
                "saffron" -> Color(0xFF43230C) to Color(0xFFFB923C)
                "danger" -> Color(0xFF42181E) to Color(0xFFF87171)
                "primary" -> Color(0xFF1E3566) to Color(0xFF93C5FD)
                else -> Color(0xFF101D38) to Color(0xFFCBD5E1)
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = bg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                    Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = fg)
                }
            }
        }
    }
}

@Composable
private fun A2UITableCard(obj: JsonObject) {
    val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
    val cols = obj["columns"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
    val rows = obj["rows"]?.jsonArray?.map { row -> row.jsonArray.map { it.jsonPrimitive.content } } ?: emptyList()
    if (rows.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0B1429),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            if (cols.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    cols.forEachIndexed { idx, col ->
                        Text(
                            col,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.75f),
                            modifier = Modifier.weight(if (idx == 0) 1.4f else 1f)
                        )
                    }
                }
            }
            rows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEachIndexed { idx, cell ->
                        Text(
                            cell,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.weight(if (idx == 0) 1.4f else 1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
            }
        }
    }
}

@Composable
private fun A2UILinksSection(obj: JsonObject, onOpenUrl: (String) -> Unit) {
    val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
    val items = obj["items"]?.jsonArray ?: return
    if (items.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f))
        items.forEach { el ->
            val link = el.jsonObject
            val label = link["label"]?.jsonPrimitive?.content.orEmpty()
            val url = link["url"]?.jsonPrimitive?.content.orEmpty()
            val meta = link["meta"]?.jsonPrimitive?.content.orEmpty()
            if (url.isBlank()) return@forEach
            Surface(
                onClick = { onOpenUrl(url) },
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1E3566).copy(alpha = 0.75f),
                border = BorderStroke(1.dp, Color(0xFF60A5FA).copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Color(0xFFDBEAFE))
                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = Color(0xFF93C5FD))
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open", tint = Color(0xFF93C5FD), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

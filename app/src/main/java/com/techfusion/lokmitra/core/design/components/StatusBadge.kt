package com.techfusion.lokmitra.core.design.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.techfusion.lokmitra.core.design.theme.LocalLokMitraColors

enum class BadgeTone {
    PRIMARY,
    SAFFRON,
    VERIFIED,
    PENDING,
    DANGER,
    NEUTRAL
}

@Composable
fun StatusBadge(
    text: String,
    tone: BadgeTone = BadgeTone.NEUTRAL,
    modifier: Modifier = Modifier
) {
    val extended = LocalLokMitraColors.current
    val (container: Color, content: Color) = when (tone) {
        BadgeTone.PRIMARY -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        BadgeTone.SAFFRON -> extended.saffronContainer to extended.saffronContent
        BadgeTone.VERIFIED -> extended.verifiedContainer to extended.verifiedContent
        BadgeTone.PENDING -> extended.pendingContainer to extended.pendingContent
        BadgeTone.DANGER -> extended.dangerContainer to extended.dangerContent
        BadgeTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = container
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

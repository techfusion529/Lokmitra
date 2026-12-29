package com.techfusion.lokmitra.feature.voice

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle

/**
 * Lightweight, safe Markdown renderer for Saarthi chat replies.
 * Handles headings, bullet/numbered lists, **bold**, *italic*, `code`, and [label](url).
 */
@Composable
fun SaarthiMarkdownText(
    text: String,
    color: Color,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    accentColor: Color = Color(0xFFEA580C),
    codeBgColor: Color = color.copy(alpha = 0.08f),
    modifier: Modifier = Modifier
) {
    val annotated = remember(text, accentColor, codeBgColor) {
        parseSaarthiMarkdown(text, accentColor, codeBgColor)
    }
    Text(
        text = annotated,
        color = color,
        style = style,
        modifier = modifier
    )
}

private val INLINE_MD_REGEX = Regex(
    """\[([^\]]+)]\((https?://[^\s)]+)\)|\*\*([^*\n]+)\*\*|`([^`\n]+)`|(?<!\*)\*([^*\n]+)\*(?!\*)"""
)
private val HEADING_REGEX = Regex("""^(#{1,3})\s+(.+)$""")
private val BULLET_REGEX = Regex("""^[-*]\s+(.+)$""")

private fun parseSaarthiMarkdown(
    input: String,
    accentColor: Color,
    codeBgColor: Color
): AnnotatedString = buildAnnotatedString {
    val lines = input.split('\n')
    lines.forEachIndexed { idx, rawLine ->
        val trimmed = rawLine.trim()
        val heading = HEADING_REGEX.matchEntire(trimmed)
        val bullet = BULLET_REGEX.matchEntire(trimmed)

        when {
            heading != null -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    appendInline(heading.groupValues[2], accentColor, codeBgColor)
                }
            }
            bullet != null -> {
                append("•  ")
                appendInline(bullet.groupValues[1], accentColor, codeBgColor)
            }
            else -> {
                appendInline(rawLine, accentColor, codeBgColor)
            }
        }
        if (idx < lines.lastIndex) append('\n')
    }
}

private fun AnnotatedString.Builder.appendInline(
    text: String,
    accentColor: Color,
    codeBgColor: Color
) {
    var cursor = 0
    for (m in INLINE_MD_REGEX.findAll(text)) {
        if (m.range.first > cursor) {
            append(text.substring(cursor, m.range.first))
        }
        val linkLabel = m.groupValues[1]
        val linkUrl = m.groupValues[2]
        val boldText = m.groupValues[3]
        val codeText = m.groupValues[4]
        val italicText = m.groupValues[5]

        when {
            linkLabel.isNotEmpty() && linkUrl.isNotEmpty() -> {
                withStyle(
                    SpanStyle(
                        color = accentColor,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(linkLabel)
                }
            }
            boldText.isNotEmpty() -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(boldText)
                }
            }
            codeText.isNotEmpty() -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor
                    )
                ) {
                    append(codeText)
                }
            }
            italicText.isNotEmpty() -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(italicText)
                }
            }
        }
        cursor = m.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

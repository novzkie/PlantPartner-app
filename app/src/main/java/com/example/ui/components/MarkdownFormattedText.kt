package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * Parses raw AI markdown chat text (converting **bold**, *italic*, numbered lists 1., 2., bullet points -, *,
 * and line breaks) into clean AnnotatedStrings with real bold spans and proper vertical spacing,
 * ensuring zero raw asterisks are displayed to the user.
 */
@Composable
fun MarkdownFormattedText(
    text: String,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    val annotated = rememberFormattedMarkdown(text)
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun rememberFormattedMarkdown(rawText: String): AnnotatedString {
    val cleaned = rawText.replace("\r\n", "\n").replace("\r", "\n")
    val lines = cleaned.lines()

    return buildAnnotatedString {
        lines.forEachIndexed { lineIdx, line ->
            if (lineIdx > 0) {
                append("\n")
            }

            val trimmed = line.trim()
            val isBullet = trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")
            val isNumbered = Regex("^\\d{1,2}[.)]\\s+").containsMatchIn(trimmed)

            val lineContent = when {
                isBullet -> "• " + trimmed.substring(2).trim()
                isNumbered -> {
                    val match = Regex("^(\\d{1,2}[.)])\\s+").find(trimmed)
                    if (match != null) {
                        val numPart = match.groupValues[1]
                        val rest = trimmed.substring(match.range.last + 1).trim()
                        "$numPart $rest"
                    } else {
                        trimmed
                    }
                }
                else -> line
            }

            appendInlineMarkdown(lineContent)
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(text: String) {
    // Parse **bold** and *italic* markdown inline tags safely
    val boldPattern = Regex("\\*\\*(.*?)\\*\\*")
    val matches = boldPattern.findAll(text).toList()

    if (matches.isEmpty()) {
        append(text.replace("*", ""))
        return
    }

    var lastIndex = 0
    for (match in matches) {
        val start = match.range.first
        if (start > lastIndex) {
            append(text.substring(lastIndex, start).replace("*", ""))
        }
        val innerText = match.groupValues[1]
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(innerText.replace("*", ""))
        }
        lastIndex = match.range.last + 1
    }

    if (lastIndex < text.length) {
        append(text.substring(lastIndex).replace("*", ""))
    }
}

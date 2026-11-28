package com.nyakang.nyaterm.ui.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.unit.dp

/**
 * Lightweight Markdown rendering for Agent messages.
 *
 * Streaming messages deliberately skip SelectionContainer. RikkaHub follows the
 * same pattern because a continuously changing Markdown tree can conflict with
 * Compose's selection registry while tokens are arriving.
 */
@Composable
internal fun AgentMarkdown(
    content: String,
    streaming: Boolean,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(content) { parseAgentMarkdown(content) }
    val body = @Composable {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            blocks.forEach { block ->
                AgentMarkdownBlock(block)
            }
        }
    }

    if (streaming) {
        body()
    } else {
        SelectionContainer {
            body()
        }
    }
}

@Composable
private fun AgentMarkdownBlock(block: MarkdownBlock) {
    when (block) {
        is MarkdownBlock.Paragraph -> AgentMarkdownText(
            text = block.text,
            style = MaterialTheme.typography.bodyLarge,
        )

        is MarkdownBlock.Heading -> AgentMarkdownText(
            text = block.text,
            style = when (block.level) {
                1 -> MaterialTheme.typography.headlineSmall
                2 -> MaterialTheme.typography.titleLarge
                3 -> MaterialTheme.typography.titleMedium
                else -> MaterialTheme.typography.titleSmall
            },
        )

        is MarkdownBlock.Code -> Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (block.language.isNotBlank()) {
                    Text(
                        text = block.language,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text(
                    text = block.code,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        is MarkdownBlock.Quote -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(36.dp)
                    .background(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(50),
                    ),
            )
            AgentMarkdownText(
                text = block.text,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        is MarkdownBlock.ListBlock -> Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            block.items.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = if (block.ordered) "${index + 1}." else "•",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    AgentMarkdownText(
                        text = item,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }

        MarkdownBlock.Rule -> HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun AgentMarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle,
) {
    val primary = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    val annotated = remember(text, primary, codeBackground) {
        buildInlineMarkdown(text, primary, codeBackground)
    }
    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        style = style,
    )
}

private fun buildInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBackground: Color,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    inlineToken.findAll(text).forEach { match ->
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }

        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(token.substring(2, token.length - 2))
                pop()
            }

            token.startsWith("__") && token.endsWith("__") -> {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(token.substring(2, token.length - 2))
                pop()
            }

            token.startsWith("`") && token.endsWith("`") -> {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBackground,
                    )
                )
                append(token.substring(1, token.length - 1))
                pop()
            }

            token.startsWith("[") -> {
                val endLabel = token.indexOf("](")
                val label = token.substring(1, endLabel)
                pushStyle(
                    SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                    )
                )
                append(label)
                pop()
            }

            token.length >= 2 && (
                (token.startsWith("*") && token.endsWith("*")) ||
                    (token.startsWith("_") && token.endsWith("_"))
                ) -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(token.substring(1, token.length - 1))
                pop()
            }

            else -> append(token)
        }
        cursor = match.range.last + 1
    }

    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

private fun parseAgentMarkdown(content: String): List<MarkdownBlock> {
    if (content.isBlank()) return emptyList()

    val lines = content.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val result = mutableListOf<MarkdownBlock>()
    var index = 0

    while (index < lines.size) {
        val line = lines[index]
        if (line.isBlank()) {
            index++
            continue
        }

        val fence = fenceStart.matchEntire(line.trim())
        if (fence != null) {
            val marker = fence.groupValues[1]
            val language = fence.groupValues[2].trim()
            val code = StringBuilder()
            index++
            while (index < lines.size && !lines[index].trim().startsWith(marker)) {
                if (code.isNotEmpty()) code.append('\n')
                code.append(lines[index])
                index++
            }
            if (index < lines.size) index++
            result += MarkdownBlock.Code(language, code.toString())
            continue
        }

        val headingMatch = heading.matchEntire(line)
        if (headingMatch != null) {
            result += MarkdownBlock.Heading(
                level = headingMatch.groupValues[1].length,
                text = headingMatch.groupValues[2].trim(),
            )
            index++
            continue
        }

        if (horizontalRule.matches(line.trim())) {
            result += MarkdownBlock.Rule
            index++
            continue
        }

        if (quoteLine.matches(line)) {
            val quoted = mutableListOf<String>()
            while (index < lines.size) {
                val match = quoteLine.matchEntire(lines[index]) ?: break
                quoted += match.groupValues[1]
                index++
            }
            result += MarkdownBlock.Quote(quoted.joinToString("\n").trim())
            continue
        }

        if (unorderedLine.matches(line)) {
            val items = mutableListOf<String>()
            while (index < lines.size) {
                val match = unorderedLine.matchEntire(lines[index]) ?: break
                items += match.groupValues[1].trim()
                index++
            }
            result += MarkdownBlock.ListBlock(items = items, ordered = false)
            continue
        }

        if (orderedLine.matches(line)) {
            val items = mutableListOf<String>()
            while (index < lines.size) {
                val match = orderedLine.matchEntire(lines[index]) ?: break
                items += match.groupValues[1].trim()
                index++
            }
            result += MarkdownBlock.ListBlock(items = items, ordered = true)
            continue
        }

        val paragraph = mutableListOf<String>()
        while (index < lines.size) {
            val candidate = lines[index]
            if (candidate.isBlank()) break
            if (
                paragraph.isNotEmpty() && (
                    fenceStart.matches(candidate.trim()) ||
                        heading.matches(candidate) ||
                        horizontalRule.matches(candidate.trim()) ||
                        quoteLine.matches(candidate) ||
                        unorderedLine.matches(candidate) ||
                        orderedLine.matches(candidate)
                    )
            ) {
                break
            }
            paragraph += candidate
            index++
        }
        result += MarkdownBlock.Paragraph(paragraph.joinToString("\n").trim())
    }

    return result
}

private sealed interface MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Code(val language: String, val code: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class ListBlock(val items: List<String>, val ordered: Boolean) : MarkdownBlock
    data object Rule : MarkdownBlock
}

private val fenceStart = Regex("""^\s*(`{3,}|~{3,})(.*)$""")
private val heading = Regex("""^\s*(#{1,6})\s+(.+?)\s*$""")
private val horizontalRule = Regex("""^\s*((\*\s*){3,}|(-\s*){3,}|(_\s*){3,})$""")
private val quoteLine = Regex("""^\s*>\s?(.*)$""")
private val unorderedLine = Regex("""^\s*[-+*]\s+(.+)$""")
private val orderedLine = Regex("""^\s*\d+[.)]\s+(.+)$""")
private val inlineToken = Regex(
    """(`[^`\n]+`|\*\*[^*\n]+\*\*|__[^_\n]+__|\[[^\]\n]+]\([^\)\n]+\)|(?<!\*)\*[^*\n]+\*(?!\*)|(?<!_)_[^_\n]+_(?!_))"""
)

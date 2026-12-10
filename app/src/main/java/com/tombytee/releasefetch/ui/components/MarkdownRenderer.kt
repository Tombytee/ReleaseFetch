package com.tombytee.releasefetch.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tombytee.releasefetch.ui.theme.MonoFontFamily

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: AnnotatedString) : MarkdownBlock
    data class Paragraph(val text: AnnotatedString) : MarkdownBlock
    data class BulletItem(val text: AnnotatedString) : MarkdownBlock
    data class NumberedItem(val number: String, val text: AnnotatedString) : MarkdownBlock
    data class Blockquote(val text: AnnotatedString) : MarkdownBlock
    data class CodeBlock(val code: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false,
) {
    val blocks = remember(markdown) { parseMarkdown(markdown) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (block in blocks) {
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = block.text,
                        style = style,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = if (block.level == 1) 6.dp else 4.dp, bottom = 2.dp),
                    )
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = block.text,
                        style = if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            style = if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = block.text,
                            style = if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = block.number,
                            style = if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = block.text,
                            style = if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.Blockquote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(
                                width = 3.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = block.text,
                            style = (if (isCompact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium).copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is MarkdownBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(12.dp),
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontSize = 12.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is MarkdownBlock.Divider -> {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }
}

fun parseMarkdown(content: String): List<MarkdownBlock> {
    val lines = content.lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var inCodeBlock = false
    val codeBlockBuilder = StringBuilder()

    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            if (inCodeBlock) {
                blocks.add(MarkdownBlock.CodeBlock(codeBlockBuilder.toString().trimEnd()))
                codeBlockBuilder.clear()
                inCodeBlock = false
            } else {
                inCodeBlock = true
            }
            continue
        }
        if (inCodeBlock) {
            codeBlockBuilder.append(line).append("\n")
            continue
        }

        if (trimmed.isEmpty()) {
            continue
        }

        if (trimmed.startsWith("---") || trimmed.startsWith("***") || trimmed.startsWith("___")) {
            blocks.add(MarkdownBlock.Divider)
            continue
        }

        if (trimmed.startsWith("# ")) {
            blocks.add(MarkdownBlock.Heading(1, parseInline(trimmed.removePrefix("# ").trim())))
            continue
        }
        if (trimmed.startsWith("## ")) {
            blocks.add(MarkdownBlock.Heading(2, parseInline(trimmed.removePrefix("## ").trim())))
            continue
        }
        if (trimmed.startsWith("### ")) {
            blocks.add(MarkdownBlock.Heading(3, parseInline(trimmed.removePrefix("### ").trim())))
            continue
        }

        if (trimmed.startsWith("> ")) {
            blocks.add(MarkdownBlock.Blockquote(parseInline(trimmed.removePrefix("> ").trim())))
            continue
        }

        if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
            val text = trimmed.substring(2).trim()
            blocks.add(MarkdownBlock.BulletItem(parseInline(text)))
            continue
        }

        val numberedMatch = Regex("^([0-9]+)\\.\\s+(.*)").find(trimmed)
        if (numberedMatch != null) {
            val num = numberedMatch.groupValues[1] + "."
            val text = numberedMatch.groupValues[2]
            blocks.add(MarkdownBlock.NumberedItem(num, parseInline(text)))
            continue
        }

        blocks.add(MarkdownBlock.Paragraph(parseInline(trimmed)))
    }

    if (inCodeBlock && codeBlockBuilder.isNotEmpty()) {
        blocks.add(MarkdownBlock.CodeBlock(codeBlockBuilder.toString().trimEnd()))
    }

    return blocks
}

fun parseInline(text: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        val len = text.length
        while (i < len) {
            when {
                // Inline code: `code`
                text.startsWith("`", i) -> {
                    val endIdx = text.indexOf('`', i + 1)
                    if (endIdx != -1) {
                        val codeText = text.substring(i + 1, endIdx)
                        pushStyle(
                            SpanStyle(
                                fontFamily = MonoFontFamily,
                                fontSize = 13.sp,
                                background = Color.Gray.copy(alpha = 0.2f),
                            )
                        )
                        append(codeText)
                        pop()
                        i = endIdx + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                // Bold: **text** or __text__
                text.startsWith("**", i) || text.startsWith("__", i) -> {
                    val delim = text.substring(i, i + 2)
                    val endIdx = text.indexOf(delim, i + 2)
                    if (endIdx != -1) {
                        val inner = text.substring(i + 2, endIdx)
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(inner)
                        pop()
                        i = endIdx + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                // Strikethrough: ~~text~~
                text.startsWith("~~", i) -> {
                    val endIdx = text.indexOf("~~", i + 2)
                    if (endIdx != -1) {
                        val inner = text.substring(i + 2, endIdx)
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        append(inner)
                        pop()
                        i = endIdx + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                // Italic: *text* or _text_
                (text.startsWith("*", i) && (i + 1 >= len || text[i + 1] != '*')) ||
                        (text.startsWith("_", i) && (i + 1 >= len || text[i + 1] != '_')) -> {
                    val delim = text[i].toString()
                    val endIdx = text.indexOf(delim, i + 1)
                    if (endIdx != -1) {
                        val inner = text.substring(i + 1, endIdx)
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(inner)
                        pop()
                        i = endIdx + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }
}

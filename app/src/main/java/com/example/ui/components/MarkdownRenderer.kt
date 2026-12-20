package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CodeBackground
import com.example.ui.theme.CodeComment
import com.example.ui.theme.CodeFunction
import com.example.ui.theme.CodeKeyword
import com.example.ui.theme.CodeNumber
import com.example.ui.theme.CodeString
import com.example.ui.theme.CodeType
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoOnContainer
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalChatAppearance
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

data class ParsedAssistantMessage(
    val thinkingText: String,
    val isThinkingInProgress: Boolean,
    val answerMarkdown: String,
    val plainAnswerText: String,
    val hasCodeBlocks: Boolean
)

private val THINK_TAG_REGEX = Regex(
    "<(think|thought|reasoning)>([\\s\\S]*?)</\\1>",
    RegexOption.IGNORE_CASE
)
private val UNCLOSED_THINK_REGEX = Regex(
    "<(think|thought|reasoning)>([\\s\\S]*)$",
    RegexOption.IGNORE_CASE
)
private val FENCED_CODE_REGEX = Regex("```[\\s\\S]*?```|```[\\s\\S]*$")

/**
 * Separates DeepSeek/R1-style <think>...</think> reasoning (including unclosed live tags during streaming)
 * from the final Markdown answer and extracts plain non-code answer text for separate copying.
 */
fun parseAssistantMessage(raw: String, isStreaming: Boolean): ParsedAssistantMessage {
    if (raw.isEmpty()) {
        return ParsedAssistantMessage(
            thinkingText = "",
            isThinkingInProgress = false,
            answerMarkdown = "",
            plainAnswerText = "",
            hasCodeBlocks = false
        )
    }

    val thinkingParts = mutableListOf<String>()
    var working = THINK_TAG_REGEX.replace(raw) { match ->
        val content = match.groupValues[2].trim()
        if (content.isNotEmpty()) thinkingParts.add(content)
        ""
    }

    var stillThinking = false
    val unclosed = UNCLOSED_THINK_REGEX.find(working)
    if (unclosed != null) {
        val openContent = unclosed.groupValues[2].trim()
        if (openContent.isNotEmpty()) thinkingParts.add(openContent)
        working = working.removeRange(unclosed.range)
        stillThinking = isStreaming
    }

    val cleanAnswer = working.trim()
    val hasCode = cleanAnswer.contains("```")
    val plainOnly = if (hasCode) {
        FENCED_CODE_REGEX.replace(cleanAnswer, "\n").lines()
            .map { it.trimEnd() }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    } else {
        cleanAnswer
    }

    return ParsedAssistantMessage(
        thinkingText = thinkingParts.joinToString("\n\n"),
        isThinkingInProgress = stillThinking,
        answerMarkdown = cleanAnswer,
        plainAnswerText = plainOnly,
        hasCodeBlocks = hasCode
    )
}

@Suppress("DEPRECATION")
@Composable
fun ThinkingBlockCard(
    thinkingText: String,
    isStreamingThinking: Boolean,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val appearance = LocalChatAppearance.current
    var expanded by remember(isStreamingThinking) { mutableStateOf(if (isStreamingThinking) true else initiallyExpanded) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SlateSurfaceHigh.copy(alpha = 0.50f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isStreamingThinking) appearance.accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { expanded = !expanded }
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Psychology,
                        contentDescription = null,
                        tint = appearance.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isStreamingThinking) "Thinking…" else "Thought Process",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (isStreamingThinking) appearance.onContainer else TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse thinking" else "Expand thinking",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Dedicated copy button for Thinking text only
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(thinkingText))
                        copied = true
                    },
                    modifier = Modifier.testTag("copy_thinking_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = if (copied) "Copied thinking" else "Copy thinking",
                        tint = if (copied) MintPrimary else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(appearance.accent.copy(alpha = 0.65f))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    SelectionContainer(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isStreamingThinking) "$thinkingText ▍" else thinkingText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = TextSecondary,
                                fontSize = (12f * appearance.fontScale).sp,
                                lineHeight = (19f * appearance.fontScale).sp
                            ),
                            softWrap = true,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletItem(val text: String) : MdBlock
    data class NumberedItem(val number: String, val text: String) : MdBlock
    data class BlockQuote(val text: String) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data object Divider : MdBlock
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val appearance = LocalChatAppearance.current
    val scale = appearance.fontScale
    val accent = appearance.accent

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { index, block ->
            val appendCursor = isStreaming && index == blocks.lastIndex
            when (block) {
                is MdBlock.Heading -> {
                    val (style, baseSize, baseLine) = when (block.level) {
                        1 -> Triple(MaterialTheme.typography.titleLarge, 18f, 24f)
                        2 -> Triple(MaterialTheme.typography.titleMedium, 15f, 22f)
                        else -> Triple(MaterialTheme.typography.titleSmall, 13f, 18f)
                    }
                    Text(
                        text = formatInlineMarkdown(block.text, appendCursor, accent, scale),
                        style = style.copy(
                            color = TextPrimary,
                            fontSize = (baseSize * scale).sp,
                            lineHeight = (baseLine * scale).sp
                        ),
                        softWrap = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is MdBlock.Paragraph -> {
                    SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = formatInlineMarkdown(block.text, appendCursor, accent, scale),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = TextPrimary,
                                fontSize = (14f * scale).sp,
                                lineHeight = (22f * scale).sp
                            ),
                            softWrap = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                is MdBlock.BulletItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = accent,
                                fontSize = (14f * scale).sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = formatInlineMarkdown(block.text, appendCursor, accent, scale),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = TextPrimary,
                                fontSize = (14f * scale).sp,
                                lineHeight = (21f * scale).sp
                            ),
                            softWrap = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MdBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${block.number}.",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = accent,
                                fontSize = (12f * scale).sp
                            ),
                            modifier = Modifier.padding(top = 3.dp)
                        )
                        Text(
                            text = formatInlineMarkdown(block.text, appendCursor, accent, scale),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = TextPrimary,
                                fontSize = (14f * scale).sp,
                                lineHeight = (21f * scale).sp
                            ),
                            softWrap = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                is MdBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(8.dp))
                            .background(SlateSurfaceHigh.copy(alpha = 0.55f))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(accent)
                        )
                        Text(
                            text = formatInlineMarkdown(block.text, appendCursor, accent, scale),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = TextSecondary,
                                fontStyle = FontStyle.Italic,
                                fontSize = (14f * scale).sp,
                                lineHeight = (21f * scale).sp
                            ),
                            softWrap = true,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                is MdBlock.CodeBlock -> {
                    CodeBlockCard(language = block.language, code = block.code)
                }
                MdBlock.Divider -> {
                    HorizontalDivider(
                        color = HairlineBorder,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun CodeBlockCard(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    val appearance = LocalChatAppearance.current
    var copied by remember { mutableStateOf(false) }
    var wrapLines by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    val highlighted = remember(code, language) { highlightCode(code, language) }
    val lineCount = remember(code) { if (code.isEmpty()) 0 else code.count { it == '\n' } + 1 }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CodeBackground,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateSurface.copy(alpha = 0.92f))
                    .padding(start = 12.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = language.ifBlank { "code" }.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = appearance.accent,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$lineCount ${if (lineCount == 1) "line" else "lines"}",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
                        maxLines = 1
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { wrapLines = !wrapLines },
                        modifier = Modifier.testTag("wrap_code_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.WrapText,
                            contentDescription = if (wrapLines) "Disable line wrap" else "Wrap long code lines",
                            tint = if (wrapLines) appearance.accent else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        },
                        modifier = Modifier.testTag("copy_code_button")
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                            contentDescription = if (copied) "Copied code" else "Copy code",
                            tint = if (copied) MintPrimary else TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
            val codeModifier = if (wrapLines) {
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            }
            Box(modifier = codeModifier) {
                SelectionContainer {
                    Text(
                        text = highlighted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = (12f * appearance.fontScale).sp,
                        lineHeight = (18f * appearance.fontScale).sp,
                        color = TextPrimary,
                        softWrap = wrapLines
                    )
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(input: String): List<MdBlock> {
    if (input.isEmpty()) return emptyList()
    val lines = input.replace("\r\n", "\n").split("\n")
    val blocks = mutableListOf<MdBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trimStart()

        if (trimmed.startsWith("```")) {
            flushParagraph()
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trimStart().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            blocks.add(MdBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            i++
            continue
        }

        if (trimmed.isBlank()) {
            flushParagraph()
            i++
            continue
        }

        if (trimmed == "---" || trimmed == "***") {
            flushParagraph()
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        val headingMatch = Regex("^(#{1,3})\\s+(.*)").find(trimmed)
        if (headingMatch != null) {
            flushParagraph()
            blocks.add(
                MdBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2]
                )
            )
            i++
            continue
        }

        if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
            flushParagraph()
            blocks.add(MdBlock.BulletItem(trimmed.drop(2)))
            i++
            continue
        }

        val numMatch = Regex("^(\\d+)\\.\\s+(.*)").find(trimmed)
        if (numMatch != null) {
            flushParagraph()
            blocks.add(MdBlock.NumberedItem(numMatch.groupValues[1], numMatch.groupValues[2]))
            i++
            continue
        }

        if (trimmed.startsWith("> ")) {
            flushParagraph()
            blocks.add(MdBlock.BlockQuote(trimmed.drop(2)))
            i++
            continue
        }

        paragraphBuffer.add(line)
        i++
    }
    flushParagraph()
    return blocks
}

private fun formatInlineMarkdown(
    text: String,
    appendCursor: Boolean,
    accent: Color = MintPrimary,
    fontScale: Float = 1.0f
): AnnotatedString =
    buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = TextPrimary)) {
                            append(text.substring(i + 2, end))
                        }
                        i = end + 2
                    } else {
                        append("**")
                        i += 2
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = (12f * fontScale).sp,
                                color = accent,
                                background = CodeBackground
                            )
                        ) {
                            append(" ${text.substring(i + 1, end)} ")
                        }
                        i = end + 1
                    } else {
                        append('`')
                        i++
                    }
                }
                text[i] == '*' -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        append('*')
                        i++
                    }
                }
                else -> {
                    append(text[i])
                    i++
                }
            }
        }
        if (appendCursor) {
            withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) {
                append(" ▍")
            }
        }
    }

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when",
    "for", "while", "import", "package", "private", "public", "override", "suspend",
    "data", "sealed", "def", "from", "as", "async", "await", "const", "let", "function",
    "export", "struct", "int", "float", "double", "bool", "void", "auto", "nullptr",
    "true", "false", "null", "None", "include", "namespace", "template", "typename"
)

private val TOKEN_REGEX = Regex(
    "(//[^\\n]*|#[^\\n]*|/\\*[\\s\\S]*?\\*/)|(\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*')|(\\b\\d+(\\.\\d+)?\\b)|(\\b[A-Z][a-zA-Z0-9_]*\\b)|(\\b[a-zA-Z_][a-zA-Z0-9_]*\\b)"
)

private fun highlightCode(code: String, language: String): AnnotatedString = buildAnnotatedString {
    append(code)
    val isScriptComment = language.lowercase() in setOf("py", "python", "sh", "bash", "yaml", "yml", "cmake")
    TOKEN_REGEX.findAll(code).forEach { match ->
        val token = match.value
        val start = match.range.first
        val end = match.range.last + 1
        val color = when {
            token.startsWith("//") || token.startsWith("/*") || (isScriptComment && token.startsWith("#")) -> CodeComment
            token.startsWith("#") && language.lowercase() in setOf("c", "cpp", "c++") -> CodeKeyword
            token.startsWith("\"") || token.startsWith("'") -> CodeString
            token[0].isDigit() -> CodeNumber
            token in CODE_KEYWORDS -> CodeKeyword
            token[0].isUpperCase() -> CodeType
            end < code.length && code[end] == '(' -> CodeFunction
            else -> null
        }
        if (color != null) {
            addStyle(SpanStyle(color = color), start, end)
        }
    }
}

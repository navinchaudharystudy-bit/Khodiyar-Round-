package com.example.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HrmsOfficialGold
import com.example.ui.theme.HrmsOfficialGoldSoft
import com.example.ui.theme.HrmsOfficialGreen

sealed class NotionBlock {
    data class Callout(val text: String) : NotionBlock()
    data class Heading(val text: String, val isPrimary: Boolean) : NotionBlock()
    data class Bullet(val text: String) : NotionBlock()
    data class Conclusion(val label: String, val body: String) : NotionBlock()
    data class Paragraph(val text: String) : NotionBlock()
    data object Divider : NotionBlock()
}

private val NUMBERED_EMOJI_PREFIXES = listOf(
    "1️⃣", "2️⃣", "3️⃣", "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣", "🔟"
)

private val CONCLUSION_PREFIXES = listOf(
    "પરિણામ / નિષ્કર્ષ:",
    "પરિણામ/નિષ્કર્ષ:",
    "નિષ્કર્ષ:",
    "પરિણામ:"
)

private val CALLOUT_PREFIXES = listOf(
    "📌", "💡", "સારાંશ:", "વ્યાખ્યા:", "નોંધ:", "મહત્વની નોંધ:"
)

fun stripRawMarkdownForCopy(raw: String): String {
    return raw
        .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
        .replace(Regex("\\*([^*]+)\\*"), "$1")
        .replace("*", "")
        .replace("~", "")
        .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("^>\\s?", RegexOption.MULTILINE), "")
        .trim()
}

fun parseNotionBlocks(rawText: String): List<NotionBlock> {
    val normalized = rawText.replace("\r\n", "\n").trim()
    if (normalized.isEmpty()) return emptyList()

    val lines = normalized.split("\n")
    val blocks = mutableListOf<NotionBlock>()
    var sawFirstContent = false

    for (rawLine in lines) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue

        // Horizontal rule
        if (line == "---" || line == "***" || line == "___") {
            blocks.add(NotionBlock.Divider)
            continue
        }

        val cleanedNoStars = line
            .replace(Regex("^#{1,6}\\s+"), "")
            .trim()
        val plainForCheck = cleanedNoStars.replace("**", "").replace("*", "").trim()

        // Blockquote / top summary callout
        if (line.startsWith(">")) {
            val content = line.removePrefix(">").trim()
            if (content.isNotBlank()) {
                blocks.add(NotionBlock.Callout(content))
                sawFirstContent = true
            }
            continue
        }

        // Conclusion / Result highlight block
        val matchedConclusion = CONCLUSION_PREFIXES.firstOrNull { prefix ->
            plainForCheck.startsWith(prefix)
        }
        if (matchedConclusion != null) {
            val stripped = plainForCheck.removePrefix(matchedConclusion).trim()
            blocks.add(
                NotionBlock.Conclusion(
                    label = matchedConclusion.removeSuffix(":").trim(),
                    body = stripped
                )
            )
            sawFirstContent = true
            continue
        }

        // Numbered emoji heading (1️⃣, 2️⃣, 3️⃣...) or Markdown heading (#, ##, ###)
        val isMarkdownHeading = line.startsWith("#")
        val isNumberedEmojiHeading = NUMBERED_EMOJI_PREFIXES.any { plainForCheck.startsWith(it) }
        val isBoldStandaloneHeading =
            line.startsWith("**") && line.endsWith("**") && line.length in 6..90 && line.count { it == '*' } == 4
        if (isMarkdownHeading || isNumberedEmojiHeading || isBoldStandaloneHeading) {
            val headingText = cleanedNoStars
                .replace("**", "")
                .replace("*", "")
                .trim()
            if (headingText.isNotBlank()) {
                blocks.add(
                    NotionBlock.Heading(
                        text = headingText,
                        isPrimary = isNumberedEmojiHeading || line.startsWith("# ") || line.startsWith("## ")
                    )
                )
                sawFirstContent = true
            }
            continue
        }

        // Bullet point (•, -, *, numbered list "1. ")
        val bulletMatch = Regex("^(?:[•●▪▸\\-]|\\*(?!\\*))\\s+(.+)$").find(line)
        if (bulletMatch != null) {
            val bulletBody = bulletMatch.groupValues[1].trim()
            if (bulletBody.isNotBlank()) {
                blocks.add(NotionBlock.Bullet(bulletBody))
                sawFirstContent = true
            }
            continue
        }

        // Leading summary callout when first non-empty block has 📌/💡/સારાંશ:/વ્યાખ્યા:
        val matchesCalloutPrefix = CALLOUT_PREFIXES.any { plainForCheck.startsWith(it) }
        if (matchesCalloutPrefix && !sawFirstContent) {
            blocks.add(NotionBlock.Callout(cleanedNoStars))
            sawFirstContent = true
            continue
        }

        // Standalone note/summary callout
        if (plainForCheck.startsWith("📌") || plainForCheck.startsWith("💡")) {
            blocks.add(NotionBlock.Callout(cleanedNoStars))
            sawFirstContent = true
            continue
        }

        blocks.add(NotionBlock.Paragraph(cleanedNoStars))
        sawFirstContent = true
    }

    return blocks
}

fun buildCleanStyledText(raw: String, boldColor: Color = HrmsOfficialGreen): AnnotatedString {
    val clean = raw.replace("~", "")
    return buildAnnotatedString {
        var i = 0
        while (i < clean.length) {
            if (i + 1 < clean.length && clean[i] == '*' && clean[i + 1] == '*') {
                val end = clean.indexOf("**", startIndex = i + 2)
                if (end != -1) {
                    val segment = clean.substring(i + 2, end).replace("*", "")
                    val startPos = length
                    append(segment)
                    addStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, color = boldColor),
                        start = startPos,
                        end = length
                    )
                    i = end + 2
                    continue
                }
            }
            if (clean[i] == '*') {
                val end = clean.indexOf('*', startIndex = i + 1)
                if (end != -1 && end > i + 1 && clean[i + 1] != ' ') {
                    val segment = clean.substring(i + 1, end).replace("*", "")
                    val startPos = length
                    append(segment)
                    addStyle(
                        SpanStyle(fontStyle = FontStyle.Italic),
                        start = startPos,
                        end = length
                    )
                    i = end + 1
                    continue
                } else {
                    // Never emit raw stray '*'
                    i++
                    continue
                }
            }
            append(clean[i])
            i++
        }
    }
}

@Composable
fun NavinAiNotionContent(
    rawText: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(rawText) { parseNotionBlocks(rawText) }
    val bodyColor = MaterialTheme.colorScheme.onSurface
    val headingColor = HrmsOfficialGreen
    val subtleBorder = HrmsOfficialGreen.copy(alpha = 0.16f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is NotionBlock.Callout -> {
                    Surface(
                        color = Color(0xFFF3F6F4),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(HrmsOfficialGreen)
                            )
                            Text(
                                text = buildCleanStyledText(block.text, headingColor),
                                fontFamily = GujaratiFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 24.sp,
                                color = Color(0xFF1F332A),
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .weight(1f)
                            )
                        }
                    }
                }

                is NotionBlock.Heading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (idx == 0) 2.dp else 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = block.text,
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (block.isPrimary) 16.sp else 14.5.sp,
                            lineHeight = if (block.isPrimary) 25.sp else 23.sp,
                            color = headingColor
                        )
                        if (block.isPrimary) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = HrmsOfficialGold.copy(alpha = 0.55f)
                            )
                        }
                    }
                }

                is NotionBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 10.dp)
                                .size(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(HrmsOfficialGreen)
                        )
                        Text(
                            text = buildCleanStyledText(block.text, headingColor),
                            fontFamily = GujaratiFontFamily,
                            fontSize = 14.5.sp,
                            lineHeight = 24.6.sp, // ~1.7x readability line-height
                            color = bodyColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is NotionBlock.Conclusion -> {
                    Surface(
                        color = HrmsOfficialGoldSoft.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HrmsOfficialGold.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(HrmsOfficialGold)
                            )
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = block.label,
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = HrmsOfficialGreen
                                )
                                if (block.body.isNotBlank()) {
                                    Text(
                                        text = buildCleanStyledText(block.body, headingColor),
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 14.sp,
                                        lineHeight = 24.sp,
                                        color = Color(0xFF2B2412)
                                    )
                                }
                            }
                        }
                    }
                }

                is NotionBlock.Paragraph -> {
                    Text(
                        text = buildCleanStyledText(block.text, headingColor),
                        fontFamily = GujaratiFontFamily,
                        fontSize = 14.5.sp,
                        lineHeight = 24.6.sp,
                        color = bodyColor
                    )
                }

                NotionBlock.Divider -> {
                    HorizontalDivider(
                        color = subtleBorder,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

package app.honmani.reader.data.ai

import app.honmani.reader.lookup.NestedLookup

/** Block-level element parsed from a Gemini markdown explanation. */
sealed class ExplainBlock {
    data class Heading(val level: Int, val inlines: List<ExplainInline>) : ExplainBlock()
    data class Bullet(val inlines: List<ExplainInline>) : ExplainBlock()
    data class Paragraph(val inlines: List<ExplainInline>) : ExplainBlock()
}

/** Inline span with styling flags and whether the run contains tappable Japanese text. */
data class ExplainInline(
    val text: String,
    val bold: Boolean = false,
    val code: Boolean = false,
    val isJapanese: Boolean = false,
)

/**
 * Lightweight pure-Kotlin markdown parser for AI explanation text.
 *
 * Splits headings, bullets, paragraphs, inline bold (`**...**`), inline code (`` `...` ``), and
 * Japanese runs (matching [NestedLookup.isJapanese]) so the UI can make Japanese words tappable
 * for nested dictionary lookups.
 */
object ExplainMarkdown {
    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
    private val BULLET_REGEX = Regex("^\\s*(?:[-*•]|\\d+\\.)\\s+(.*)$")

    fun parse(markdown: String): List<ExplainBlock> {
        val normalized = markdown.replace("\r\n", "\n").replace('\r', '\n')
        val blocks = mutableListOf<ExplainBlock>()
        val paragraphLines = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraphLines.isEmpty()) return
            val text = paragraphLines.joinToString(separator = " ").trim()
            paragraphLines.clear()
            if (text.isNotEmpty()) {
                blocks += ExplainBlock.Paragraph(parseInlines(text))
            }
        }

        for (rawLine in normalized.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }

            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                val level = headingMatch.groupValues[1].length
                val content = headingMatch.groupValues[2].trim()
                if (content.isNotEmpty()) {
                    blocks += ExplainBlock.Heading(level, parseInlines(content))
                }
                continue
            }

            val bulletMatch = BULLET_REGEX.matchEntire(rawLine)
            if (bulletMatch != null) {
                flushParagraph()
                val content = bulletMatch.groupValues[1].trim()
                if (content.isNotEmpty()) {
                    blocks += ExplainBlock.Bullet(parseInlines(content))
                }
                continue
            }

            paragraphLines += trimmed
        }

        flushParagraph()
        return blocks
    }

    private fun parseInlines(text: String): List<ExplainInline> {
        val result = mutableListOf<ExplainInline>()
        parseStyled(text, bold = false, out = result)
        return mergeAdjacent(result)
    }

    private fun parseStyled(text: String, bold: Boolean, out: MutableList<ExplainInline>) {
        var i = 0
        val literal = StringBuilder()

        fun flushLiteral() {
            if (literal.isNotEmpty()) {
                appendSplitByJapanese(literal.toString(), bold = bold, code = false, out = out)
                literal.setLength(0)
            }
        }

        while (i < text.length) {
            val ch = text[i]
            if (ch == '`') {
                val close = text.indexOf('`', startIndex = i + 1)
                if (close > i + 1) {
                    flushLiteral()
                    appendSplitByJapanese(
                        text.substring(i + 1, close),
                        bold = bold,
                        code = true,
                        out = out,
                    )
                    i = close + 1
                    continue
                }
            } else if (!bold && ch == '*' && i + 1 < text.length && text[i + 1] == '*') {
                val close = findClosingBold(text, startIndex = i + 2)
                if (close > i + 2) {
                    flushLiteral()
                    parseStyled(text.substring(i + 2, close), bold = true, out = out)
                    i = close + 2
                    continue
                }
            }

            literal.append(ch)
            i++
        }

        flushLiteral()
    }

    private fun findClosingBold(text: String, startIndex: Int): Int {
        var i = startIndex
        while (i + 1 < text.length) {
            if (text[i] == '`') {
                val codeClose = text.indexOf('`', startIndex = i + 1)
                if (codeClose > i + 1) {
                    i = codeClose + 1
                    continue
                }
            }
            if (text[i] == '*' && text[i + 1] == '*') {
                return i
            }
            i++
        }
        return -1
    }

    private fun appendSplitByJapanese(
        text: String,
        bold: Boolean,
        code: Boolean,
        out: MutableList<ExplainInline>,
    ) {
        if (text.isEmpty()) return
        var i = 0
        var currentIsJapanese = NestedLookup.isJapanese(text.codePointAt(0))
        var runStart = 0

        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            val isJp = NestedLookup.isJapanese(cp)
            if (isJp != currentIsJapanese) {
                out += ExplainInline(
                    text = text.substring(runStart, i),
                    bold = bold,
                    code = code,
                    isJapanese = currentIsJapanese,
                )
                runStart = i
                currentIsJapanese = isJp
            }
            i += charCount
        }

        if (runStart < text.length) {
            out += ExplainInline(
                text = text.substring(runStart),
                bold = bold,
                code = code,
                isJapanese = currentIsJapanese,
            )
        }
    }

    private fun mergeAdjacent(spans: List<ExplainInline>): List<ExplainInline> {
        if (spans.size <= 1) return spans
        val merged = ArrayList<ExplainInline>(spans.size)
        for (span in spans) {
            if (span.text.isEmpty()) continue
            val last = merged.lastOrNull()
            if (last != null &&
                last.bold == span.bold &&
                last.code == span.code &&
                last.isJapanese == span.isJapanese
            ) {
                merged[merged.lastIndex] = last.copy(text = last.text + span.text)
            } else {
                merged += span
            }
        }
        return merged
    }
}

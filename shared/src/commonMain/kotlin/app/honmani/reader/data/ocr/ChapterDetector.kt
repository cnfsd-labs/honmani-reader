package app.honmani.reader.data.ocr

import kotlin.math.ceil

/** A detected chapter span over 0-based page indices `[startPage, endPage)`. */
data class DetectedChapter(
    val title: String,
    /** Inclusive 0-based starting page index. */
    val startPage: Int,
    /** Exclusive 0-based ending page index. */
    val endPage: Int,
    /** 0-based line index on [startPage] where this chapter begins. */
    val startLineIndex: Int = 0,
    val source: Source = Source.FALLBACK,
) {
    enum class Source { OUTLINE, HEURISTIC, FALLBACK }

    val pageCount: Int get() = (endPage - startPage).coerceAtLeast(0)
}

/**
 * 3-tier chapter boundary detector operating *after* running header/footer stripping:
 * 1. Valid PDF `/Outlines` bookmark entries mapped to page indices.
 * 2. Heuristic heading detection (`line_title`, >=1.35x line thickness, Japanese/English chapter
 *    patterns, standalone separator lines) guarded against dialogue and body sentences.
 * 3. Clean ~20-page fallback chunks, plus automatic splitting of any chapter > 30 pages.
 */
object ChapterDetector {
    const val FALLBACK_CHUNK_PAGES = 20
    const val MAX_CHAPTER_PAGES = 30
    const val HEADING_THICKNESS_RATIO = 1.35f

    private const val MAX_HEADING_CHARS = 45
    private const val MAX_THICK_HEADING_CHARS = 30
    private const val MAX_STANDALONE_HEADING_CHARS = 24
    private const val LONG_LINE_PUNCT_GUARD_CHARS = 12
    private const val GENEROUS_MARGIN_FRACTION = 0.20f

    private val CHAPTER_PATTERNS = listOf(
        Regex("""^第[一二三四五六七八九十百千万〇零0-9０-９]+[章話部節回幕編巻](?:[\s　].*)?$"""),
        Regex("""^(?:序章|終章|プロローグ|エピローグ|あとがき|目次|まえがき|はじめに|おわりに|解説)(?:[\s　].*)?$"""),
        Regex("""^其の.+$"""),
        Regex("""^(?:Chapter|Part)\s+\S+.*$""", RegexOption.IGNORE_CASE),
    )

    private val DIALOGUE_STARTS = setOf('「', '『', '（', '(', '“', '"', '〈', '《')
    private val SENTENCE_END_PUNCT = setOf('。', '、', '，', '．', ',', '.')

    /**
     * Detects chapters across [pages] (expected to be ordered `0 until pageCount` and already
     * stripped of running headers/footers).
     */
    fun detect(
        pages: List<OcrPageResult>,
        outline: List<PdfOutlineEntry> = emptyList(),
        direction: WritingDirection = WritingDirection.VERTICAL_RL,
        bookTitle: String? = null,
    ): List<DetectedChapter> {
        val pageCount = pages.size
        if (pageCount <= 0) return emptyList()

        // Tier 1: Valid PDF outline entries take priority.
        val fromOutline = detectFromOutline(outline, pageCount, bookTitle)
        if (fromOutline.isNotEmpty()) {
            return splitOversizedChapters(fromOutline)
        }

        // Tier 2: Heuristic chapter detection from OCR layout & text patterns.
        val fromHeuristics = detectFromHeuristics(pages, direction, bookTitle)
        if (fromHeuristics.isNotEmpty()) {
            return splitOversizedChapters(fromHeuristics)
        }

        // Tier 3: Clean ~20-page fallback chunks.
        return buildFallbackChunks(pageCount, bookTitle)
    }

    /** Returns true if [text] matches a known Japanese or English chapter title pattern. */
    fun matchesChapterPattern(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_HEADING_CHARS) return false
        return CHAPTER_PATTERNS.any { it.matches(trimmed) }
    }

    /** Returns true if [text] should be rejected as dialogue, a normal sentence, or a page number. */
    fun isDisqualifiedHeading(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_HEADING_CHARS) return true
        if (trimmed.first() in DIALOGUE_STARTS) return true
        if (OcrPostProcessor.ISOLATED_FOLIO_REGEX.matches(trimmed)) return true
        if (trimmed.length > LONG_LINE_PUNCT_GUARD_CHARS) {
            if (trimmed.last() in SENTENCE_END_PUNCT) return true
            if ('。' in trimmed || '、' in trimmed) return true
        }
        return false
    }

    private fun detectFromOutline(
        outline: List<PdfOutlineEntry>,
        pageCount: Int,
        bookTitle: String?,
    ): List<DetectedChapter> {
        if (outline.isEmpty()) return emptyList()
        val flat = outline.flatMap { it.flatten() }
            .filter { it.pageIndex in 0 until pageCount && it.title.isNotBlank() }
        if (flat.isEmpty()) return emptyList()

        // Keep earliest outline entry for each distinct start page, sorted by page index.
        val distinctByPage = LinkedHashMap<Int, PdfOutlineEntry>()
        for (entry in flat.sortedBy { it.pageIndex }) {
            distinctByPage.putIfAbsent(entry.pageIndex, entry)
        }
        val entries = distinctByPage.values.toList()
        val chapters = ArrayList<DetectedChapter>(entries.size + 1)

        if (entries.first().pageIndex > 0) {
            chapters.add(
                DetectedChapter(
                    title = bookTitle?.takeIf { it.isNotBlank() } ?: "はじめに",
                    startPage = 0,
                    endPage = entries.first().pageIndex,
                    startLineIndex = 0,
                    source = DetectedChapter.Source.OUTLINE,
                ),
            )
        }

        for (i in entries.indices) {
            val current = entries[i]
            val endPage = if (i + 1 < entries.size) entries[i + 1].pageIndex else pageCount
            if (endPage > current.pageIndex) {
                chapters.add(
                    DetectedChapter(
                        title = current.title.trim(),
                        startPage = current.pageIndex,
                        endPage = endPage,
                        startLineIndex = 0,
                        source = DetectedChapter.Source.OUTLINE,
                    ),
                )
            }
        }
        return chapters
    }

    private data class HeadingHit(
        val pageIndex: Int,
        val lineIndex: Int,
        val title: String,
    )

    private fun detectFromHeuristics(
        pages: List<OcrPageResult>,
        direction: WritingDirection,
        bookTitle: String?,
    ): List<DetectedChapter> {
        val medianThickness = computeMedianBodyThickness(pages, direction)
        val hits = ArrayList<HeadingHit>()

        for (pagePos in pages.indices) {
            val page = pages[pagePos]
            val lines = page.lines
            if (lines.isEmpty()) continue
            val prevWasBlank = pagePos > 0 && pages[pagePos - 1].lines.isEmpty()

            var firstHitOnPage: HeadingHit? = null
            var lastHitLineIdx = -2
            var combinedTitle = StringBuilder()

            for (lineIdx in lines.indices) {
                val line = lines[lineIdx]
                val trimmed = line.text.trim()
                if (isDisqualifiedHeading(trimmed)) continue

                val isTitleClass = line.layoutClass == NdlLayoutClass.LINE_TITLE
                val matchesPattern = matchesChapterPattern(trimmed)
                val thickness = lineThickness(line, direction)
                val isLargeFont = medianThickness > 0f &&
                    thickness >= medianThickness * HEADING_THICKNESS_RATIO &&
                    trimmed.length <= MAX_THICK_HEADING_CHARS
                val isStandalone = isStandaloneHeading(
                    page = page,
                    lineIndex = lineIdx,
                    trimmed = trimmed,
                    prevWasBlank = prevWasBlank,
                    medianThickness = medianThickness,
                    direction = direction,
                )

                if (isTitleClass || matchesPattern || isLargeFont || isStandalone) {
                    if (firstHitOnPage == null) {
                        firstHitOnPage = HeadingHit(page.pageIndex, lineIdx, trimmed)
                        combinedTitle = StringBuilder(trimmed)
                        lastHitLineIdx = lineIdx
                    } else if (lineIdx == lastHitLineIdx + 1 && combinedTitle.length + trimmed.length + 1 <= MAX_HEADING_CHARS) {
                        // Combine consecutive title lines (e.g. "第一章" + "始まりの朝") into one heading.
                        combinedTitle.append(' ').append(trimmed)
                        lastHitLineIdx = lineIdx
                    }
                }
            }

            if (firstHitOnPage != null) {
                hits.add(firstHitOnPage.copy(title = combinedTitle.toString()))
            }
        }

        if (hits.isEmpty()) return emptyList()

        val pageCount = pages.size
        val chapters = ArrayList<DetectedChapter>(hits.size + 1)
        // Also when the first page starts with text and its heading comes later: a chapter of no whole
        // page, which only gets the lines before that heading.
        if (hits.first().pageIndex > 0 || hits.first().lineIndex > 0) {
            chapters.add(
                DetectedChapter(
                    title = bookTitle?.takeIf { it.isNotBlank() } ?: "はじめに",
                    startPage = 0,
                    endPage = hits.first().pageIndex,
                    startLineIndex = 0,
                    source = DetectedChapter.Source.HEURISTIC,
                ),
            )
        }
        for (i in hits.indices) {
            val hit = hits[i]
            val endPage = if (i + 1 < hits.size) hits[i + 1].pageIndex else pageCount
            if (endPage > hit.pageIndex) {
                chapters.add(
                    DetectedChapter(
                        title = hit.title,
                        startPage = hit.pageIndex,
                        endPage = endPage,
                        startLineIndex = hit.lineIndex,
                        source = DetectedChapter.Source.HEURISTIC,
                    ),
                )
            }
        }
        return chapters
    }

    private fun isStandaloneHeading(
        page: OcrPageResult,
        lineIndex: Int,
        trimmed: String,
        prevWasBlank: Boolean,
        medianThickness: Float,
        direction: WritingDirection,
    ): Boolean {
        if (trimmed.isEmpty() || trimmed.length > MAX_STANDALONE_HEADING_CHARS) return false
        if (trimmed.last() in SENTENCE_END_PUNCT) return false
        val lines = page.lines
        // Whole separator page containing only 1-2 short non-sentence lines (and no body text).
        if (lines.size <= 2 && lines.all {
                val t = it.text.trim()
                t.isNotEmpty() && t.length <= MAX_STANDALONE_HEADING_CHARS && t.last() !in SENTENCE_END_PUNCT
            }
        ) {
            return lineIndex == 0
        }
        // First short line immediately following a blank separator page.
        if (lineIndex == 0 && prevWasBlank) {
            return true
        }
        // First line preceded by generous whitespace and separated from following body text.
        if (lineIndex == 0 && lines.size >= 2 && medianThickness > 0f) {
            val line = lines[0]
            val next = lines[1]
            val leadingSpaceOk = when (direction) {
                WritingDirection.VERTICAL_RL ->
                    page.pageWidth > 0 && (page.pageWidth - line.x2) >= page.pageWidth * GENEROUS_MARGIN_FRACTION
                WritingDirection.HORIZONTAL_TB ->
                    page.pageHeight > 0 && line.y1 >= page.pageHeight * GENEROUS_MARGIN_FRACTION
            }
            val gapAfter = when (direction) {
                WritingDirection.VERTICAL_RL -> (line.x1 - next.x2).toFloat()
                WritingDirection.HORIZONTAL_TB -> (next.y1 - line.y2).toFloat()
            }
            if (leadingSpaceOk && gapAfter >= medianThickness * 2.0f) {
                return true
            }
        }
        return false
    }

    private fun computeMedianBodyThickness(
        pages: List<OcrPageResult>,
        direction: WritingDirection,
    ): Float {
        val body = pages.flatMap { page ->
            page.lines
                .filter { it.layoutClass == NdlLayoutClass.LINE_MAIN }
                .map { lineThickness(it, direction) }
                .filter { it > 0f }
        }.ifEmpty {
            pages.flatMap { page ->
                page.lines.map { lineThickness(it, direction) }.filter { it > 0f }
            }
        }
        if (body.isEmpty()) return 0f
        val sorted = body.sorted()
        return sorted[sorted.size / 2]
    }

    private fun lineThickness(line: OcrLine, direction: WritingDirection): Float =
        if (direction == WritingDirection.VERTICAL_RL) line.width.toFloat() else line.height.toFloat()

    private fun buildFallbackChunks(pageCount: Int, bookTitle: String?): List<DetectedChapter> {
        if (pageCount <= FALLBACK_CHUNK_PAGES) {
            return listOf(
                DetectedChapter(
                    title = bookTitle?.takeIf { it.isNotBlank() } ?: "Part 1",
                    startPage = 0,
                    endPage = pageCount,
                    startLineIndex = 0,
                    source = DetectedChapter.Source.FALLBACK,
                ),
            )
        }
        val chunks = ArrayList<DetectedChapter>()
        var start = 0
        var part = 1
        while (start < pageCount) {
            val end = minOf(start + FALLBACK_CHUNK_PAGES, pageCount)
            chunks.add(
                DetectedChapter(
                    title = "Part $part",
                    startPage = start,
                    endPage = end,
                    startLineIndex = 0,
                    source = DetectedChapter.Source.FALLBACK,
                ),
            )
            start = end
            part++
        }
        return chunks
    }

    /** Splits any chapter exceeding [MAX_CHAPTER_PAGES] into balanced sub-chunks (`Part 2`, ...). */
    fun splitOversizedChapters(
        chapters: List<DetectedChapter>,
        maxPages: Int = MAX_CHAPTER_PAGES,
    ): List<DetectedChapter> {
        val out = ArrayList<DetectedChapter>(chapters.size)
        for (chapter in chapters) {
            val len = chapter.pageCount
            if (len <= maxPages) {
                out.add(chapter)
                continue
            }
            val parts = ceil(len.toDouble() / maxPages.toDouble()).toInt().coerceAtLeast(2)
            val baseSize = len / parts
            val remainder = len % parts
            var cursor = chapter.startPage
            for (partIdx in 0 until parts) {
                val partLen = baseSize + if (partIdx < remainder) 1 else 0
                val end = cursor + partLen
                val title = if (partIdx == 0) {
                    chapter.title
                } else {
                    "${chapter.title} (Part ${partIdx + 1})"
                }
                out.add(
                    DetectedChapter(
                        title = title,
                        startPage = cursor,
                        endPage = end,
                        startLineIndex = if (partIdx == 0) chapter.startLineIndex else 0,
                        source = chapter.source,
                    ),
                )
                cursor = end
            }
        }
        return out
    }
}

package app.honmani.reader.data.ocr

import app.honmani.reader.data.writeAtomically
import app.honmani.reader.lookup.JapaneseText
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Inline run inside an OCR-generated paragraph or heading. */
@Serializable
sealed interface OcrInline {
    @Serializable
    @SerialName("text")
    data class Text(val text: String) : OcrInline

    @Serializable
    @SerialName("ruby")
    data class Ruby(val base: String, val reading: String) : OcrInline
}

/** A text line after post-processing and high-confidence furigana attachment. */
data class ProcessedLine(
    val line: OcrLine,
    val inlines: List<OcrInline>,
) {
    val plainText: String
        get() = buildString {
            for (inline in inlines) {
                when (inline) {
                    is OcrInline.Text -> append(inline.text)
                    is OcrInline.Ruby -> append(inline.base)
                }
            }
        }
}

/** A page after header/footer stripping, reading-order sorting, and ruby attachment. */
data class ProcessedPage(
    val pageIndex: Int,
    val pageWidth: Int,
    val pageHeight: Int,
    val lines: List<ProcessedLine>,
    val figures: List<OcrFigureRef>,
)

/**
 * Document-level OCR post-processing:
 * - Writing direction detection (`VERTICAL_RL` vs `HORIZONTAL_TB`)
 * - Automatic `block_pillar` / `block_folio` removal
 * - Cross-page running header, footer, and page-number stripping
 * - High-confidence furigana (`block_rubi`) reconstruction with stray-ruby filtering
 * - Figure cropping & cover JPEG encoding
 */
object OcrPostProcessor {
    const val DEFAULT_MARGIN_BAND_FRACTION = 0.12f
    const val MIN_FIGURE_SIDE_PX = 32
    const val DEFAULT_COVER_MAX_DIMENSION = 1200

    private val DIGIT_RUN_REGEX = Regex("[0-9０-９]+")
    private val WHITESPACE_RUN_REGEX = Regex("[\\s\\u3000]+")
    internal val ISOLATED_FOLIO_REGEX = Regex("""^\s*[-—–―・･·•]?\s*[0-9０-９]+\s*[-—–―・･·•]?\s*$""")

    private const val VERTICAL_ASPECT_MIN = 1.15f
    private const val HORIZONTAL_ASPECT_MAX = 0.85f
    private const val REPEATED_PAGE_RATIO = 0.35f
    private const val REPEATED_MIN_PAGES_FOR_RATIO = 4
    private const val REPEATED_MIN_PAGES_ABSOLUTE = 3

    /**
     * Infers the dominant writing direction from median aspect ratios (`height / width`) of
     * `line_main` boxes across [pages] (falling back to all text lines if no `line_main` exists).
     */
    fun detectWritingDirection(pages: List<OcrPageResult>): WritingDirection {
        val mainLines = pages.flatMap { page ->
            page.lines.filter { it.layoutClass == NdlLayoutClass.LINE_MAIN && it.width > 0 && it.height > 0 }
        }
        val candidates = mainLines.ifEmpty {
            pages.flatMap { page -> page.lines.filter { it.width > 0 && it.height > 0 } }
        }
        if (candidates.isEmpty()) return WritingDirection.VERTICAL_RL

        val aspects = candidates.map { it.height.toFloat() / it.width.toFloat() }.sorted()
        val median = aspects[aspects.size / 2]
        return when {
            median >= VERTICAL_ASPECT_MIN -> WritingDirection.VERTICAL_RL
            median <= HORIZONTAL_ASPECT_MAX -> WritingDirection.HORIZONTAL_TB
            else -> {
                val verticalCount = candidates.count { it.height >= it.width }
                if (verticalCount * 2 >= candidates.size) {
                    WritingDirection.VERTICAL_RL
                } else {
                    WritingDirection.HORIZONTAL_TB
                }
            }
        }
    }

    /**
     * Strips:
     * 1. `block_pillar` and `block_folio` boxes anywhere on the page.
     * 2. Isolated numeric/folio lines inside the top or bottom margin bands (~12% height).
     * 3. Repeated running headers/footers in margin bands (normalized with digits -> `#`)
     *    appearing on `>= 35%` of pages (when `pageCount >= 4`) or on `>= 3` pages.
     */
    fun stripHeadersAndFooters(
        pages: List<OcrPageResult>,
        marginBandFraction: Float = DEFAULT_MARGIN_BAND_FRACTION,
    ): List<OcrPageResult> {
        if (pages.isEmpty()) return pages
        val pageCount = pages.size

        // First pass: count distinct pages on which each normalized margin-band line appears.
        val bandKeyPages = HashMap<Pair<MarginBand, String>, HashSet<Int>>()
        for (page in pages) {
            for (line in page.lines) {
                if (line.layoutClass?.isHeaderFooterBlock == true) continue
                val band = marginBandOf(line, page.pageHeight, marginBandFraction) ?: continue
                val key = normalizeRunningText(line.text)
                if (key.isEmpty()) continue
                bandKeyPages.getOrPut(band to key) { HashSet() }.add(page.pageIndex)
            }
        }

        val repeatedKeys = HashSet<Pair<MarginBand, String>>()
        for ((bandKey, pageIndices) in bandKeyPages) {
            val count = pageIndices.size
            val meetsRatio = pageCount >= REPEATED_MIN_PAGES_FOR_RATIO &&
                (count.toFloat() / pageCount.toFloat()) >= REPEATED_PAGE_RATIO
            if (count >= REPEATED_MIN_PAGES_ABSOLUTE || meetsRatio) {
                repeatedKeys.add(bandKey)
            }
        }

        return pages.map { page ->
            val filteredLines = page.lines.filter { line ->
                if (line.layoutClass?.isHeaderFooterBlock == true) return@filter false
                val band = marginBandOf(line, page.pageHeight, marginBandFraction)
                if (band != null) {
                    if (ISOLATED_FOLIO_REGEX.matches(line.text)) return@filter false
                    val key = normalizeRunningText(line.text)
                    if (key.isNotEmpty() && (band to key) in repeatedKeys) return@filter false
                }
                true
            }
            page.copy(lines = filteredLines)
        }
    }

    /**
     * Attaches high-confidence `block_rubi` boxes to matching kanji runs inside [mainLines] as
     * [OcrInline.Ruby] spans. Stray, ambiguous, or non-kana ruby boxes are silently dropped without
     * modifying the main text.
     */
    fun attachRuby(
        mainLines: List<OcrLine>,
        rubyBoxes: List<OcrLine>,
        direction: WritingDirection,
    ): List<ProcessedLine> {
        if (mainLines.isEmpty()) return emptyList()
        if (rubyBoxes.isEmpty()) {
            return mainLines.map { ProcessedLine(it, listOf(OcrInline.Text(it.text))) }
        }

        val kanjiRunsPerLine = mainLines.map { findKanjiRuns(it.text) }
        // lineIndex -> map of IntRange (kanji run) -> list of candidate ruby readings
        val claims = HashMap<Int, HashMap<IntRange, MutableList<String>>>()

        for (ruby in rubyBoxes) {
            val reading = ruby.text.replace(WHITESPACE_RUN_REGEX, "")
            if (!isKanaReading(reading)) continue
            if (ruby.width <= 0 || ruby.height <= 0) continue

            val candidates = ArrayList<Pair<Int, Float>>()
            for (lineIdx in mainLines.indices) {
                val main = mainLines[lineIdx]
                if (main.width <= 0 || main.height <= 0 || main.text.isBlank()) continue
                val score = rubyAlignmentDistance(main, ruby, direction) ?: continue
                candidates.add(lineIdx to score)
            }
            if (candidates.isEmpty()) continue
            candidates.sortBy { it.second }

            // Drop if ambiguous between two nearly equidistant lines.
            if (candidates.size >= 2) {
                val bestDist = candidates[0].second
                val secondDist = candidates[1].second
                if (secondDist <= bestDist * 1.3f + 2f) continue
            }

            val targetLineIdx = candidates[0].first
            val main = mainLines[targetLineIdx]
            val runs = kanjiRunsPerLine[targetLineIdx]
            if (runs.isEmpty()) continue

            val matchedRun = matchSingleKanjiRun(main, ruby, runs, reading, direction) ?: continue
            claims.getOrPut(targetLineIdx) { HashMap() }
                .getOrPut(matchedRun) { ArrayList() }
                .add(reading)
        }

        return mainLines.mapIndexed { idx, line ->
            val lineClaims = claims[idx]
            if (lineClaims.isNullOrEmpty()) {
                ProcessedLine(line, listOf(OcrInline.Text(line.text)))
            } else {
                // Only apply unambiguous 1-to-1 kanji-run -> ruby claims.
                val accepted = lineClaims
                    .filterValues { it.size == 1 }
                    .mapValues { it.value.first() }
                    .entries
                    .sortedBy { it.key.first }
                ProcessedLine(line, buildInlinesWithRuby(line.text, accepted))
            }
        }
    }

    /**
     * Runs full post-processing across [pages]: strips headers/footers/pillars/folios, orders
     * lines on each page via [ReadingOrder], and attaches high-confidence ruby spans.
     */
    fun processPages(
        pages: List<OcrPageResult>,
        direction: WritingDirection = detectWritingDirection(pages),
        marginBandFraction: Float = DEFAULT_MARGIN_BAND_FRACTION,
    ): List<ProcessedPage> {
        val cleaned = stripHeadersAndFooters(pages, marginBandFraction)
        return cleaned.map { page ->
            val orderedLines = ReadingOrder.reorder(page.lines, direction) { idx, line ->
                ReadingBox(idx, line.x1, line.y1, line.x2, line.y2)
            }
            val orderedFigures = ReadingOrder.reorder(page.figures, direction) { idx, fig ->
                ReadingBox(idx, fig.x1, fig.y1, fig.x2, fig.y2)
            }
            val processedLines = attachRuby(orderedLines, page.rubyBoxes, direction)
            ProcessedPage(
                pageIndex = page.pageIndex,
                pageWidth = page.pageWidth,
                pageHeight = page.pageHeight,
                lines = processedLines,
                figures = orderedFigures,
            )
        }
    }

    /**
     * Crops `block_fig` and `block_chart` detections from [pageImage], encodes each as JPEG,
     * and writes them atomically into [figuresDir].
     */
    fun cropFigures(
        pageImage: RgbImage,
        detections: List<LayoutDetection>,
        pageIndex: Int,
        figuresDir: File,
        quality: Int = 85,
    ): List<OcrFigureRef> {
        val figDets = detections.filter {
            it.layoutClass.isFigure &&
                it.width >= MIN_FIGURE_SIDE_PX &&
                it.height >= MIN_FIGURE_SIDE_PX
        }
        if (figDets.isEmpty()) return emptyList()
        figuresDir.mkdirs()

        return figDets.mapIndexed { idx, det ->
            val crop = pageImage.crop(det.x1, det.y1, det.width, det.height)
            val jpeg = PlatformImages.encodeJpeg(crop, quality)
            val fileName = "fig-p${pageIndex + 1}-${idx + 1}.jpg"
            val target = File(figuresDir, fileName)
            writeAtomically(target) { tmp -> tmp.writeBytes(jpeg) }
            OcrFigureRef(
                fileName = fileName,
                x1 = det.x1,
                y1 = det.y1,
                x2 = det.x2,
                y2 = det.y2,
                width = crop.width,
                height = crop.height,
            )
        }
    }

    /** Encodes a cover JPEG from [pageImage], downscaling if the longest edge exceeds [maxDimension]. */
    fun encodeCover(
        pageImage: RgbImage,
        maxDimension: Int = DEFAULT_COVER_MAX_DIMENSION,
        quality: Int = 85,
    ): ByteArray {
        val longest = maxOf(pageImage.width, pageImage.height)
        val scaled = if (maxDimension > 0 && longest > maxDimension) {
            val scale = maxDimension.toFloat() / longest.toFloat()
            val targetW = (pageImage.width * scale).roundToInt().coerceAtLeast(1)
            val targetH = (pageImage.height * scale).roundToInt().coerceAtLeast(1)
            pageImage.resizeBilinear(targetW, targetH)
        } else {
            pageImage
        }
        return PlatformImages.encodeJpeg(scaled, quality)
    }

    /**
     * Converts a slice of processed lines and figures into [OcrEpubBlock]s, joining wrapped body
     * lines into readable paragraphs while preserving ruby spans, headings, and figure positions.
     */
    fun assembleBlocks(
        pages: List<ProcessedPage>,
        direction: WritingDirection,
        chapterHeading: String?,
        skipFirstHeadingText: Boolean = false,
    ): List<OcrEpubBlock> {
        val blocks = ArrayList<OcrEpubBlock>()
        if (!chapterHeading.isNullOrBlank()) {
            blocks.add(OcrEpubBlock.Heading(level = 1, inlines = listOf(OcrInline.Text(chapterHeading))))
        }

        val paragraphBuffer = ArrayList<OcrInline>()
        // The heading's lines still to come: "第一章" and "始まりの朝" make one heading.
        var headingLeft = chapterHeading?.trim().orEmpty().takeIf { skipFirstHeadingText }.orEmpty()

        fun flushParagraph() {
            if (paragraphBuffer.isEmpty()) return
            blocks.add(OcrEpubBlock.Paragraph(coalesceTextInlines(paragraphBuffer)))
            paragraphBuffer.clear()
        }

        for (page in pages) {
            val items = ArrayList<PageItem>(page.lines.size + page.figures.size)
            for (line in page.lines) {
                items.add(PageItem.TextLine(line))
            }
            for (fig in page.figures) {
                items.add(PageItem.FigureItem(fig))
            }
            val orderedItems = ReadingOrder.reorder(items, direction) { idx, item ->
                when (item) {
                    is PageItem.TextLine -> ReadingBox(idx, item.line.line.x1, item.line.line.y1, item.line.line.x2, item.line.line.y2)
                    is PageItem.FigureItem -> ReadingBox(idx, item.figure.x1, item.figure.y1, item.figure.x2, item.figure.y2)
                }
            }

            var prevLine: ProcessedLine? = null
            for (item in orderedItems) {
                when (item) {
                    is PageItem.FigureItem -> {
                        flushParagraph()
                        blocks.add(OcrEpubBlock.Figure(item.figure.fileName))
                        prevLine = null
                    }
                    is PageItem.TextLine -> {
                        val processed = item.line
                        val trimmed = processed.plainText.trim()
                        if (trimmed.isEmpty()) continue

                        if (headingLeft.isNotEmpty() && (trimmed == headingLeft || headingLeft.startsWith("$trimmed "))) {
                            headingLeft = headingLeft.removePrefix(trimmed).trimStart()
                            prevLine = null
                            continue
                        }

                        if (processed.line.layoutClass == NdlLayoutClass.LINE_TITLE) {
                            flushParagraph()
                            blocks.add(OcrEpubBlock.Heading(level = 2, inlines = processed.inlines))
                            prevLine = null
                            continue
                        }

                        if (shouldStartNewParagraph(prevLine, processed, direction)) {
                            flushParagraph()
                        }
                        paragraphBuffer.addAll(processed.inlines)
                        prevLine = processed
                    }
                }
            }
        }
        flushParagraph()
        return blocks
    }

    private sealed interface PageItem {
        data class TextLine(val line: ProcessedLine) : PageItem
        data class FigureItem(val figure: OcrFigureRef) : PageItem
    }

    private fun shouldStartNewParagraph(
        prev: ProcessedLine?,
        curr: ProcessedLine,
        direction: WritingDirection,
    ): Boolean {
        if (prev == null) return false
        val currText = curr.plainText
        val trimmed = currText.trimStart()
        if (currText.startsWith('\u3000') || trimmed.startsWith('「') || trimmed.startsWith('『') || trimmed.startsWith('（')) {
            return true
        }
        val prevTrimmed = prev.plainText.trimEnd()
        if (prevTrimmed.endsWith('」') || prevTrimmed.endsWith('』')) {
            return true
        }
        // Check for a noticeable indentation or large inter-line pitch gap.
        val prevThickness = if (direction == WritingDirection.VERTICAL_RL) prev.line.width else prev.line.height
        val gap = if (direction == WritingDirection.VERTICAL_RL) {
            abs(prev.line.centerX - curr.line.centerX)
        } else {
            abs(curr.line.centerY - prev.line.centerY)
        }
        if (prevThickness > 0 && gap > prevThickness * 2.5f) {
            return true
        }
        if (prevTrimmed.endsWith('。') || prevTrimmed.endsWith('！') || prevTrimmed.endsWith('？')) {
            // If the previous line was significantly shorter than the current line, it ended a paragraph.
            val prevLength = if (direction == WritingDirection.VERTICAL_RL) prev.line.height else prev.line.width
            val currLength = if (direction == WritingDirection.VERTICAL_RL) curr.line.height else curr.line.width
            if (currLength > 0 && prevLength < currLength * 0.78f) {
                return true
            }
        }
        return false
    }

    private fun coalesceTextInlines(inlines: List<OcrInline>): List<OcrInline> {
        val out = ArrayList<OcrInline>(inlines.size)
        val pendingText = StringBuilder()
        fun flushText() {
            if (pendingText.isNotEmpty()) {
                out.add(OcrInline.Text(pendingText.toString()))
                pendingText.setLength(0)
            }
        }
        for (inline in inlines) {
            when (inline) {
                is OcrInline.Text -> pendingText.append(inline.text)
                is OcrInline.Ruby -> {
                    flushText()
                    out.add(inline)
                }
            }
        }
        flushText()
        return out
    }

    private enum class MarginBand { TOP, BOTTOM }

    private fun marginBandOf(line: OcrLine, pageHeight: Int, fraction: Float): MarginBand? {
        if (pageHeight <= 0) return null
        val topLimit = pageHeight * fraction
        val bottomLimit = pageHeight * (1f - fraction)
        return when {
            line.centerY <= topLimit -> MarginBand.TOP
            line.centerY >= bottomLimit -> MarginBand.BOTTOM
            else -> null
        }
    }

    internal fun normalizeRunningText(text: String): String =
        text.replace(DIGIT_RUN_REGEX, "#")
            .replace(WHITESPACE_RUN_REGEX, " ")
            .trim()

    private fun isKanaReading(text: String): Boolean {
        if (text.isEmpty()) return false
        var hasKana = false
        for (c in text) {
            when {
                JapaneseText.isKana(c) -> hasKana = true
                c == 'ー' || c == '・' || c == 'ゝ' || c == 'ゞ' || c == 'ヽ' || c == 'ヾ' -> {}
                else -> return false
            }
        }
        return hasKana
    }

    private fun rubyAlignmentDistance(
        main: OcrLine,
        ruby: OcrLine,
        direction: WritingDirection,
    ): Float? {
        return when (direction) {
            WritingDirection.VERTICAL_RL -> {
                // Ruby must be smaller in width and sit immediately to the RIGHT of the vertical line.
                if (ruby.width > main.width * 0.85f) return null
                if (ruby.centerX <= main.centerX) return null
                if (ruby.x1 < main.x1 + main.width * 0.3f) return null
                val gap = (ruby.x1 - main.x2).toFloat()
                if (gap > main.width * 0.9f) return null
                val overlapY = minOf(main.y2, ruby.y2) - maxOf(main.y1, ruby.y1)
                if (overlapY < ruby.height * 0.6f) return null
                gap.coerceAtLeast(0f) + abs(ruby.centerX - (main.x2 + ruby.width * 0.5f)) * 0.25f
            }
            WritingDirection.HORIZONTAL_TB -> {
                // Ruby must be smaller in height and sit immediately ABOVE the horizontal line.
                if (ruby.height > main.height * 0.85f) return null
                if (ruby.centerY >= main.centerY) return null
                if (ruby.y2 > main.y2 - main.height * 0.3f) return null
                val gap = (main.y1 - ruby.y2).toFloat()
                if (gap > main.height * 0.9f) return null
                val overlapX = minOf(main.x2, ruby.x2) - maxOf(main.x1, ruby.x1)
                if (overlapX < ruby.width * 0.6f) return null
                gap.coerceAtLeast(0f) + abs(ruby.centerY - (main.y1 - ruby.height * 0.5f)) * 0.25f
            }
        }
    }

    private fun findKanjiRuns(text: String): List<IntRange> {
        val runs = ArrayList<IntRange>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (isKanjiRunChar(cp, hasPrecedingKanji = false)) {
                val start = i
                i += charCount
                while (i < text.length) {
                    val nextCp = text.codePointAt(i)
                    val nextLen = Character.charCount(nextCp)
                    if (isKanjiRunChar(nextCp, hasPrecedingKanji = true)) {
                        i += nextLen
                    } else {
                        break
                    }
                }
                runs.add(start until i)
            } else {
                i += charCount
            }
        }
        return runs
    }

    private fun isKanjiRunChar(codePoint: Int, hasPrecedingKanji: Boolean): Boolean {
        if (JapaneseText.isKanji(codePoint)) return true
        return hasPrecedingKanji && (codePoint == '々'.code || codePoint == 'ヶ'.code || codePoint == 'ヵ'.code)
    }

    private fun matchSingleKanjiRun(
        main: OcrLine,
        ruby: OcrLine,
        runs: List<IntRange>,
        reading: String,
        direction: WritingDirection,
    ): IntRange? {
        val textLen = main.text.length
        if (textLen == 0) return null

        val fracStart: Float
        val fracEnd: Float
        if (direction == WritingDirection.VERTICAL_RL) {
            val h = main.height.coerceAtLeast(1).toFloat()
            fracStart = ((ruby.y1 - main.y1).toFloat() / h).coerceIn(0f, 1f)
            fracEnd = ((ruby.y2 - main.y1).toFloat() / h).coerceIn(0f, 1f)
        } else {
            val w = main.width.coerceAtLeast(1).toFloat()
            fracStart = ((ruby.x1 - main.x1).toFloat() / w).coerceIn(0f, 1f)
            fracEnd = ((ruby.x2 - main.x1).toFloat() / w).coerceIn(0f, 1f)
        }
        if (fracEnd <= fracStart) return null

        // Where each character begins along the line; a short number stands in the room of one.
        val shares = if (direction == WritingDirection.VERTICAL_RL) UprightNumbers.shares(main.text) else FloatArray(textLen) { 1f }
        val starts = FloatArray(textLen + 1)
        for (i in 0 until textLen) starts[i + 1] = starts[i] + shares[i]
        val charStart = fracStart * starts[textLen]
        val charEnd = fracEnd * starts[textLen]
        val tolerance = 0.35f

        val overlapping = runs.filter { run ->
            val runStart = starts[run.first]
            val runEnd = starts[run.last + 1]
            minOf(charEnd + tolerance, runEnd) > maxOf(charStart - tolerance, runStart)
        }
        if (overlapping.size != 1) return null

        val run = overlapping[0]
        val runLen = run.last - run.first + 1
        val spanChars = (charEnd - charStart).coerceAtLeast(0.5f)
        if (spanChars > runLen * 2.5f + 2f) return null
        if (reading.length !in 1..(runLen * 5 + 2)) return null
        return run
    }

    private fun buildInlinesWithRuby(
        text: String,
        accepted: List<Map.Entry<IntRange, String>>,
    ): List<OcrInline> {
        val out = ArrayList<OcrInline>(accepted.size * 2 + 1)
        var cursor = 0
        for ((range, reading) in accepted) {
            if (range.first < cursor || range.last >= text.length) continue
            if (range.first > cursor) {
                out.add(OcrInline.Text(text.substring(cursor, range.first)))
            }
            out.add(OcrInline.Ruby(base = text.substring(range.first, range.last + 1), reading = reading))
            cursor = range.last + 1
        }
        if (cursor < text.length) {
            out.add(OcrInline.Text(text.substring(cursor)))
        }
        return out
    }
}

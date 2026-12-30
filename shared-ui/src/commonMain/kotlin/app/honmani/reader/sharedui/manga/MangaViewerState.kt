/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaEdgeTaps
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.manga.MangaSeriesSummary
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.manga_continue
import app.honmani.reader.sharedui.resources.manga_mode_continuous
import app.honmani.reader.sharedui.resources.manga_mode_continuous_short
import app.honmani.reader.sharedui.resources.manga_mode_ltr
import app.honmani.reader.sharedui.resources.manga_mode_ltr_short
import app.honmani.reader.sharedui.resources.manga_mode_rtl
import app.honmani.reader.sharedui.resources.manga_mode_rtl_short
import app.honmani.reader.sharedui.resources.manga_mode_snap
import app.honmani.reader.sharedui.resources.manga_mode_snap_short
import app.honmani.reader.sharedui.resources.manga_mode_spread
import app.honmani.reader.sharedui.resources.manga_mode_spread_short
import app.honmani.reader.sharedui.resources.manga_source_ai
import app.honmani.reader.sharedui.resources.manga_source_manga_ocr
import app.honmani.reader.sharedui.resources.manga_source_mokuro
import app.honmani.reader.sharedui.resources.manga_source_ndlocr
import app.honmani.reader.sharedui.resources.manga_start_reading
import kotlin.math.abs
import org.jetbrains.compose.resources.StringResource

/** Logical directional arrow key used for desktop manga navigation. */
enum class MangaArrowKey {
    LEFT,
    RIGHT,
    UP,
    DOWN,
}

/** End-of-chapter resolution for the manga viewer. */
sealed interface ChapterEndState {
    /** Another downloaded chapter follows the current one in series order. */
    data class NextChapterAvailable(val chapter: MangaChapter) : ChapterEndState

    /** No further downloaded chapters remain on this device. */
    data object NoMoreDownloadedChapters : ChapterEndState
}

/** A point of a page: shares of its width and height. */
data class PageSpot(val pageIndex: Int, val x: Float, val y: Float) {
    val isOnPage: Boolean get() = x in 0f..1f && y in 0f..1f

    /** The same place for a finger. */
    fun isNear(other: PageSpot) = pageIndex == other.pageIndex && abs(x - other.x) < 0.04f && abs(y - other.y) < 0.03f
}

/** A tap this close to a text (in widths of the page, unmagnified: about 8 dp) means the text. */
internal const val NEAR_TEXT = 0.02f

/**
 * Pure state and navigation helpers for all 5 [MangaReadingMode]s, bubble context extraction,
 * engine labels, and end-of-chapter detection.
 */
object MangaViewerState {
    /** True when the mode advances pages right-to-left horizontally. */
    fun isRtlHorizontal(mode: MangaReadingMode): Boolean =
        mode == MangaReadingMode.RTL_PAGED || mode == MangaReadingMode.DOUBLE_SPREAD

    /** True when the mode lays out pages vertically. */
    fun isVertical(mode: MangaReadingMode): Boolean =
        mode == MangaReadingMode.CONTINUOUS_VERTICAL || mode == MangaReadingMode.VERTICAL_SNAP

    /** Neither has single pages to go through in parts. */
    fun isContinuousOrPair(mode: MangaReadingMode): Boolean =
        mode == MangaReadingMode.CONTINUOUS_VERTICAL || mode == MangaReadingMode.DOUBLE_SPREAD

    /** The button that opens [next]: nothing to continue in a series not begun yet. */
    fun continueLabel(summary: MangaSeriesSummary, next: MangaChapter): StringResource =
        if (summary.readCount == 0 && next.status == MangaReadStatus.UNREAD) Res.string.manga_start_reading else Res.string.manga_continue

    /** Human-readable label for a [MangaReadingMode]. */
    fun readingModeLabel(mode: MangaReadingMode): StringResource = when (mode) {
        MangaReadingMode.RTL_PAGED -> Res.string.manga_mode_rtl
        MangaReadingMode.LTR_PAGED -> Res.string.manga_mode_ltr
        MangaReadingMode.DOUBLE_SPREAD -> Res.string.manga_mode_spread
        MangaReadingMode.CONTINUOUS_VERTICAL -> Res.string.manga_mode_continuous
        MangaReadingMode.VERTICAL_SNAP -> Res.string.manga_mode_snap
    }

    /** Compact badge label for a [MangaReadingMode]. */
    fun readingModeShortLabel(mode: MangaReadingMode): StringResource = when (mode) {
        MangaReadingMode.RTL_PAGED -> Res.string.manga_mode_rtl_short
        MangaReadingMode.LTR_PAGED -> Res.string.manga_mode_ltr_short
        MangaReadingMode.DOUBLE_SPREAD -> Res.string.manga_mode_spread_short
        MangaReadingMode.CONTINUOUS_VERTICAL -> Res.string.manga_mode_continuous_short
        MangaReadingMode.VERTICAL_SNAP -> Res.string.manga_mode_snap_short
    }

    /** Human-readable badge label for a [MangaOcrSource]. */
    fun ocrSourceLabel(source: MangaOcrSource): StringResource = when (source) {
        MangaOcrSource.MOKURO -> Res.string.manga_source_mokuro
        MangaOcrSource.LOCAL_MANGA_OCR -> Res.string.manga_source_manga_ocr
        MangaOcrSource.LOCAL_NDL_OCR -> Res.string.manga_source_ndlocr
        MangaOcrSource.AI_VISION -> Res.string.manga_source_ai
    }

    /**
     * How a series is shown: two pages next to each other only on a screen wider than high, if the reader wants that;
     * single pages become pairs there with [pairSideways].
     */
    fun shownMode(chosen: MangaReadingMode, pairOnlyWide: Boolean, pairSideways: Boolean, wide: Boolean): MangaReadingMode = when {
        chosen == MangaReadingMode.DOUBLE_SPREAD && pairOnlyWide && !wide -> MangaReadingMode.RTL_PAGED
        chosen == MangaReadingMode.RTL_PAGED && pairSideways && wide -> MangaReadingMode.DOUBLE_SPREAD
        else -> chosen
    }

    /** Which way a tap at these shares of the width and height turns the page; null: it does not. */
    fun edgeTurn(taps: MangaEdgeTaps, mode: MangaReadingMode, normalizedX: Float, normalizedY: Float): PageTurnDirection? = when {
        isVertical(mode) || taps == MangaEdgeTaps.OFF -> null
        taps == MangaEdgeTaps.BANDS && bandTurn(normalizedY) != null -> bandTurn(normalizedY)
        !MangaGestureMath.isEdge(normalizedX) -> null
        taps == MangaEdgeTaps.ONWARD || (normalizedX < 0.5f) == isRtlHorizontal(mode) -> PageTurnDirection.NEXT
        else -> PageTurnDirection.PREVIOUS
    }

    /**
     * Which way a tap at this place of the window (shares of its width and height) scrolls a strip: on, or back in the
     * upper third, as either thumb rests lower. Null: it does not.
     */
    fun stripTurn(taps: MangaEdgeTaps, x: Float, y: Float): PageTurnDirection? = when {
        taps == MangaEdgeTaps.OFF -> null
        taps == MangaEdgeTaps.BANDS && bandTurn(y) != null -> bandTurn(y)
        !MangaGestureMath.isEdge(x) -> null
        taps == MangaEdgeTaps.SIDES && y < 1f / 3 -> PageTurnDirection.PREVIOUS
        else -> PageTurnDirection.NEXT
    }

    /** [MangaEdgeTaps.BANDS]: back in the upper third, on in the lower one, null between them. */
    private fun bandTurn(y: Float): PageTurnDirection? = when {
        y < 1f / 3 -> PageTurnDirection.PREVIOUS
        y > 2f / 3 -> PageTurnDirection.NEXT
        else -> null
    }

    /** How many minutes the pages after [lastShown] take; null without a pace, or with none left. */
    fun minutesLeft(millisPerPage: Long?, lastShown: Int, pageCount: Int): Int? {
        val left = pageCount - 1 - lastShown
        if (millisPerPage == null || left <= 0) return null
        return ((left * millisPerPage + 59_999) / 60_000).toInt().coerceAtLeast(1)
    }

    /** The numbers of the [pages] on screen, counted from one: "3", or "2–3" for a pair. */
    fun pageNumbers(pages: List<Int>): String {
        val first = (pages.minOrNull() ?: 0) + 1
        val last = (pages.maxOrNull() ?: 0) + 1
        return if (first == last) "$first" else "$first–$last"
    }

    /** Number of discrete pager/scroll steps for [mode] and [pageCount]. */
    fun stepCount(
        mode: MangaReadingMode,
        pageCount: Int,
        coverSingle: Boolean = true,
        wide: Set<Int> = emptySet(),
    ): Int {
        if (pageCount <= 0) return 0
        return when (mode) {
            MangaReadingMode.DOUBLE_SPREAD -> MangaGestureMath.buildSpreads(pageCount, coverSingle, wide).size
            else -> pageCount
        }
    }

    /** Maps a zero-based [pageIndex] to its step index in [mode]. */
    fun stepIndexForPage(
        mode: MangaReadingMode,
        pageIndex: Int,
        pageCount: Int,
        coverSingle: Boolean = true,
        wide: Set<Int> = emptySet(),
    ): Int {
        if (pageCount <= 0) return 0
        val clampedPage = pageIndex.coerceIn(0, pageCount - 1)
        return when (mode) {
            MangaReadingMode.DOUBLE_SPREAD -> {
                val spreads = MangaGestureMath.buildSpreads(pageCount, coverSingle, wide)
                MangaGestureMath.spreadIndexForPage(spreads, clampedPage)
            }
            else -> clampedPage
        }
    }

    /** The pages on screen together with [pageIndex] in [mode]. */
    fun pagesShownWith(mode: MangaReadingMode, pageIndex: Int, pageCount: Int, coverSingle: Boolean = true, wide: Set<Int> = emptySet()): List<Int> {
        if (pageCount <= 0) return emptyList()
        val page = pageIndex.coerceIn(0, pageCount - 1)
        if (mode != MangaReadingMode.DOUBLE_SPREAD) return listOf(page)
        val spreads = MangaGestureMath.buildSpreads(pageCount, coverSingle, wide)
        return spreads.getOrNull(MangaGestureMath.spreadIndexForPage(spreads, page))?.pageIndices ?: listOf(page)
    }

    /** The page to open [chapter] at: where it was left, or the start if it was read to the end. */
    fun startPage(chapter: MangaChapter): Int {
        val readToEnd = chapter.status == MangaReadStatus.COMPLETED && chapter.lastPage >= chapter.pageCount - 2
        return if (readToEnd) 0 else chapter.lastPage.coerceAtLeast(0)
    }

    /** The page to open the chapter before at, coming back from the one after it: its last. */
    fun lastPage(chapter: MangaChapter): Int = if (chapter.pageCount > 0) chapter.pageCount - 1 else Int.MAX_VALUE

    /** Maps a step index in [mode] back to its primary zero-based page index. */
    fun pageIndexForStep(
        mode: MangaReadingMode,
        stepIndex: Int,
        pageCount: Int,
        coverSingle: Boolean = true,
        wide: Set<Int> = emptySet(),
    ): Int {
        if (pageCount <= 0) return 0
        return when (mode) {
            MangaReadingMode.DOUBLE_SPREAD -> {
                val spreads = MangaGestureMath.buildSpreads(pageCount, coverSingle, wide)
                MangaGestureMath.pageIndexForSpread(spreads, stepIndex)
            }
            else -> stepIndex.coerceIn(0, pageCount - 1)
        }
    }

    /** Maps an arrow key press to a logical [PageTurnDirection] for [mode]. */
    fun directionForArrowKey(mode: MangaReadingMode, key: MangaArrowKey): PageTurnDirection =
        when (key) {
            MangaArrowKey.LEFT -> if (isRtlHorizontal(mode)) PageTurnDirection.NEXT else PageTurnDirection.PREVIOUS
            MangaArrowKey.RIGHT -> if (isRtlHorizontal(mode)) PageTurnDirection.PREVIOUS else PageTurnDirection.NEXT
            MangaArrowKey.UP -> PageTurnDirection.PREVIOUS
            MangaArrowKey.DOWN -> PageTurnDirection.NEXT
        }

    /**
     * Computes the target step index when turning in [direction] from [currentStep], or `null`
     * past the last step or before the first one, where another chapter may lie.
     */
    fun targetStepForTurn(
        mode: MangaReadingMode,
        currentStep: Int,
        direction: PageTurnDirection,
        pageCount: Int,
        coverSingle: Boolean = true,
        wide: Set<Int> = emptySet(),
    ): Int? {
        val total = stepCount(mode, pageCount, coverSingle, wide)
        if (total <= 0) return null
        return when (direction) {
            PageTurnDirection.NEXT -> {
                val next = currentStep + 1
                if (next >= total) null else next
            }
            PageTurnDirection.PREVIOUS -> (currentStep - 1).takeIf { it >= 0 }
        }
    }

    /**
     * Resolves what happens after finishing [currentChapterKey] given the series' sorted [chapters].
     * Picks the next downloaded chapter in order, or [ChapterEndState.NoMoreDownloadedChapters].
     */
    fun resolveChapterEndState(
        chapters: List<MangaChapter>,
        currentChapterKey: String,
    ): ChapterEndState {
        val currentIdx = chapters.indexOfFirst { it.canonicalChapterKey == currentChapterKey }
        val candidates = if (currentIdx >= 0) {
            chapters.subList(currentIdx + 1, chapters.size)
        } else {
            emptyList()
        }
        val nextDownloaded = candidates.firstOrNull { it.isDownloaded }
        return if (nextDownloaded != null) {
            ChapterEndState.NextChapterAvailable(nextDownloaded)
        } else {
            ChapterEndState.NoMoreDownloadedChapters
        }
    }

    /** Finds the previous downloaded chapter before [currentChapterKey], if any. */
    fun previousDownloadedChapter(
        chapters: List<MangaChapter>,
        currentChapterKey: String,
    ): MangaChapter? {
        val currentIdx = chapters.indexOfFirst { it.canonicalChapterKey == currentChapterKey }
        if (currentIdx <= 0) return null
        for (i in currentIdx - 1 downTo 0) {
            if (chapters[i].isDownloaded) return chapters[i]
        }
        return null
    }

    /**
     * Extracts up to [maxEachSide] non-blank bubble texts before and after [selectedIndex] in
     * page reading order for dictionary/AI sentence context.
     */
    fun extractSurroundingContext(
        bubbles: List<MangaBubble>,
        selectedIndex: Int,
        maxEachSide: Int = 3,
    ): Pair<List<String>, List<String>> {
        if (selectedIndex !in bubbles.indices || maxEachSide <= 0) {
            return emptyList<String>() to emptyList()
        }
        val beforeStart = (selectedIndex - maxEachSide).coerceAtLeast(0)
        val before = bubbles.subList(beforeStart, selectedIndex)
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
        val afterEnd = (selectedIndex + 1 + maxEachSide).coerceAtMost(bubbles.size)
        val after = bubbles.subList(selectedIndex + 1, afterEnd)
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
        return before to after
    }
}

/**
 * Reading time and characters of one opened chapter, not saved yet. Belongs to the chapter rather
 * than the screen, so what is left when switching chapters is saved instead of dropped. Leaving a
 * chapter takes them from two threads.
 */
internal class MangaChapterStats(
    private val ocr: Map<Int, MangaPageOcr>,
    /** Called with how many pages were on screen, and for how long. */
    private val onRead: (pages: Int, millis: Long) -> Unit = { _, _ -> },
) {
    var seconds = 0L
        private set
    var characters = 0L
        private set

    private var shown = emptyList<Int>()
    private var shownSince = 0L
    private val credited = HashSet<Int>()

    @Synchronized
    fun addSeconds(amount: Long) {
        seconds += amount
    }

    /** [pages] are on screen from [nowMs] on; credits the ones before with what was read there. */
    @Synchronized
    fun show(pages: List<Int>, nowMs: Long) {
        if (pages == shown) return
        val dwellMs = nowMs - shownSince
        if (shown.isNotEmpty() && dwellMs >= MIN_PAGE_READ_MS) {
            // Without its text yet, a page can still be credited on a later visit.
            val read = shown.filter { it in ocr && it !in credited }
            val letters = read.sumOf { page -> ocr[page]?.bubbles.orEmpty().sumOf { b -> b.text.count { !it.isWhitespace() } } }
            credited += read
            if (dwellMs <= MAX_PAGE_READ_MS) onRead(shown.size, dwellMs)
            characters += letters.toLong().coerceAtMost(dwellMs / 1_000L * MAX_CHARS_PER_SECOND)
        }
        shown = pages
        shownSince = nowMs
    }

    /** Hands over the seconds and characters counted so far and starts again at 0. */
    @Synchronized
    fun take(): Pair<Long, Long> = (seconds to characters).also {
        seconds = 0L
        characters = 0L
    }

    private companion object {
        const val MIN_PAGE_READ_MS = 3_000L

        /** Longer than this, the reader was elsewhere. */
        const val MAX_PAGE_READ_MS = 300_000L
        const val MAX_CHARS_PER_SECOND = 30L
    }
}

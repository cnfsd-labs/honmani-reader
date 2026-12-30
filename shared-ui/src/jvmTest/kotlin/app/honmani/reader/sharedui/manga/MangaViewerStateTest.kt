/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaEdgeTaps
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.manga_continue
import app.honmani.reader.sharedui.resources.manga_start_reading
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.manga.MangaSeriesSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaViewerStateTest {

    @Test
    fun allFiveReadingModesMapPagesStepsAndDirectionsCorrectly() {
        val pageCount = 7

        // 1. RTL_PAGED: 7 steps, ArrowLeft -> NEXT, ArrowRight -> PREVIOUS.
        assertEquals(7, MangaViewerState.stepCount(MangaReadingMode.RTL_PAGED, pageCount))
        assertEquals(3, MangaViewerState.stepIndexForPage(MangaReadingMode.RTL_PAGED, 3, pageCount))
        assertEquals(3, MangaViewerState.pageIndexForStep(MangaReadingMode.RTL_PAGED, 3, pageCount))
        assertEquals(
            PageTurnDirection.NEXT,
            MangaViewerState.directionForArrowKey(MangaReadingMode.RTL_PAGED, MangaArrowKey.LEFT),
        )
        assertEquals(
            PageTurnDirection.PREVIOUS,
            MangaViewerState.directionForArrowKey(MangaReadingMode.RTL_PAGED, MangaArrowKey.RIGHT),
        )

        // 2. LTR_PAGED: 7 steps, ArrowLeft -> PREVIOUS, ArrowRight -> NEXT.
        assertEquals(7, MangaViewerState.stepCount(MangaReadingMode.LTR_PAGED, pageCount))
        assertEquals(
            PageTurnDirection.PREVIOUS,
            MangaViewerState.directionForArrowKey(MangaReadingMode.LTR_PAGED, MangaArrowKey.LEFT),
        )
        assertEquals(
            PageTurnDirection.NEXT,
            MangaViewerState.directionForArrowKey(MangaReadingMode.LTR_PAGED, MangaArrowKey.RIGHT),
        )

        // 3. DOUBLE_SPREAD: cover 0 solo + (1,2), (3,4), (5,6) = 4 steps; RTL horizontal arrows.
        assertEquals(4, MangaViewerState.stepCount(MangaReadingMode.DOUBLE_SPREAD, pageCount))
        assertEquals(0, MangaViewerState.stepIndexForPage(MangaReadingMode.DOUBLE_SPREAD, 0, pageCount))
        assertEquals(1, MangaViewerState.stepIndexForPage(MangaReadingMode.DOUBLE_SPREAD, 2, pageCount))
        assertEquals(3, MangaViewerState.stepIndexForPage(MangaReadingMode.DOUBLE_SPREAD, 6, pageCount))
        assertEquals(5, MangaViewerState.pageIndexForStep(MangaReadingMode.DOUBLE_SPREAD, 3, pageCount))
        assertEquals(
            PageTurnDirection.NEXT,
            MangaViewerState.directionForArrowKey(MangaReadingMode.DOUBLE_SPREAD, MangaArrowKey.LEFT),
        )
        assertEquals(
            PageTurnDirection.PREVIOUS,
            MangaViewerState.directionForArrowKey(MangaReadingMode.DOUBLE_SPREAD, MangaArrowKey.RIGHT),
        )
        assertNull(
            MangaViewerState.targetStepForTurn(
                mode = MangaReadingMode.DOUBLE_SPREAD,
                currentStep = 3,
                direction = PageTurnDirection.NEXT,
                pageCount = pageCount,
            ),
        )

        // 4. CONTINUOUS_VERTICAL & 5. VERTICAL_SNAP: 7 steps, vertical flags true, UP/DOWN nav.
        for (verticalMode in listOf(MangaReadingMode.CONTINUOUS_VERTICAL, MangaReadingMode.VERTICAL_SNAP)) {
            assertTrue(MangaViewerState.isVertical(verticalMode))
            assertEquals(7, MangaViewerState.stepCount(verticalMode, pageCount))
            assertEquals(
                PageTurnDirection.PREVIOUS,
                MangaViewerState.directionForArrowKey(verticalMode, MangaArrowKey.UP),
            )
            assertEquals(
                PageTurnDirection.NEXT,
                MangaViewerState.directionForArrowKey(verticalMode, MangaArrowKey.DOWN),
            )
            assertEquals(
                4,
                MangaViewerState.targetStepForTurn(verticalMode, 3, PageTurnDirection.NEXT, pageCount),
            )
            assertNull(
                MangaViewerState.targetStepForTurn(verticalMode, 6, PageTurnDirection.NEXT, pageCount),
            )
        }
    }

    @Test
    fun resolveChapterEndStatePicksNextDownloadedOrSignalsNoMoreDownloaded() {
        val chapters = listOf(
            chapter("ch:1", number = 1f, downloaded = false, status = MangaReadStatus.COMPLETED),
            chapter("ch:2", number = 2f, downloaded = true, status = MangaReadStatus.IN_PROGRESS),
            chapter("ch:3", number = 3f, downloaded = false, status = MangaReadStatus.UNREAD),
            chapter("ch:4", number = 4f, downloaded = true, status = MangaReadStatus.UNREAD),
            chapter("ch:5", number = 5f, downloaded = false, status = MangaReadStatus.UNREAD),
        )

        // From ch:2 -> skips non-downloaded ch:3 and returns downloaded ch:4.
        val afterCh2 = MangaViewerState.resolveChapterEndState(chapters, "ch:2")
        assertTrue(afterCh2 is ChapterEndState.NextChapterAvailable)
        assertEquals("ch:4", (afterCh2 as ChapterEndState.NextChapterAvailable).chapter.canonicalChapterKey)

        // From ch:4 -> ch:5 is not downloaded -> NoMoreDownloadedChapters.
        val afterCh4 = MangaViewerState.resolveChapterEndState(chapters, "ch:4")
        assertEquals(ChapterEndState.NoMoreDownloadedChapters, afterCh4)

        // Previous downloaded chapter from ch:4 -> ch:2.
        val prevFromCh4 = MangaViewerState.previousDownloadedChapter(chapters, "ch:4")
        assertEquals("ch:2", prevFromCh4?.canonicalChapterKey)
    }

    @Test
    fun extractSurroundingContextCapsAtThreeBeforeAndThreeAfter() {
        val bubbles = (0..8).map { i ->
            MangaBubble(
                id = "b$i",
                box = MangaBox(0.1f, 0.1f, 0.1f, 0.1f),
                text = "台詞$i",
            )
        }
        val (before, after) = MangaViewerState.extractSurroundingContext(bubbles, selectedIndex = 4, maxEachSide = 3)
        assertEquals(listOf("台詞1", "台詞2", "台詞3"), before)
        assertEquals(listOf("台詞5", "台詞6", "台詞7"), after)

        val (startBefore, startAfter) = MangaViewerState.extractSurroundingContext(bubbles, selectedIndex = 0, maxEachSide = 3)
        assertTrue(startBefore.isEmpty())
        assertEquals(listOf("台詞1", "台詞2", "台詞3"), startAfter)
    }

    @Test
    fun aSeriesNotBegunYetIsStartedNotContinued() {
        val unread = chapter("c2", 2f, true, MangaReadStatus.UNREAD)
        fun label(read: Int, next: MangaChapter) = MangaViewerState.continueLabel(MangaSeriesSummary("series-1", read, 2, 2), next)
        assertEquals(Res.string.manga_start_reading, label(0, unread))
        assertEquals(Res.string.manga_continue, label(1, unread))
        assertEquals(Res.string.manga_continue, label(0, unread.copy(status = MangaReadStatus.IN_PROGRESS)))
    }

    private fun chapter(
        key: String,
        number: Float,
        downloaded: Boolean,
        status: MangaReadStatus,
    ): MangaChapter = MangaChapter(
        seriesId = "series-1",
        canonicalChapterKey = key,
        title = "Chapter ${number.toInt()}",
        chapterNumber = number,
        isDownloaded = downloaded,
        status = status,
    )

    @Test
    fun theTimeLeftIsOfThePagesAfterTheOnesShown() {
        assertEquals(null, MangaViewerState.minutesLeft(null, 2, 20))
        assertEquals(null, MangaViewerState.minutesLeft(30_000, 19, 20))
        assertEquals(1, MangaViewerState.minutesLeft(30_000, 18, 20))
        assertEquals(5, MangaViewerState.minutesLeft(30_000, 9, 20))
    }

    @Test
    fun twoPagesShareTheScreenOnlyWhereItIsWide() {
        val two = MangaReadingMode.DOUBLE_SPREAD
        assertEquals(MangaReadingMode.RTL_PAGED, MangaViewerState.shownMode(two, pairOnlyWide = true, pairSideways = false, wide = false))
        assertEquals(two, MangaViewerState.shownMode(two, pairOnlyWide = true, pairSideways = false, wide = true))
        assertEquals(two, MangaViewerState.shownMode(two, pairOnlyWide = false, pairSideways = false, wide = false))
        assertEquals(MangaReadingMode.LTR_PAGED, MangaViewerState.shownMode(MangaReadingMode.LTR_PAGED, pairOnlyWide = true, pairSideways = false, wide = true))
        val one = MangaReadingMode.RTL_PAGED
        assertEquals("sideways a single page becomes a pair", two, MangaViewerState.shownMode(one, pairOnlyWide = true, pairSideways = true, wide = true))
        assertEquals(one, MangaViewerState.shownMode(one, pairOnlyWide = true, pairSideways = true, wide = false))
        assertEquals(one, MangaViewerState.shownMode(one, pairOnlyWide = true, pairSideways = false, wide = true))
        // Paired from the cover on: pages 1 and 2 together.
        assertEquals(listOf(0, 1), MangaViewerState.pagesShownWith(two, 1, 6, coverSingle = false))
    }

    @Test
    fun aSavedPageGetsTheEndingOfItsPicture() {
        fun first(vararg bytes: Int) = ByteArray(16) { bytes.getOrElse(it) { 0 }.toByte() }
        assertEquals("png", pictureType(first(0x89, 0x50, 0x4E, 0x47)).first)
        assertEquals("webp", pictureType(first(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50)).first)
        assertEquals("jpg", pictureType(first(0xFF, 0xD8, 0xFF)).first)
        assertEquals("jpg", pictureType(ByteArray(0)).first)
    }

    @Test
    fun edgesTurnAsChosen() {
        fun turn(taps: MangaEdgeTaps, x: Float, mode: MangaReadingMode = MangaReadingMode.RTL_PAGED, y: Float = 0.5f) = MangaViewerState.edgeTurn(taps, mode, x, y)
        assertEquals(PageTurnDirection.NEXT, turn(MangaEdgeTaps.SIDES, 0.1f))
        assertEquals(PageTurnDirection.PREVIOUS, turn(MangaEdgeTaps.SIDES, 0.9f))
        assertEquals(PageTurnDirection.NEXT, turn(MangaEdgeTaps.SIDES, 0.9f, MangaReadingMode.LTR_PAGED))
        assertEquals(PageTurnDirection.NEXT, turn(MangaEdgeTaps.ONWARD, 0.1f))
        assertEquals(PageTurnDirection.NEXT, turn(MangaEdgeTaps.ONWARD, 0.9f))
        assertNull(turn(MangaEdgeTaps.ONWARD, 0.5f))
        assertNull(turn(MangaEdgeTaps.OFF, 0.1f))
        assertNull(turn(MangaEdgeTaps.SIDES, 0.1f, MangaReadingMode.VERTICAL_SNAP))
        // The whole top goes back and the whole bottom on; between them the sides count.
        assertEquals(PageTurnDirection.PREVIOUS, turn(MangaEdgeTaps.BANDS, 0.1f, y = 0.1f))
        assertEquals(PageTurnDirection.NEXT, turn(MangaEdgeTaps.BANDS, 0.5f, y = 0.9f))
        assertEquals(PageTurnDirection.PREVIOUS, turn(MangaEdgeTaps.BANDS, 0.9f))
        assertNull(turn(MangaEdgeTaps.BANDS, 0.5f))
        assertNull(turn(MangaEdgeTaps.BANDS, 0.5f, MangaReadingMode.VERTICAL_SNAP, y = 0.9f))
    }

    @Test
    fun aStripScrollsOnFromEitherEdge_andBackFromTheTop() {
        assertEquals(PageTurnDirection.NEXT, MangaViewerState.stripTurn(MangaEdgeTaps.SIDES, 0.1f, 0.7f))
        assertEquals(PageTurnDirection.NEXT, MangaViewerState.stripTurn(MangaEdgeTaps.SIDES, 0.9f, 0.7f))
        assertEquals(PageTurnDirection.PREVIOUS, MangaViewerState.stripTurn(MangaEdgeTaps.SIDES, 0.9f, 0.1f))
        assertEquals(PageTurnDirection.NEXT, MangaViewerState.stripTurn(MangaEdgeTaps.ONWARD, 0.9f, 0.1f))
        assertNull(MangaViewerState.stripTurn(MangaEdgeTaps.SIDES, 0.5f, 0.7f))
        assertNull(MangaViewerState.stripTurn(MangaEdgeTaps.OFF, 0.1f, 0.7f))
        assertEquals(PageTurnDirection.PREVIOUS, MangaViewerState.stripTurn(MangaEdgeTaps.BANDS, 0.5f, 0.1f))
        assertEquals(PageTurnDirection.NEXT, MangaViewerState.stripTurn(MangaEdgeTaps.BANDS, 0.5f, 0.9f))
        assertNull(MangaViewerState.stripTurn(MangaEdgeTaps.BANDS, 0.5f, 0.5f))
    }

    @Test
    fun aPairIsCountedAsBothPages() {
        fun numbers(page: Int) = MangaViewerState.pageNumbers(MangaViewerState.pagesShownWith(MangaReadingMode.DOUBLE_SPREAD, page, 5))
        assertEquals("1", numbers(0))
        assertEquals("2–3", numbers(1))
        assertEquals("4–5", numbers(4))
        assertEquals("3", MangaViewerState.pageNumbers(listOf(2)))
    }

    @Test
    fun beforeTheFirstPageLiesTheChapterBeforeAtItsEnd() {
        val first = MangaViewerState.targetStepForTurn(MangaReadingMode.RTL_PAGED, currentStep = 0, direction = PageTurnDirection.PREVIOUS, pageCount = 5)
        assertNull(first)
        val chapter = MangaChapter("s", "ch:1", "Chapter 1", pageCount = 12)
        assertEquals(11, MangaViewerState.lastPage(chapter))
        assertEquals(Int.MAX_VALUE, MangaViewerState.lastPage(chapter.copy(pageCount = 0)))
    }
}

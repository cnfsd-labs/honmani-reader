/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaReadingMode
import org.junit.Assert.assertEquals
import org.junit.Test

class MangaChapterStatsTest {

    private val ocr = mutableMapOf<Int, MangaPageOcr>()
    private val stats = MangaChapterStats(ocr)

    private fun text(page: Int, letters: Int) {
        ocr[page] = MangaPageOcr(
            pageIndex = page,
            imageWidth = 100,
            imageHeight = 100,
            bubbles = listOf(MangaBubble(id = "b", box = MangaBox(0f, 0f, 1f, 1f), text = "あ".repeat(letters) + " \n")),
            source = MangaOcrSource.LOCAL_MANGA_OCR,
        )
    }

    @Test
    fun bothPagesOfASpreadAndTheLastPageCount() {
        text(1, 10)
        text(2, 20)
        text(3, 5)
        stats.show(listOf(1, 2), nowMs = 0)
        stats.show(listOf(3), nowMs = 10_000)
        assertEquals(30, stats.characters)
        stats.show(emptyList(), nowMs = 20_000)
        assertEquals(35, stats.characters)
    }

    @Test
    fun flippingThroughDoesNotCountAndReadingSpeedIsCapped() {
        text(0, 500)
        stats.show(listOf(0), nowMs = 0)
        stats.show(listOf(1), nowMs = 1_000)
        assertEquals(0, stats.characters)
        stats.show(listOf(0), nowMs = 2_000)
        stats.show(listOf(1), nowMs = 6_000)
        assertEquals(120, stats.characters)
    }

    @Test
    fun aPageCountsOnceAndAPageWithoutTextYetCountsOnALaterVisit() {
        stats.show(listOf(0), nowMs = 0)
        stats.show(listOf(1), nowMs = 10_000)
        assertEquals(0, stats.characters)
        text(0, 8)
        stats.show(listOf(0), nowMs = 20_000)
        stats.show(listOf(1), nowMs = 30_000)
        stats.show(listOf(0), nowMs = 40_000)
        stats.show(listOf(1), nowMs = 50_000)
        stats.addSeconds(50)
        assertEquals(50L to 8L, stats.take())
        assertEquals(0L to 0L, stats.take())
    }

    @Test
    fun aFinishedChapterStartsOverAndASpreadShowsBothPages() {
        fun chapter(status: MangaReadStatus, lastPage: Int) = MangaChapter(
            seriesId = "s", canonicalChapterKey = "c", title = "t", status = status, lastPage = lastPage, pageCount = 20,
        )
        assertEquals(0, MangaViewerState.startPage(chapter(MangaReadStatus.COMPLETED, 19)))
        assertEquals(7, MangaViewerState.startPage(chapter(MangaReadStatus.COMPLETED, 7)))
        assertEquals(19, MangaViewerState.startPage(chapter(MangaReadStatus.IN_PROGRESS, 19)))

        assertEquals(listOf(0), MangaViewerState.pagesShownWith(MangaReadingMode.DOUBLE_SPREAD, 0, 6))
        assertEquals(listOf(1, 2), MangaViewerState.pagesShownWith(MangaReadingMode.DOUBLE_SPREAD, 2, 6))
        assertEquals(listOf(2), MangaViewerState.pagesShownWith(MangaReadingMode.RTL_PAGED, 2, 6))
        assertEquals(emptyList<Int>(), MangaViewerState.pagesShownWith(MangaReadingMode.RTL_PAGED, 0, 0))
    }

    @Test
    fun theReadersPaceComesFromPagesReallyRead() {
        val read = mutableListOf<Pair<Int, Long>>()
        val timed = MangaChapterStats(ocr) { pages, millis -> read += pages to millis }
        timed.show(listOf(0), 1_000)
        timed.show(listOf(1, 2), 2_000)
        timed.show(listOf(3), 22_000)
        timed.show(listOf(4), 3_000_000)
        assertEquals("not one flicked past, nor one left open for an hour", listOf(2 to 20_000L), read)
    }
}

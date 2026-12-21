package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterDetectorTest {
    private fun bodyLine(text: String, width: Int = 30, x1: Int = 500) = OcrLine(
        text = text,
        classIndex = NdlLayoutClass.LINE_MAIN.classIndex,
        x1 = x1,
        y1 = 100,
        x2 = x1 + width,
        y2 = 800,
    )

    private fun page(index: Int, vararg lines: OcrLine) = OcrPageResult(
        pageIndex = index,
        pageWidth = 1000,
        pageHeight = 1000,
        lines = lines.toList(),
    )

    @Test
    fun pdfOutlineTakesPriorityOverHeuristics() {
        val pages = (0 until 15).map { i ->
            page(i, bodyLine("本文ページ$i"))
        }
        val outline = listOf(
            PdfOutlineEntry("序章", pageIndex = 1),
            PdfOutlineEntry("第一章 旅立ち", pageIndex = 5),
            PdfOutlineEntry("終章", pageIndex = 11),
        )

        val chapters = ChapterDetector.detect(pages, outline = outline, bookTitle = "小説")
        assertEquals(4, chapters.size)
        assertEquals("小説", chapters[0].title)
        assertEquals(0, chapters[0].startPage)
        assertEquals(1, chapters[0].endPage)
        assertEquals("序章", chapters[1].title)
        assertEquals(1, chapters[1].startPage)
        assertEquals(5, chapters[1].endPage)
        assertEquals("第一章 旅立ち", chapters[2].title)
        assertEquals(5, chapters[2].startPage)
        assertEquals(11, chapters[2].endPage)
        assertEquals("終章", chapters[3].title)
        assertEquals(11, chapters[3].startPage)
        assertEquals(15, chapters[3].endPage)
        assertTrue(chapters.all { it.source == DetectedChapter.Source.OUTLINE })
    }

    @Test
    fun detectsJapaneseChapterPatternsAndLargeHeadingSizes() {
        val pages = (0 until 10).map { i ->
            when (i) {
                0 -> page(i, bodyLine("プロローグ"), bodyLine("静かな夜だった。"))
                3 -> page(i, bodyLine("第一章 出会い"), bodyLine("翌朝、駅へ向かった。"))
                7 -> page(
                    i,
                    // Large heading (>= 1.35x median width 30 -> width 48)
                    bodyLine("決意の午後", width = 48),
                    bodyLine("風が吹いていた。"),
                )
                else -> page(i, bodyLine("通常の本文が続いている。"))
            }
        }

        val chapters = ChapterDetector.detect(pages, direction = WritingDirection.VERTICAL_RL)
        assertEquals(3, chapters.size)
        assertEquals("プロローグ", chapters[0].title)
        assertEquals(0, chapters[0].startPage)
        assertEquals(3, chapters[0].endPage)
        assertEquals("第一章 出会い", chapters[1].title)
        assertEquals(3, chapters[1].startPage)
        assertEquals(7, chapters[1].endPage)
        assertEquals("決意の午後", chapters[2].title)
        assertEquals(7, chapters[2].startPage)
        assertEquals(10, chapters[2].endPage)
        assertTrue(chapters.all { it.source == DetectedChapter.Source.HEURISTIC })
    }

    @Test
    fun dialogueAndSentenceGuardsPreventFalseSplits() {
        assertTrue(ChapterDetector.isDisqualifiedHeading("「第一章が始まるよ」"))
        assertTrue(ChapterDetector.isDisqualifiedHeading("『プロローグ』"))
        assertTrue(ChapterDetector.isDisqualifiedHeading("（注釈のテキスト）"))
        assertTrue(ChapterDetector.isDisqualifiedHeading("これは普通の長い文章であり、見出しではない。"))
        assertFalse(ChapterDetector.isDisqualifiedHeading("第一章 始まりの朝"))
        assertFalse(ChapterDetector.isDisqualifiedHeading("あとがき"))
        assertTrue(ChapterDetector.matchesChapterPattern("第三章 嵐の夜"))
        assertTrue(ChapterDetector.matchesChapterPattern("其の二"))
        assertTrue(ChapterDetector.matchesChapterPattern("Chapter 4"))
        assertTrue(ChapterDetector.matchesChapterPattern("エピローグ"))

        // Pages containing only dialogue (even with large font) should fall back to chunking.
        val pages = (0 until 5).map { i ->
            page(i, bodyLine("「第一章じゃないよ！」", width = 50), bodyLine("普通の本文が長く続いていく文章である。"))
        }
        val chapters = ChapterDetector.detect(pages, bookTitle = "会話集")
        assertEquals(1, chapters.size)
        assertEquals(DetectedChapter.Source.FALLBACK, chapters[0].source)
    }

    @Test
    fun fallsBackToTwentyPageChunksWhenNoChaptersDetected() {
        val pages = (0 until 45).map { i ->
            page(i, bodyLine("これは普通の本文の行であり、見出しの特徴を持たない文章です。"))
        }

        val chapters = ChapterDetector.detect(pages)
        assertEquals(3, chapters.size)
        assertEquals(0 to 20, chapters[0].startPage to chapters[0].endPage)
        assertEquals(20 to 40, chapters[1].startPage to chapters[1].endPage)
        assertEquals(40 to 45, chapters[2].startPage to chapters[2].endPage)
        assertEquals("Part 1", chapters[0].title)
        assertEquals("Part 2", chapters[1].title)
        assertEquals("Part 3", chapters[2].title)
        assertTrue(chapters.all { it.source == DetectedChapter.Source.FALLBACK })
    }

    @Test
    fun splitsChaptersExceedingThirtyPagesIntoSubChunks() {
        val pages = (0 until 65).map { i -> page(i, bodyLine("本文$i")) }
        val outline = listOf(
            PdfOutlineEntry("長い章", pageIndex = 0),
        )

        val chapters = ChapterDetector.detect(pages, outline = outline)
        assertEquals(3, chapters.size)
        assertTrue(chapters.all { it.pageCount <= ChapterDetector.MAX_CHAPTER_PAGES })
        assertEquals("長い章", chapters[0].title)
        assertEquals("長い章 (Part 2)", chapters[1].title)
        assertEquals("長い章 (Part 3)", chapters[2].title)
        assertEquals(0, chapters.first().startPage)
        assertEquals(65, chapters.last().endPage)
        for (i in 0 until chapters.size - 1) {
            assertEquals(chapters[i].endPage, chapters[i + 1].startPage)
        }
    }
}

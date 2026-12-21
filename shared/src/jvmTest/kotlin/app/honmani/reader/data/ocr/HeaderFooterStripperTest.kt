package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeaderFooterStripperTest {
    private fun line(
        text: String,
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        cls: NdlLayoutClass = NdlLayoutClass.LINE_MAIN,
    ) = OcrLine(text = text, classIndex = cls.classIndex, x1 = x1, y1 = y1, x2 = x2, y2 = y2)

    @Test
    fun stripsRepeatedRunningHeadersFootersPillarsFoliosAndKeepsChapterTitles() {
        val pageHeight = 1000
        val pages = (0 until 6).map { pageIdx ->
            val lines = mutableListOf(
                // Running header in top 12% margin band with changing page number
                line("吾輩は猫である ${pageIdx + 1}", 100, 20, 400, 60),
                // Isolated page number in bottom 12% margin band
                line("- ${pageIdx + 10} -", 450, 940, 550, 975),
                // NDL pillar and folio classes even outside margin band
                line("柱テキスト", 920, 300, 960, 700, NdlLayoutClass.BLOCK_PILLAR),
                line("１２", 20, 480, 60, 520, NdlLayoutClass.BLOCK_FOLIO),
                // Normal body text in the middle
                line("本文のテキストページ${pageIdx + 1}です。", 200, 250, 240, 800),
            )
            if (pageIdx == 0) {
                // Real chapter title near top on a single page only -> must be preserved!
                lines.add(line("第一章 始まりの朝", 500, 40, 560, 100, NdlLayoutClass.LINE_TITLE))
            }
            OcrPageResult(
                pageIndex = pageIdx,
                pageWidth = 1000,
                pageHeight = pageHeight,
                lines = lines,
            )
        }

        val cleaned = OcrPostProcessor.stripHeadersAndFooters(pages)
        assertEquals(6, cleaned.size)

        // Page 0 keeps body + unique chapter title; header, footer, pillar, folio are stripped.
        val page0Texts = cleaned[0].lines.map { it.text }
        assertTrue(page0Texts.contains("本文のテキストページ1です。"))
        assertTrue(page0Texts.contains("第一章 始まりの朝"))
        assertFalse(page0Texts.any { it.contains("吾輩は猫である") })
        assertFalse(page0Texts.any { it.contains("柱テキスト") })
        assertFalse(page0Texts.any { it == "１２" })
        assertFalse(page0Texts.any { it.contains("- 10 -") })

        // Pages 1..5 keep only their body line.
        for (i in 1 until 6) {
            assertEquals(listOf("本文のテキストページ${i + 1}です。"), cleaned[i].lines.map { it.text })
        }
    }

    @Test
    fun stripsRepeatedFullWidthDigitRunningHeadersAcrossSmallBook() {
        val pages = (0 until 4).map { idx ->
            OcrPageResult(
                pageIndex = idx,
                pageWidth = 1000,
                pageHeight = 1000,
                lines = listOf(
                    // Appears on 2 of 4 pages (50% >= 35%) with fullwidth digits
                    *(if (idx % 2 == 0) arrayOf(line("第１部　${idx + 1}", 100, 30, 350, 70)) else emptyArray()),
                    line("本文${idx}", 300, 300, 340, 800),
                ),
            )
        }

        val cleaned = OcrPostProcessor.stripHeadersAndFooters(pages)
        for (i in 0 until 4) {
            assertEquals(listOf("本文$i"), cleaned[i].lines.map { it.text })
        }
    }
}

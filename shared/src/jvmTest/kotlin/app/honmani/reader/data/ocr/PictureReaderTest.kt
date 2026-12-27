package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureReaderTest {
    private fun line(text: String, x1: Int, y1: Int, x2: Int, y2: Int) = OcrLine(text, 1, x1, y1, x2, y2)

    private fun blocks(vararg lines: OcrLine) = PictureReader.blocks(lines.toList(), 1000, 1000)

    @Test
    fun linesOfOneSentenceBecomeOneBlock_andASentenceEndsIt() {
        val found = blocks(
            line("十時からです。", 100, 100, 380, 140),
            line("資料は今夜中に送りますので、", 100, 160, 660, 200),
            line("確認をお願いします。", 100, 220, 500, 260),
        )
        assertEquals(listOf("十時からです。", "資料は今夜中に送りますので、確認をお願いします。"), found.map { it.text })
    }

    @Test
    fun separateThingsOnTheScreenStaySeparate() {
        val found = blocks(
            line("設定", 100, 100, 180, 140),
            line("右の列", 700, 100, 820, 140),
            line("大きな見出し", 100, 150, 700, 250),
            line("遠くの行", 100, 600, 260, 640),
            line("Wi-Fi 78%", 800, 10, 900, 40),
        )
        assertEquals(listOf("設定", "右の列", "大きな見出し", "遠くの行"), found.map { it.text })
    }

    @Test
    fun columnsRunFromRightToLeft() {
        val found = blocks(line("歩いていった", 200, 100, 240, 340), line("ごんは、外へ", 260, 100, 300, 340))
        assertEquals("ごんは、外へ歩いていった", found.single().text)
        assertTrue(found.single().vertical)
    }

    @Test
    fun aTapFindsTheCharacterUnderIt() {
        val block = blocks(line("AB猫と犬", 0, 100, 400, 200)).single()
        // Two half-wide letters, then three full characters of 100 each.
        assertEquals(0, block.characterAt(0.02f, 0.15f))
        assertEquals(2, block.characterAt(0.15f, 0.15f))
        assertEquals(4, block.characterAt(0.38f, 0.15f))
    }

    @Test
    fun aDarkScreenIsToldFromPaper() {
        val dark = RgbImage(100, 100, IntArray(10_000) { if (it % 7 == 0) 0xFFFFFF else 0x101010 })
        assertTrue(dark.isDark())
        assertFalse(dark.inverted().isDark())
    }

    @Test
    fun aLineFoundTwiceIsReadOnce() {
        fun area(kind: NdlLayoutClass, y1: Int, y2: Int, score: Float) = LayoutDetection(kind, 10, y1, 500, y2, score)
        val line = area(NdlLayoutClass.LINE_MAIN, 10, 50, 0.84f)
        val next = area(NdlLayoutClass.LINE_MAIN, 48, 90, 0.7f)
        val again = area(NdlLayoutClass.LINE_CAPTION, 12, 49, 0.3f)
        assertEquals(listOf(line, next), PictureReader.onceEach(listOf(again, line, next)))
    }

    @Test
    fun aLongScrolledScreenshotIsReadInPieces() {
        assertEquals(listOf(0 until 2400), PictureReader.slices(1080, 2400))
        val pieces = PictureReader.slices(1000, 10_000)
        assertEquals(0, pieces.first().first)
        assertEquals(9_999, pieces.last().last)
        assertTrue(pieces.all { it.count() == 2400 })
        assertTrue("each shares some rows with the next", pieces.zipWithNext().all { (a, b) -> a.last - b.first >= 249 })

        fun area(y1: Int, y2: Int) = LayoutDetection(NdlLayoutClass.LINE_MAIN, 0, y1, 500, y2, 0.9f)
        // The line at the lower edge is cut; the next piece has it whole.
        fun found(rows: IntRange, vararg lines: LayoutDetection) = lines.map { PictureReader.Companion.Found.of(it, rows, 10_000) }
        val second = 2150 until 4550
        assertEquals(listOf(area(2250, 2300)), PictureReader.whole(found(second, area(0, 30), area(100, 150), area(2380, 2399))))

        // A column longer than what two pieces share is cut in both: its parts become one again.
        fun column(y1: Int, y2: Int, x: Int = 300) = LayoutDetection(NdlLayoutClass.LINE_MAIN, x, y1, x + 40, y2, 0.9f, predCharCount = 3)
        val parts = found(0 until 2400, column(2000, 2400), column(2300, 2390, x = 600)) + found(second, column(0, 700, x = 302), column(150, 240, x = 600))
        assertEquals(
            listOf(column(2300, 2390, x = 600), column(2300, 2390, x = 600), column(2000, 2850).copy(x2 = 342, predCharCount = 100)),
            PictureReader.whole(parts),
        )
        // The model's boxes end a few rows before the edge: still cut.
        val inexact = found(0 until 2400, column(2000, 2393)) + found(second, column(7, 700))
        assertEquals(listOf(column(2000, 2850).copy(predCharCount = 100)), PictureReader.whole(inexact))
        // The third piece may begin between two letters of it, and shows their rest as a line of its own.
        val rest = found(2700 until 5100, column(10, 148))
        assertEquals(PictureReader.whole(parts), PictureReader.whole(parts + rest))
    }
}

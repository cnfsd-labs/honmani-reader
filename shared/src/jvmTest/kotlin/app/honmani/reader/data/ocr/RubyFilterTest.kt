package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class RubyFilterTest {
    @Test
    fun reconstructsHighConfidenceVerticalRubyOnSingleKanjiRun() {
        // Vertical line at x=200..240, y=100..700 (6 chars, 100px per char):
        // "吾輩は猫です" -> indices 0..1 ("吾輩") at y=100..300, index 3 ("猫") at y=400..500.
        val main = OcrLine(
            text = "吾輩は猫です",
            classIndex = NdlLayoutClass.LINE_MAIN.classIndex,
            x1 = 200,
            y1 = 100,
            x2 = 240,
            y2 = 700,
        )
        // Ruby immediately to the right of "吾輩" (x=244..260, y=105..295)
        val rubyWagahai = OcrLine(
            text = "わがはい",
            classIndex = NdlLayoutClass.BLOCK_RUBI.classIndex,
            x1 = 244,
            y1 = 105,
            x2 = 260,
            y2 = 295,
        )
        // Ruby immediately to the right of "猫" (x=244..260, y=405..495)
        val rubyNeko = OcrLine(
            text = "ねこ",
            classIndex = NdlLayoutClass.BLOCK_RUBI.classIndex,
            x1 = 244,
            y1 = 405,
            x2 = 260,
            y2 = 495,
        )

        val result = OcrPostProcessor.attachRuby(
            mainLines = listOf(main),
            rubyBoxes = listOf(rubyWagahai, rubyNeko),
            direction = WritingDirection.VERTICAL_RL,
        )

        assertEquals(1, result.size)
        assertEquals(
            listOf(
                OcrInline.Ruby("吾輩", "わがはい"),
                OcrInline.Text("は"),
                OcrInline.Ruby("猫", "ねこ"),
                OcrInline.Text("です"),
            ),
            result[0].inlines,
        )
        assertEquals("吾輩は猫です", result[0].plainText)
    }

    /** 100 stands in the room of one character: what comes after it is not pushed down by two. */
    @Test
    fun aNumberUprightInTheColumnDoesNotShiftTheRuby() {
        val text = "100人の敵が道に立っていたのでひどくおどろいた"
        fun line(text: String, kind: NdlLayoutClass, x: IntRange, rows: IntRange) =
            OcrLine(text, kind.classIndex, x1 = x.first, y1 = rows.first * 50, x2 = x.last, y2 = (rows.last + 1) * 50)
        val result = OcrPostProcessor.attachRuby(
            mainLines = listOf(line(text, NdlLayoutClass.LINE_MAIN, 200..240, 0..text.length - 3)),
            // Beside the fourth character: 100, 人, の, 敵.
            rubyBoxes = listOf(line("かたき", NdlLayoutClass.BLOCK_RUBI, 242..258, 3..3)),
            direction = WritingDirection.VERTICAL_RL,
        )
        assertEquals(
            listOf(OcrInline.Text("100人の"), OcrInline.Ruby("敵", "かたき"), OcrInline.Text("が道に立っていたのでひどくおどろいた")),
            result.single().inlines,
        )
    }

    @Test
    fun reconstructsHighConfidenceHorizontalRubyAboveKanjiRun() {
        // Horizontal line at x=100..700, y=200..240 (6 chars, 100px per char): "これは漢字だ"
        // Kanji run "漢字" at indices 3..4 -> x=400..600.
        val main = OcrLine(
            text = "これは漢字だ",
            classIndex = NdlLayoutClass.LINE_MAIN.classIndex,
            x1 = 100,
            y1 = 200,
            x2 = 700,
            y2 = 240,
        )
        val ruby = OcrLine(
            text = "かんじ",
            classIndex = NdlLayoutClass.BLOCK_RUBI.classIndex,
            x1 = 405,
            y1 = 180,
            x2 = 595,
            y2 = 196,
        )

        val result = OcrPostProcessor.attachRuby(
            mainLines = listOf(main),
            rubyBoxes = listOf(ruby),
            direction = WritingDirection.HORIZONTAL_TB,
        )

        assertEquals(
            listOf(
                OcrInline.Text("これは"),
                OcrInline.Ruby("漢字", "かんじ"),
                OcrInline.Text("だ"),
            ),
            result[0].inlines,
        )
    }

    @Test
    fun dropsStrayAmbiguousAndNonKanaRubyWithoutCorruptingMainText() {
        val main = OcrLine(
            text = "吾輩は猫である",
            classIndex = NdlLayoutClass.LINE_MAIN.classIndex,
            x1 = 200,
            y1 = 100,
            x2 = 240,
            y2 = 800,
        )
        // Stray ruby far away from the main line
        val strayFar = OcrLine("てすと", NdlLayoutClass.BLOCK_RUBI.classIndex, 500, 100, 515, 250)
        // Ambiguous ruby spanning across two distinct kanji runs ("吾輩" and "猫")
        val ambiguousSpan = OcrLine("わがはいねこ", NdlLayoutClass.BLOCK_RUBI.classIndex, 244, 100, 260, 520)
        // Non-kana garbage box misclassified as ruby
        val garbage = OcrLine("123!", NdlLayoutClass.BLOCK_RUBI.classIndex, 244, 110, 260, 280)
        // Ruby on wrong side (left instead of right in vertical-RL)
        val wrongSide = OcrLine("わがはい", NdlLayoutClass.BLOCK_RUBI.classIndex, 180, 110, 196, 280)

        val result = OcrPostProcessor.attachRuby(
            mainLines = listOf(main),
            rubyBoxes = listOf(strayFar, ambiguousSpan, garbage, wrongSide),
            direction = WritingDirection.VERTICAL_RL,
        )

        assertEquals(1, result.size)
        assertEquals(listOf(OcrInline.Text("吾輩は猫である")), result[0].inlines)
    }
}

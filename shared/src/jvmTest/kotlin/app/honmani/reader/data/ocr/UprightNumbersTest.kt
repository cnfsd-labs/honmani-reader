package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UprightNumbersTest {
    /** A column 40 wide of characters 40 high; [cells] are the boxes of ink (x1, y1, x2, y2) in each. */
    private fun column(vararg cells: List<IntArray>, dark: Boolean = false): RgbImage {
        val ink = BooleanArray(40 * 40 * cells.size)
        cells.forEachIndexed { at, boxes ->
            for ((x1, y1, x2, y2) in boxes) for (y in y1 until y2) for (x in x1 until x2) ink[(at * 40 + y) * 40 + x] = true
        }
        return RgbImage(40, 40 * cells.size, IntArray(ink.size) { if (ink[it] != dark) 0x202020 else 0xF4F0E8 })
    }

    private val kanji = listOf(intArrayOf(3, 2, 37, 6), intArrayOf(18, 2, 22, 38), intArrayOf(3, 34, 37, 38))
    private val two = listOf(intArrayOf(5, 6, 18, 34), intArrayOf(21, 6, 34, 34))
    private val three = listOf(intArrayOf(5, 6, 13, 34), intArrayOf(16, 6, 24, 34), intArrayOf(27, 6, 35, 34))
    private val ni = listOf(intArrayOf(5, 6, 9, 34), intArrayOf(16, 6, 34, 10), intArrayOf(16, 30, 34, 34))
    private val river = listOf(intArrayOf(5, 6, 9, 34), intArrayOf(18, 10, 22, 30), intArrayOf(31, 6, 35, 34))

    @Test
    fun aNumberInTheRoomOfOneCharacterIsFound() {
        assertEquals(listOf(UprightNumbers.Place(46 until 74, 2)), UprightNumbers.find(column(kanji, two, kanji)).places)
        assertEquals(listOf(UprightNumbers.Place(46 until 74, 2)), UprightNumbers.find(column(kanji, two, kanji, dark = true)).places)
        assertEquals(
            listOf(UprightNumbers.Place(6 until 34, 3), UprightNumbers.Place(86 until 114, 2)),
            UprightNumbers.find(column(three, kanji, two)).places,
        )
    }

    @Test
    fun charactersOfSeveralPartsAreNone() {
        assertTrue(UprightNumbers.find(column(kanji, ni, river, kanji)).places.isEmpty())
        assertTrue(UprightNumbers.find(RgbImage(40, 200, IntArray(8_000) { 0xFFFFFF })).places.isEmpty())
    }

    /** Answers the first of [answers] to the first question, and so on; [sure] is how far the best sign is ahead. */
    private class Answers(private val answers: List<String>, private val sure: Float = 9f) : OnnxSession {
        var asked = 0
        override val inputNames = listOf("input")
        override val outputNames = listOf("logits")
        override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> {
            val answer = answers[asked++]
            val vocab = CHARSET.size + 1
            val logits = FloatArray((answer.length + 1) * vocab)
            answer.forEachIndexed { at, sign -> logits[at * vocab + CHARSET.indexOf(sign.toString()) + 1] = sure }
            logits[answer.length * vocab] = sure
            return mapOf("logits" to OnnxTensorValue.FloatTensor(logits, longArrayOf(1, answer.length + 1L, vocab.toLong())))
        }

        override fun close() = Unit
    }

    private fun read(answers: Answers, picture: RgbImage) = ParseqRecognizer(answers, answers, answers, CHARSET).recognizeLine(picture, ParseqRecognizer.TIER_30)

    @Test
    fun aNumberIsReadOnItsOwnAndTheTextAroundIt() {
        val picture = column(kanji, kanji, two, kanji, kanji)
        assertEquals("昭和25年春", read(Answers(listOf("25", "昭和", "年春")), picture))
        // At the start, and a single character after it.
        assertEquals("25年", read(Answers(listOf("25", "年")), column(two, kanji)))
    }

    @Test
    fun whatIsNoNumberAfterAllIsReadAsPartOfTheLine() {
        val picture = column(kanji, kanji, two, kanji, kanji)
        assertEquals("昭和川年春", read(Answers(listOf("川", "昭和川年春")), picture))
        assertEquals("a guess is no number", "昭和川年春", read(Answers(listOf("25", "昭和川年春"), sure = 0.5f), picture))
        assertEquals("one digit where two stand", "昭和川年春", read(Answers(listOf("2", "昭和川年春")), picture))
        assertEquals("three strokes", "昭和川年春", read(Answers(listOf("111", "昭和川年春")), column(kanji, kanji, three, kanji, kanji)))
    }

    @Test
    fun paperAfterTheNumberIsNotRead() {
        assertEquals("昭和25", read(Answers(listOf("25", "昭和")), column(kanji, kanji, two, emptyList(), emptyList())))
    }

    @Test
    fun aNumberTakesTheRoomOfOneCharacter() {
        val shares = UprightNumbers.shares("100年に25人、3本、1985年")
        assertEquals(1f, shares.take(3).sum(), 0.001f)
        assertEquals("年", 1f, shares[3], 0f)
        assertEquals(1f, shares.slice(5..6).sum(), 0.001f)
        assertEquals("3", 1f, shares[9], 0f)
        assertEquals("1985 lies on its side", 2f, shares.slice(12..15).sum(), 0.001f)
    }

    private companion object {
        val CHARSET = "0123456789昭和年春川".map { it.toString() }
    }
}

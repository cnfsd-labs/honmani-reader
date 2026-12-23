package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.OnnxTensorValue
import app.honmani.reader.data.ocr.RgbImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaOcrRecognizerTest {
    @Test
    fun preprocessKeepsProportionsInWholeCellsAndFillsWithTheBorderColour() {
        // White with a black middle, tall as a line of vertical text.
        val crop = RgbImage(60, 300, IntArray(60 * 300) { i -> if (i % 60 in 20..39 && i / 60 in 50..249) 0x000000 else 0xFFFEFD })
        val input = MangaOcrRecognizer.preprocess(crop)
        val (one, three, height, width) = input.shape.toList()

        assertEquals(listOf(1L, 3L), listOf(one, three))
        assertEquals(0L, height % 16)
        assertEquals(0L, width % 16)
        assertTrue(height / 16 * (width / 16) <= 256)
        assertEquals(5.0, height.toDouble() / width, 0.6)

        // Raw values, one plane for each colour; the filled corner looks like the bubble's paper.
        val plane = (height * width).toInt()
        assertEquals(3 * plane, input.data.size)
        assertEquals(listOf(255f, 254f, 253f), listOf(plane - 1, 2 * plane - 1, 3 * plane - 1).map { input.data[it] })
        assertEquals(0f, input.data[plane / 2 + width.toInt() / 2], 0f)
    }

    @Test
    fun aBubbleIsReadInTheModelsOrder() {
        val vocab = MangaOcrModelCatalog.loadVocab()
        fun id(text: String) = vocab.indexOf(text).toLong()
        val session = object : OnnxSession {
            override val inputNames = listOf("img")
            override val outputNames = listOf("boxes", "scores", "ids", "order")
            override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> {
                assertEquals(setOf("img"), inputs.keys)
                return mapOf(
                    "ids" to OnnxTensorValue.LongTensor(longArrayOf(id("い"), id("猫"), 6817L + 1 + 1, id("が")), longArrayOf(4L)),
                    "order" to OnnxTensorValue.LongTensor(longArrayOf(1L, 3L, 0L, 2L), longArrayOf(4L)),
                    "boxes" to OnnxTensorValue.FloatTensor(
                        FloatArray(16) { i -> (i / 4 + if (i % 4 >= 2) 1 else 0) * 64f },
                        longArrayOf(4L, 4L),
                    ),
                )
            }
            override fun close() = Unit
        }
        // The last one is the model's single character for "!?".
        val reading = MangaOcrRecognizer(session, vocab).read(RgbImage(32, 32, IntArray(1024) { 0xFFFFFF }))
        assertEquals("猫がい！？", reading.text)
        // The model saw the picture 256 pixels wide; both characters of "!?" are in one place.
        assertEquals(listOf(0.25f, 0.75f, 0f, 0.5f, 0.5f), reading.characters.map { it.x })
        assertEquals(0.25f, reading.characters.first().height, 0.001f)
    }

    @Test
    fun anEmptyBubbleIsNoText() {
        val session = object : OnnxSession {
            override val inputNames = listOf("img")
            override val outputNames = listOf("ids", "order")
            override fun run(inputs: Map<String, OnnxTensorValue>) = mapOf<String, OnnxTensorValue>(
                "ids" to OnnxTensorValue.LongTensor(longArrayOf(), longArrayOf(0L)),
                "order" to OnnxTensorValue.LongTensor(longArrayOf(), longArrayOf(0L)),
            )
            override fun close() = Unit
        }
        assertEquals("", MangaOcrRecognizer(session).recognize(RgbImage(1, 1, intArrayOf(0))))
    }

    @Test
    fun japaneseTextGetsWideMarksAndNoSpaces() {
        fun read(text: String) = MangaOcrRecognizer.postProcess(text, text.indices.map { MangaBox(it / 100f, 0f, 0.01f, 1f) })
        val japanese = read("もう !!(怒)…")
        assertEquals("もう！！（怒）…", japanese.text)
        assertEquals(listOf(0, 1, 3, 4, 5, 6, 7, 8), japanese.characters.map { Math.round(it.x * 100) })
        assertEquals("OK! Go?", read("OK! Go? ").text)
        assertEquals(7, read("OK! Go? ").characters.size)
    }
}

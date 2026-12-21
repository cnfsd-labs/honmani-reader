package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.OnnxTensorValue
import app.honmani.reader.data.ocr.RgbImage
import org.junit.Assert.assertEquals
import org.junit.Test

class MangaOcrRecognizerTest {
    @Test
    fun preprocessConvertsToGrayscaleResizes224AndNormalizesToMinusOneToOne() {
        val black = RgbImage(10, 20, IntArray(200) { 0x000000 })
        val blackTensor = MangaOcrRecognizer.preprocess(black)
        assertEquals(3 * 224 * 224, blackTensor.size)
        assertEquals(-1.0f, blackTensor[0], 1e-5f)
        assertEquals(-1.0f, blackTensor[224 * 224], 1e-5f)
        assertEquals(-1.0f, blackTensor[2 * 224 * 224], 1e-5f)

        val white = RgbImage(16, 16, IntArray(256) { 0xFFFFFF })
        val whiteTensor = MangaOcrRecognizer.preprocess(white)
        assertEquals(1.0f, whiteTensor[0], 1e-5f)
        assertEquals(1.0f, whiteTensor[224 * 224], 1e-5f)
        assertEquals(1.0f, whiteTensor[2 * 224 * 224], 1e-5f)

        // Pure red (255, 0, 0) -> luminance ~ 76 -> replicated identically across all 3 channels.
        val red = RgbImage(8, 8, IntArray(64) { 0xFF0000 })
        val redTensor = MangaOcrRecognizer.preprocess(red)
        val plane = 224 * 224
        val expected = 76f / 127.5f - 1.0f
        assertEquals(expected, redTensor[0], 1e-4f)
        assertEquals(redTensor[0], redTensor[plane], 1e-6f)
        assertEquals(redTensor[0], redTensor[2 * plane], 1e-6f)
    }

    @Test
    fun decodeTokensSkipsSpecialTokensStripsSubwordMarkersWhitespaceAndNormalizesEllipses() {
        val vocab = listOf(
            "[PAD]", "[UNK]", "[CLS]", "[SEP]", "[MASK]",
            "お", "##は", "よ", "う", "　", " ", "…", "・", "。", "ジョ", "ン", "ス",
        )
        val tokens = listOf(
            2L, // [CLS] skipped
            4L, // [MASK] skipped
            5L, // お
            6L, // ##は -> は
            9L, // full-width space stripped
            7L, // よ
            10L, // ASCII space stripped
            8L, // う
            11L, // … -> ...
            12L, 12L, 12L, // ・・・ -> ... (combined with … becomes ......)
            3L, // [SEP] stops decoding
            13L, // trailing token after EOS ignored
        )
        assertEquals("おはよう......", MangaOcrRecognizer.decodeTokens(tokens, vocab))

        // Single middle dot in a katakana name is preserved.
        val nameTokens = listOf(2L, 14L, 15L, 12L, 16L, 3L)
        assertEquals("ジョン・ス", MangaOcrRecognizer.decodeTokens(nameTokens, vocab))
    }

    @Test
    fun recognizeRunsAutoregressiveLoopUntilEos() {
        val vocab = listOf("[PAD]", "[UNK]", "[CLS]", "[SEP]", "[MASK]", "猫", "##が", "い", "る")
        val targetSequence = listOf(5, 6, 7, 8, 3)

        val fakeEncoder = object : OnnxSession {
            override val inputNames = listOf("pixel_values")
            override val outputNames = listOf("last_hidden_state")
            override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> =
                mapOf("last_hidden_state" to OnnxTensorValue.FloatTensor(FloatArray(4), longArrayOf(1L, 2L, 2L)))
            override fun close() = Unit
        }
        val fakeDecoder = object : OnnxSession {
            override val inputNames = listOf("input_ids", "encoder_hidden_states", "encoder_attention_mask")
            override val outputNames = listOf("logits")
            override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> {
                val ids = inputs.getValue("input_ids") as OnnxTensorValue.LongTensor
                val step = ids.data.size - 1
                val nextId = targetSequence[step]
                val logits = FloatArray(ids.data.size * vocab.size) { -10f }
                logits[(ids.data.size - 1) * vocab.size + nextId] = 10f
                return mapOf(
                    "logits" to OnnxTensorValue.FloatTensor(
                        data = logits,
                        shape = longArrayOf(1L, ids.data.size.toLong(), vocab.size.toLong()),
                    ),
                )
            }
            override fun close() = Unit
        }

        val recognizer = MangaOcrRecognizer(fakeEncoder, fakeDecoder, vocab)
        val result = recognizer.recognize(RgbImage(32, 32, IntArray(1024) { 0xFFFFFF }))
        assertEquals("猫がいる", result)
    }
}

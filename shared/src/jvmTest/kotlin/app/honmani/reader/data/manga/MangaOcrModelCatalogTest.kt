package app.honmani.reader.data.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaOcrModelCatalogTest {
    @Test
    fun allThreeModelsArePinnedHttpsWithExactSizesAndSha256() {
        assertEquals(3, MangaOcrModelCatalog.ALL.size)
        val hexSha256 = Regex("^[0-9a-f]{64}$")

        for (spec in MangaOcrModelCatalog.ALL) {
            assertTrue("Expected https Hugging Face URL: ${spec.url}", spec.url.startsWith("https://huggingface.co/"))
            assertTrue("Expected commit-pinned resolve URL: ${spec.url}", "/resolve/" in spec.url)
            assertTrue("Expected positive byte size for ${spec.id}", spec.sizeBytes > 0L)
            assertTrue("Expected 64-char lowercase hex SHA-256 for ${spec.id}", hexSha256.matches(spec.sha256))
            assertTrue("Expected .onnx filename for ${spec.id}", spec.fileName.endsWith(".onnx"))
        }

        assertEquals(94_669_756L, MangaOcrModelCatalog.DETECTOR.sizeBytes)
        assertEquals("comictextdetector.pt.onnx", MangaOcrModelCatalog.DETECTOR.fileName)
        assertEquals(86_967_767L, MangaOcrModelCatalog.ENCODER.sizeBytes)
        assertEquals("encoder_model_quantized.onnx", MangaOcrModelCatalog.ENCODER.fileName)
        assertEquals(29_627_936L, MangaOcrModelCatalog.DECODER.sizeBytes)
        assertEquals("decoder_model_quantized.onnx", MangaOcrModelCatalog.DECODER.fileName)
        assertEquals(
            94_669_756L + 86_967_767L + 29_627_936L,
            MangaOcrModelCatalog.TOTAL_SIZE_BYTES,
        )
    }

    @Test
    fun vocabLoadsAll6144TokensWithExpectedSpecialTokens() {
        val vocab = MangaOcrModelCatalog.loadVocab()
        assertEquals(6144, vocab.size)
        assertEquals("[PAD]", vocab[0])
        assertEquals("[UNK]", vocab[1])
        assertEquals("[CLS]", vocab[2])
        assertEquals("[SEP]", vocab[3])
        assertEquals("[MASK]", vocab[4])
    }
}

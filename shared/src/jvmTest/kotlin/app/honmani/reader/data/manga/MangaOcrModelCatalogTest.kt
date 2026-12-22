package app.honmani.reader.data.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaOcrModelCatalogTest {
    @Test
    fun bothModelsArePinnedHttpsWithExactSizesAndSha256() {
        assertEquals(2, MangaOcrModelCatalog.ALL.size)
        val hexSha256 = Regex("^[0-9a-f]{64}$")

        for (spec in MangaOcrModelCatalog.ALL) {
            assertEquals("https://github.com/cnfsd-labs/honmani-reader/releases/download/ocr-models-1/${spec.fileName}", spec.url)
            assertTrue("Expected positive byte size for ${spec.id}", spec.sizeBytes > 0L)
            assertTrue("Expected 64-char lowercase hex SHA-256 for ${spec.id}", hexSha256.matches(spec.sha256))
            assertTrue("Expected .onnx filename for ${spec.id}", spec.fileName.endsWith(".onnx"))
        }

        assertEquals(29_127_212L + 49_812_847L, MangaOcrModelCatalog.TOTAL_SIZE_BYTES)
    }

    @Test
    fun theListOfCharactersIsComplete() {
        val vocab = MangaOcrModelCatalog.loadVocab()
        assertEquals(6817, vocab.size)
        assertEquals(6817, vocab.toSet().size)
        assertTrue(vocab.all { it.codePointCount(0, it.length) == 1 })
        assertEquals("!", vocab.first())
        assertEquals("\u309C", vocab.last())
        assertTrue(vocab.containsAll(listOf(" ", "あ", "ッ", "漢", "…", "♡")))
    }
}

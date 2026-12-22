package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OcrModelCatalogTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun catalogHasExactPinnedNdlV2Models() {
        assertEquals(4, OcrModelCatalog.models.size)

        val expected = listOf(
            Triple(
                "ndl-deim-s-q8.onnx",
                17_882_425L,
                "1b16eeb6d8bcd8174ed0c05889c9aca8870724542ed41f0353344edc2ff2ba1b",
            ),
            Triple(
                "ndl-parseq-30-q8.onnx",
                20_500_079L,
                "b541c41001ccd6d11ef8a3a4c12cc7aa10d6745d0ba03cd58011c7913893c7c7",
            ),
            Triple(
                "ndl-parseq-50-q8.onnx",
                20_635_407L,
                "8fba6cb7f480cd3247e83735552fd32f7908102d303d568a3c17e84e54bffb9a",
            ),
            Triple(
                "ndl-parseq-100-q8.onnx",
                21_010_594L,
                "0f1ec52764fc9f60c1d353e998812420aa3c2d4f6a2869c7e2fa97f5fe54c94a",
            ),
        )

        val shaRegex = Regex("^[0-9a-f]{64}$")
        expected.forEachIndexed { i, (fileName, size, sha) ->
            val spec = OcrModelCatalog.models[i]
            assertEquals(fileName, spec.fileName)
            assertEquals("https://github.com/cnfsd-labs/honmani-reader/releases/download/ocr-models-1/$fileName", spec.url)
            assertEquals(size, spec.sizeBytes)
            assertEquals(sha, spec.sha256)
            assertTrue("SHA-256 must be 64 lowercase hex chars", shaRegex.matches(spec.sha256))
        }

        assertEquals(
            17_882_425L + 20_500_079L + 20_635_407L + 21_010_594L,
            OcrModelCatalog.totalSizeBytes,
        )
    }

    @Test
    fun charsetLoaderReturnsExact7141EntriesWithLeadingSpace() {
        val charset = OcrModelCatalog.charsetLoader()
        assertEquals(7_141, charset.size)
        assertEquals(" ", charset[0])
        assertEquals("!", charset[1])
        assertTrue(charset.contains("あ"))
        assertTrue(charset.contains("漢"))
        assertTrue(charset.contains("。"))
        assertTrue(charset.contains("、"))
    }

    @Test
    fun computeSha256MatchesKnownDigest() {
        val file = folder.newFile("sample.bin")
        file.writeBytes("honmani".toByteArray(Charsets.UTF_8))
        val digest = computeSha256(file)
        assertEquals(64, digest.length)
        assertEquals(digest, computeSha256(file))

        val empty = folder.newFile("empty.bin")
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            computeSha256(empty),
        )
    }

    @Test
    fun modelStoreTracksInstalledStateAndDeleteAll() {
        val specA = OcrModelSpec("a", "a.onnx", "https://example.invalid/a.onnx", 4L, "0".repeat(64))
        val specB = OcrModelSpec("b", "b.onnx", "https://example.invalid/b.onnx", 6L, "1".repeat(64))
        val store = OcrModelStore(folder.root, models = listOf(specA, specB))

        assertFalse(store.checkInstalled())
        assertEquals(0L, store.installedBytes())

        store.modelsDir.mkdirs()
        store.modelFile(specA).writeBytes(ByteArray(4))
        assertFalse(store.checkInstalled())
        assertEquals(4L, store.installedBytes())

        store.modelFile(specB).writeBytes(ByteArray(6))
        assertTrue(store.checkInstalled())
        assertTrue(store.isInstalled.value)
        assertEquals(10L, store.installedBytes())

        store.deleteAll()
        assertFalse(store.checkInstalled())
        assertFalse(store.isInstalled.value)
        assertEquals(0L, store.installedBytes())
    }
}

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
                "deim-s-1024x1024-261124.onnx",
                40_280_965L,
                "f9a41c8453dd687f370bee199fd6d47ecf583cc14f1d839a0b416db39b356e8c",
            ),
            Triple(
                "parseq-ndl-24x256-30-tiny-499epoch-261124.onnx",
                36_738_502L,
                "063ec5b3201bce79d56c3ad73b5726cf76ec6a82f42e11a89466ae683755296c",
            ),
            Triple(
                "parseq-ndl-24x384-50-tiny-278epoch-261124.onnx",
                37_808_553L,
                "d3dd9e7733aeff5c9f50687c7da6e8d01915a0bf07cfbefe1d9ac58241c61471",
            ),
            Triple(
                "parseq-ndl-24x768-100-tiny-153epoch-261124.onnx",
                42_588_187L,
                "06462b0dbd5b0b8508545c8c3d485cf20dbf4ffa652fe145e69c9e7457080602",
            ),
        )

        val shaRegex = Regex("^[0-9a-f]{64}$")
        expected.forEachIndexed { i, (fileName, size, sha) ->
            val spec = OcrModelCatalog.models[i]
            assertEquals(fileName, spec.fileName)
            assertEquals("https://lab.ndl.go.jp/dataset/ndlocr-lite/onnx/v2/$fileName", spec.url)
            assertEquals(size, spec.sizeBytes)
            assertEquals(sha, spec.sha256)
            assertTrue("SHA-256 must be 64 lowercase hex chars", shaRegex.matches(spec.sha256))
        }

        assertEquals(
            40_280_965L + 36_738_502L + 37_808_553L + 42_588_187L,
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

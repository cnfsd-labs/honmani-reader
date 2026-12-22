package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OcrModelCatalog
import java.io.BufferedReader
import java.io.InputStreamReader

/** Pinned metadata for one ONNX model artifact used by the on-device manga OCR pipeline. */
data class MangaOcrModelSpec(
    val id: String,
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
)

/**
 * The models that find and read speech bubbles, and the bundled list of characters. They come from Honmani's own
 * release, made by `scripts/ocr-models/build_models.py`; each is checked by its exact length and SHA-256.
 */
object MangaOcrModelCatalog {
    const val VOCAB_RESOURCE_PATH = "/app/honmani/reader/data/manga/charspot-vocab.txt"
    const val EXPECTED_VOCAB_SIZE = 6817

    val DETECTOR = MangaOcrModelSpec(
        id = "comic-text-detector",
        fileName = "comic-text-detector-boxes.onnx",
        url = "${OcrModelCatalog.BASE_URL}comic-text-detector-boxes.onnx",
        sizeBytes = 29_127_212L,
        sha256 = "d92958fc0e73fbde5d26e4f8512b2298a7308cb70d2ba1303c4eec67d58aff03",
    )

    val RECOGNIZER = MangaOcrModelSpec(
        id = "charspot-base",
        fileName = "charspot-base-q8.onnx",
        url = "${OcrModelCatalog.BASE_URL}charspot-base-q8.onnx",
        sizeBytes = 49_812_847L,
        sha256 = "1dd79d9ca25ee512a9791627fdf5844383055282177679cb6462046e34715175",
    )

    val ALL: List<MangaOcrModelSpec> = listOf(DETECTOR, RECOGNIZER)

    val TOTAL_SIZE_BYTES: Long = ALL.sumOf { it.sizeBytes }

    @Volatile
    private var cachedVocab: List<String>? = null

    /** Loads the bundled 6,817 characters CharSpot knows from classpath resources. */
    fun loadVocab(): List<String> {
        cachedVocab?.let { return it }
        val stream = MangaOcrModelCatalog::class.java.getResourceAsStream(VOCAB_RESOURCE_PATH)
            ?: Thread.currentThread().contextClassLoader
                ?.getResourceAsStream(VOCAB_RESOURCE_PATH.removePrefix("/"))
            ?: error("Bundled CharSpot vocabulary resource not found at $VOCAB_RESOURCE_PATH")
        val tokens = stream.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                reader.readLines()
            }
        }
        check(tokens.size == EXPECTED_VOCAB_SIZE) {
            "Expected $EXPECTED_VOCAB_SIZE CharSpot characters, found ${tokens.size}"
        }
        cachedVocab = tokens
        return tokens
    }
}

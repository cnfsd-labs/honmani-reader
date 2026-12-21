package app.honmani.reader.data.manga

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
 * Catalog of pinned Hugging Face ONNX weights and bundled vocabulary for manga bubble detection
 * and recognition. All URLs are commit-pinned and verified by exact byte length and SHA-256.
 */
object MangaOcrModelCatalog {
    const val VOCAB_RESOURCE_PATH = "/app/honmani/reader/data/manga/manga-ocr-vocab.txt"
    const val EXPECTED_VOCAB_SIZE = 6144

    val DETECTOR = MangaOcrModelSpec(
        id = "comic-text-detector",
        fileName = "comictextdetector.pt.onnx",
        url = "https://huggingface.co/dreMaz/mit_models/resolve/b7e650e27c946a8449d434e14d53128d00b300e3/comictextdetector.pt.onnx",
        sizeBytes = 94_669_756L,
        sha256 = "1a86ace74961413cbd650002e7bb4dcec4980ffa21b2f19b86933372071d718f",
    )

    val ENCODER = MangaOcrModelSpec(
        id = "manga-ocr-encoder",
        fileName = "encoder_model_quantized.onnx",
        url = "https://huggingface.co/onnx-community/manga-ocr-base-ONNX/resolve/f9023406bb2f6b17df67bc4a327c56ecd20611f0/onnx/encoder_model_quantized.onnx",
        sizeBytes = 86_967_767L,
        sha256 = "ddd1af56963093795705fa38da6ce7e6567d1658e7c7359db7e13fcd37dbf279",
    )

    val DECODER = MangaOcrModelSpec(
        id = "manga-ocr-decoder",
        fileName = "decoder_model_quantized.onnx",
        url = "https://huggingface.co/onnx-community/manga-ocr-base-ONNX/resolve/f9023406bb2f6b17df67bc4a327c56ecd20611f0/onnx/decoder_model_quantized.onnx",
        sizeBytes = 29_627_936L,
        sha256 = "2e7177d2b0a59f1c612b694ed70c13971bee765cc2b2bc7bc9376e4753652f27",
    )

    val ALL: List<MangaOcrModelSpec> = listOf(DETECTOR, ENCODER, DECODER)

    val TOTAL_SIZE_BYTES: Long = ALL.sumOf { it.sizeBytes }

    @Volatile
    private var cachedVocab: List<String>? = null

    /** Loads the bundled 6,144-token manga-ocr vocabulary from classpath resources. */
    fun loadVocab(): List<String> {
        cachedVocab?.let { return it }
        val stream = MangaOcrModelCatalog::class.java.getResourceAsStream(VOCAB_RESOURCE_PATH)
            ?: Thread.currentThread().contextClassLoader
                ?.getResourceAsStream(VOCAB_RESOURCE_PATH.removePrefix("/"))
            ?: error("Bundled manga-ocr vocabulary resource not found at $VOCAB_RESOURCE_PATH")
        val tokens = stream.use { input ->
            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                reader.readLines()
            }
        }
        check(tokens.size == EXPECTED_VOCAB_SIZE) {
            "Expected $EXPECTED_VOCAB_SIZE manga-ocr vocab tokens, found ${tokens.size}"
        }
        cachedVocab = tokens
        return tokens
    }
}

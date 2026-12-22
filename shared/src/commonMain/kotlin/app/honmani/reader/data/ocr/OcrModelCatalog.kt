package app.honmani.reader.data.ocr

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** A pinned NDLOCR-Lite ONNX model file downloaded on demand. */
data class OcrModelSpec(
    val id: String,
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
)

/** Computes the lowercase hex SHA-256 digest of [file] using a streaming 64 KB buffer. */
fun computeSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/**
 * NDLOCR-Lite v2 of the National Diet Library of Japan (CC BY 4.0) in a smaller and faster form, made by
 * `scripts/ocr-models/build_models.py` and downloaded from Honmani's own release, along with the bundled
 * 7,141-character recognition charset.
 */
object OcrModelCatalog {
    const val BASE_URL = "https://github.com/cnfsd-labs/honmani-reader/releases/download/ocr-models-1/"
    const val CHARSET_RESOURCE_PATH = "/app/honmani/reader/data/ocr/ndl-charset.txt"

    val layoutModel = OcrModelSpec(
        id = "deim-layout",
        fileName = "ndl-deim-s-q8.onnx",
        url = "${BASE_URL}ndl-deim-s-q8.onnx",
        sizeBytes = 17_882_425L,
        sha256 = "1b16eeb6d8bcd8174ed0c05889c9aca8870724542ed41f0353344edc2ff2ba1b",
    )

    val parseq30Model = OcrModelSpec(
        id = "parseq-30",
        fileName = "ndl-parseq-30-q8.onnx",
        url = "${BASE_URL}ndl-parseq-30-q8.onnx",
        sizeBytes = 20_500_079L,
        sha256 = "b541c41001ccd6d11ef8a3a4c12cc7aa10d6745d0ba03cd58011c7913893c7c7",
    )

    val parseq50Model = OcrModelSpec(
        id = "parseq-50",
        fileName = "ndl-parseq-50-q8.onnx",
        url = "${BASE_URL}ndl-parseq-50-q8.onnx",
        sizeBytes = 20_635_407L,
        sha256 = "8fba6cb7f480cd3247e83735552fd32f7908102d303d568a3c17e84e54bffb9a",
    )

    val parseq100Model = OcrModelSpec(
        id = "parseq-100",
        fileName = "ndl-parseq-100-q8.onnx",
        url = "${BASE_URL}ndl-parseq-100-q8.onnx",
        sizeBytes = 21_010_594L,
        sha256 = "0f1ec52764fc9f60c1d353e998812420aa3c2d4f6a2869c7e2fa97f5fe54c94a",
    )

    val models: List<OcrModelSpec> = listOf(
        layoutModel,
        parseq30Model,
        parseq50Model,
        parseq100Model,
    )

    val totalSizeBytes: Long = models.sumOf { it.sizeBytes }

    private val cachedCharset: List<String> by lazy { readCharsetFromClasspath() }

    /**
     * Loads the 7,141-character NDL PARSeq charset from the classpath resource.
     * Index 0 is a literal ASCII space (`" "`), so lines are preserved without trimming.
     */
    fun charsetLoader(): List<String> = cachedCharset

    private fun readCharsetFromClasspath(): List<String> {
        val stream = OcrModelCatalog::class.java.getResourceAsStream(CHARSET_RESOURCE_PATH)
            ?: Thread.currentThread().contextClassLoader
                ?.getResourceAsStream(CHARSET_RESOURCE_PATH.removePrefix("/"))
            ?: throw IOException("Missing bundled OCR charset resource: $CHARSET_RESOURCE_PATH")
        val lines = ArrayList<String>(7_200)
        stream.bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                lines.add(line)
            }
        }
        return lines
    }
}

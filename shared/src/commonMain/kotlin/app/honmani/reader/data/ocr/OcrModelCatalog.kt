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
 * Pinned NDLOCR-Lite v2 ONNX models published by the National Diet Library of Japan
 * (CC BY 4.0) along with the bundled 7,141-character recognition charset.
 */
object OcrModelCatalog {
    const val BASE_URL = "https://lab.ndl.go.jp/dataset/ndlocr-lite/onnx/v2/"
    const val CHARSET_RESOURCE_PATH = "/app/honmani/reader/data/ocr/ndl-charset.txt"

    val layoutModel = OcrModelSpec(
        id = "deim-layout",
        fileName = "deim-s-1024x1024-261124.onnx",
        url = "${BASE_URL}deim-s-1024x1024-261124.onnx",
        sizeBytes = 40_280_965L,
        sha256 = "f9a41c8453dd687f370bee199fd6d47ecf583cc14f1d839a0b416db39b356e8c",
    )

    val parseq30Model = OcrModelSpec(
        id = "parseq-30",
        fileName = "parseq-ndl-24x256-30-tiny-499epoch-261124.onnx",
        url = "${BASE_URL}parseq-ndl-24x256-30-tiny-499epoch-261124.onnx",
        sizeBytes = 36_738_502L,
        sha256 = "063ec5b3201bce79d56c3ad73b5726cf76ec6a82f42e11a89466ae683755296c",
    )

    val parseq50Model = OcrModelSpec(
        id = "parseq-50",
        fileName = "parseq-ndl-24x384-50-tiny-278epoch-261124.onnx",
        url = "${BASE_URL}parseq-ndl-24x384-50-tiny-278epoch-261124.onnx",
        sizeBytes = 37_808_553L,
        sha256 = "d3dd9e7733aeff5c9f50687c7da6e8d01915a0bf07cfbefe1d9ac58241c61471",
    )

    val parseq100Model = OcrModelSpec(
        id = "parseq-100",
        fileName = "parseq-ndl-24x768-100-tiny-153epoch-261124.onnx",
        url = "${BASE_URL}parseq-ndl-24x768-100-tiny-153epoch-261124.onnx",
        sizeBytes = 42_588_187L,
        sha256 = "06462b0dbd5b0b8508545c8c3d485cf20dbf4ffa652fe145e69c9e7457080602",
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

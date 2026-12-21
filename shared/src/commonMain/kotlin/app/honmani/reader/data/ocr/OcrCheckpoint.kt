package app.honmani.reader.data.ocr

import app.honmani.reader.data.readStored
import app.honmani.reader.data.writeTextAtomically
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A single recognized text or ruby line on a PDF page. */
@Serializable
data class OcrLine(
    val text: String,
    /** NDL layout class index (`0..16`, see [NdlLayoutClass]). */
    val classIndex: Int,
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    val score: Float = 1f,
) {
    val layoutClass: NdlLayoutClass? get() = NdlLayoutClass.fromIndex(classIndex)
    val width: Int get() = (x2 - x1).coerceAtLeast(0)
    val height: Int get() = (y2 - y1).coerceAtLeast(0)
    val centerX: Float get() = (x1 + x2) * 0.5f
    val centerY: Float get() = (y1 + y2) * 0.5f
}

/** Reference to a cropped figure JPEG saved inside the job work directory. */
@Serializable
data class OcrFigureRef(
    val fileName: String,
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    val width: Int,
    val height: Int,
)

/** Per-page OCR output persisted inside [OcrJobCheckpoint]. */
@Serializable
data class OcrPageResult(
    val pageIndex: Int,
    val pageWidth: Int,
    val pageHeight: Int,
    val lines: List<OcrLine>,
    val rubyBoxes: List<OcrLine> = emptyList(),
    val figures: List<OcrFigureRef> = emptyList(),
)

/**
 * Resumable on-disk checkpoint for an in-progress PDF OCR conversion.
 * Stored atomically at `<workDir>/checkpoint.json` alongside cropped figure JPEGs and cover JPEG.
 */
@Serializable
data class OcrJobCheckpoint(
    val version: Int = CURRENT_VERSION,
    val sourceHash: String,
    val title: String,
    val author: String? = null,
    val pageCount: Int,
    val coverFileName: String? = null,
    val completedPages: Map<Int, OcrPageResult> = emptyMap(),
) {
    /** Returns the lowest 0-based page index not yet completed, or `null` if all pages are done. */
    fun nextUncompletedPage(): Int? = (0 until pageCount).firstOrNull { it !in completedPages }

    /** Whether every page in `0 until pageCount` is present in [completedPages]. */
    val isAllPagesCompleted: Boolean
        get() = pageCount >= 0 && (0 until pageCount).all { it in completedPages }

    companion object {
        const val CURRENT_VERSION = 1
    }
}

/** Atomic JSON persistence for [OcrJobCheckpoint] and associated work-directory files. */
object OcrCheckpointStore {
    const val CHECKPOINT_FILE_NAME = "checkpoint.json"
    const val FIGURES_DIR_NAME = "figures"
    const val COVER_FILE_NAME = "cover.jpg"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun checkpointFile(workDir: File): File = File(workDir, CHECKPOINT_FILE_NAME)

    fun figuresDir(workDir: File): File = File(workDir, FIGURES_DIR_NAME)

    fun coverFile(workDir: File): File = File(workDir, COVER_FILE_NAME)

    fun save(workDir: File, checkpoint: OcrJobCheckpoint): Boolean {
        workDir.mkdirs()
        return writeTextAtomically(
            checkpointFile(workDir),
            json.encodeToString(OcrJobCheckpoint.serializer(), checkpoint),
        )
    }

    fun load(workDir: File): OcrJobCheckpoint? {
        val loaded = readStored(checkpointFile(workDir), null) { file ->
            json.decodeFromString(OcrJobCheckpoint.serializer(), file.readText())
        } ?: return null
        return loaded.takeIf { it.version == OcrJobCheckpoint.CURRENT_VERSION }
    }

    fun delete(workDir: File) {
        checkpointFile(workDir).delete()
        coverFile(workDir).delete()
        figuresDir(workDir).deleteRecursively()
    }
}

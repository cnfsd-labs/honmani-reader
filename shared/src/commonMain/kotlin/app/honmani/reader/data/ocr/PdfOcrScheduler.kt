package app.honmani.reader.data.ocr

import java.io.File
import kotlinx.coroutines.flow.StateFlow

/** Live state of the background PDF OCR -> EPUB conversion queue. */
sealed interface PdfOcrJobState {
    /** A conversion runs or waits to. */
    val isActive: Boolean get() = this is Queued || this is DownloadingModels || this is Running

    /** No PDF OCR job is queued, running, or waiting for acknowledgement. */
    data object Idle : PdfOcrJobState

    data class Queued(
        val jobId: String,
        val title: String,
        val pageCount: Int,
    ) : PdfOcrJobState

    data class DownloadingModels(
        val jobId: String,
        val title: String,
        val progress: OcrDownloadProgress,
    ) : PdfOcrJobState

    data class Running(
        val jobId: String,
        val title: String,
        val progress: PdfOcrProgress,
    ) : PdfOcrJobState

    data class Completed(
        val jobId: String,
        val title: String,
        /** The book it became; null for a conversion finished by an older version. */
        val bookId: Long?,
    ) : PdfOcrJobState

    data class Failed(
        val jobId: String,
        val title: String,
        val message: String,
        val cancelled: Boolean = false,
    ) : PdfOcrJobState
}

/**
 * Platform scheduler for long-running PDF OCR -> EPUB jobs (WorkManager foreground worker on
 * Android; coroutine background worker on desktop JVM).
 */
interface PdfOcrScheduler {
    val state: StateFlow<PdfOcrJobState>

    fun enqueue(pdfFile: File, title: String, sourceHash: String, pageCount: Int)

    fun cancel(jobId: String)

    fun dismissFinished()
}

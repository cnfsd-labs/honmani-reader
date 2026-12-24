package app.honmani.reader.desktop

import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.ocr.OcrModelStore
import app.honmani.reader.data.ocr.PdfOcrJobState
import app.honmani.reader.data.ocr.PdfOcrPipeline
import app.honmani.reader.data.ocr.PdfOcrScheduler
import app.honmani.reader.data.ocr.sweepAbandonedConversions
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.ocr.pdfOcrFailureText
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.download_failed_no_space
import app.honmani.reader.sharedui.resources.ocr_pdf_not_added
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coroutine-backed resumable [PdfOcrScheduler] for desktop JVM.
 *
 * Drives [OcrModelStore.downloadAll] (when needed), [PdfOcrPipeline.processPdf] with per-page
 * checkpoints under `<workRoot>/<sourceHash>/`, and [BookImporter.importGeneratedEpub] preserving
 * the original PDF's `sourceHash` so re-importing the same PDF deduplicates cleanly.
 */
class DesktopPdfOcrScheduler(
    private val modelStore: OcrModelStore,
    private val pipeline: PdfOcrPipeline,
    private val bookImporter: BookImporter,
    private val workRoot: File,
    private val scope: CoroutineScope,
    /** Where the library puts copies of picked PDFs. */
    private val pendingDir: File? = null,
) : PdfOcrScheduler {
    private val _state = MutableStateFlow<PdfOcrJobState>(PdfOcrJobState.Idle)
    override val state: StateFlow<PdfOcrJobState> = _state.asStateFlow()

    private val lock = Any()
    private val queue = ArrayDeque<QueuedJob>()
    private var activeJob: Job? = null
    private var activeJobId: String? = null

    init {
        scope.launch(Dispatchers.IO) {
            // Nothing is taken up again after a restart, so only the age counts.
            pendingDir?.let { sweepAbandonedConversions(it, workRoot) }
        }
    }

    override fun enqueue(pdfFile: File, title: String, sourceHash: String, pageCount: Int) {
        val jobId = UUID.randomUUID().toString()
        val effectiveTitle = title.ifBlank { pdfFile.nameWithoutExtension }
        synchronized(lock) {
            queue.addLast(QueuedJob(jobId, pdfFile, effectiveTitle, sourceHash, pageCount))
            if (activeJob == null || activeJob?.isCompleted == true) {
                _state.value = PdfOcrJobState.Queued(jobId, effectiveTitle, pageCount)
                startNextLocked()
            }
        }
    }

    override fun cancel(jobId: String) {
        synchronized(lock) {
            queue.removeAll { it.jobId == jobId }
            if (activeJobId == jobId) {
                activeJob?.cancel()
            }
        }
    }

    override fun dismissFinished() {
        synchronized(lock) {
            val current = _state.value
            if (current is PdfOcrJobState.Completed || current is PdfOcrJobState.Failed) {
                _state.value = PdfOcrJobState.Idle
            }
        }
    }

    private fun startNextLocked() {
        val next = queue.removeFirstOrNull() ?: run {
            activeJob = null
            activeJobId = null
            return
        }
        activeJobId = next.jobId
        _state.value = PdfOcrJobState.Queued(next.jobId, next.title, next.pageCount)
        activeJob = scope.launch(Dispatchers.Default) {
            try {
                if (!modelStore.checkInstalled()) {
                    modelStore.downloadAll { progress ->
                        _state.value = PdfOcrJobState.DownloadingModels(
                            jobId = next.jobId,
                            title = next.title,
                            progress = progress,
                        )
                    }
                }
                val safeHash = next.sourceHash.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                    .ifEmpty { next.jobId }
                val jobWorkDir = File(workRoot, safeHash)
                jobWorkDir.mkdirs()
                val outputEpub = File(jobWorkDir, "$safeHash.epub")

                pipeline.processPdf(
                    pdfFile = next.pdfFile,
                    workDir = jobWorkDir,
                    outputEpub = outputEpub,
                    title = next.title,
                    sourceHash = next.sourceHash,
                    onProgress = { progress ->
                        _state.value = PdfOcrJobState.Running(
                            jobId = next.jobId,
                            title = next.title,
                            progress = progress,
                        )
                    },
                )

                val importResult = bookImporter.importGeneratedEpub(
                    epubFile = outputEpub,
                    sourceHash = next.sourceHash,
                    displayName = "${next.title}.epub",
                )
                when (importResult) {
                    is BookImporter.Result.Added,
                    is BookImporter.Result.AlreadyInLibrary,
                    -> {
                        // Read on another device before: its progress and statistics join the book.
                        if (importResult is BookImporter.Result.Added) bookImporter.restoreFor(importResult.book)
                        jobWorkDir.deleteRecursively()
                        _state.value = PdfOcrJobState.Completed(
                            jobId = next.jobId,
                            title = next.title,
                            bookId = when (importResult) {
                                is BookImporter.Result.Added -> importResult.book.id
                                is BookImporter.Result.AlreadyInLibrary -> importResult.book.id
                                else -> null
                            },
                        )
                    }
                    else -> {
                        _state.value = PdfOcrJobState.Failed(
                            jobId = next.jobId,
                            title = next.title,
                            message = textOf(if (importResult == BookImporter.Result.NoSpace) Res.string.download_failed_no_space else Res.string.ocr_pdf_not_added),
                            cancelled = false,
                        )
                    }
                }
            } catch (e: CancellationException) {
                // Keep checkpoint intact so the user can resume cleanly later.
                _state.value = PdfOcrJobState.Failed(
                    jobId = next.jobId,
                    title = next.title,
                    message = "Cancelled",
                    cancelled = true,
                )
                throw e
            } catch (e: Throwable) {
                // Errors too: a missing native library or too little memory must not leave the job "running".
                HonmaniLog.w(TAG, "Desktop PDF OCR failed for ${next.title}", e)
                _state.value = PdfOcrJobState.Failed(
                    jobId = next.jobId,
                    title = next.title,
                    message = pdfOcrFailureText(e),
                    cancelled = false,
                )
            } finally {
                synchronized(lock) {
                    // Honmani's own copy of a picked PDF is only needed while a job wants it.
                    if (next.pdfFile.parentFile == pendingDir && queue.none { it.pdfFile == next.pdfFile }) next.pdfFile.delete()
                    if (activeJobId == next.jobId) {
                        activeJob = null
                        activeJobId = null
                        if (queue.isNotEmpty()) {
                            startNextLocked()
                        }
                    }
                }
            }
        }
    }

    private data class QueuedJob(
        val jobId: String,
        val pdfFile: File,
        val title: String,
        val sourceHash: String,
        val pageCount: Int,
    )

    private companion object {
        const val TAG = "Honmani.ocr"
    }
}

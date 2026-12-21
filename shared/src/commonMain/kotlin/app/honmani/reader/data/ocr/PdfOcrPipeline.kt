package app.honmani.reader.data.ocr

import app.honmani.reader.data.writeAtomically
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Current stage of a PDF OCR -> EPUB conversion run. */
enum class PdfOcrStage {
    PREPARING,
    RECOGNIZING_PAGES,
    ASSEMBLING_EPUB,
    DONE,
}

/** Progress snapshot emitted while [PdfOcrPipeline.processPdf] runs. */
data class PdfOcrProgress(
    val stage: PdfOcrStage,
    val completedPages: Int,
    val totalPages: Int,
    val estimatedSecondsRemaining: Int? = null,
) {
    val fraction: Float
        get() = if (totalPages > 0) (completedPages.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * End-to-end resumable Japanese PDF OCR -> EPUB 3 pipeline backed by NDLOCR-Lite v2 ONNX models.
 * Renders one page at a time, checkpoints each completed page atomically to `<workDir>/checkpoint.json`,
 * honors coroutine cancellation cleanly, closes ONNX sessions before EPUB assembly, and produces a
 * reflowable vertical/horizontal Japanese EPUB 3 with TOC, cover, figures, and ruby markup.
 */
class PdfOcrPipeline(
    private val modelStore: OcrModelStore,
    private val openSession: (File, Int) -> OnnxSession = { file, threads -> OnnxRuntime.openSession(file, threads) },
    private val openPdf: (File) -> PdfPageSource = ::openPdfPageSource,
    private val intraOpThreads: Int = DEFAULT_INTRA_OP_THREADS,
    private val renderDpi: Int = PdfPageSource.DEFAULT_RENDER_DPI,
    private val maxDimension: Int = PdfPageSource.DEFAULT_MAX_DIMENSION,
) {
    /**
     * Converts [pdfFile] into an EPUB 3 at [outputEpub], storing resumable checkpoints and figure
     * crops in [workDir]. Resumes automatically from the next uncompleted page if a matching
     * checkpoint for [sourceHash] already exists in [workDir].
     */
    suspend fun processPdf(
        pdfFile: File,
        workDir: File,
        outputEpub: File,
        title: String,
        author: String? = null,
        sourceHash: String,
        onProgress: suspend (PdfOcrProgress) -> Unit = {},
    ): File = withContext(Dispatchers.Default) {
        check(modelStore.checkInstalled()) {
            "NDLOCR-Lite models must be downloaded before running PDF OCR"
        }
        workDir.mkdirs()
        onProgress(PdfOcrProgress(PdfOcrStage.PREPARING, completedPages = 0, totalPages = 0))

        val metadata: PdfMetadata
        var checkpoint: OcrJobCheckpoint

        openPdf(pdfFile).use { pdf ->
            metadata = pdf.metadata
            val pageCount = metadata.pageCount
            val effectiveTitle = title.ifBlank { metadata.title ?: pdfFile.nameWithoutExtension }
            val effectiveAuthor = author?.takeIf { it.isNotBlank() } ?: metadata.author

            val existing = OcrCheckpointStore.load(workDir)
            checkpoint = if (
                existing != null &&
                existing.sourceHash == sourceHash &&
                existing.pageCount == pageCount
            ) {
                existing.copy(title = effectiveTitle, author = effectiveAuthor)
            } else {
                OcrJobCheckpoint(
                    sourceHash = sourceHash,
                    title = effectiveTitle,
                    author = effectiveAuthor,
                    pageCount = pageCount,
                )
            }

            onProgress(
                PdfOcrProgress(
                    stage = PdfOcrStage.RECOGNIZING_PAGES,
                    completedPages = checkpoint.completedPages.size,
                    totalPages = pageCount,
                ),
            )

            if (!checkpoint.isAllPagesCompleted) {
                val charset = OcrModelCatalog.charsetLoader()
                var layoutSession: OnnxSession? = null
                var parseq30Session: OnnxSession? = null
                var parseq50Session: OnnxSession? = null
                var parseq100Session: OnnxSession? = null
                try {
                    coroutineContext.ensureActive()
                    layoutSession = openSession(modelStore.modelFile(OcrModelCatalog.layoutModel), intraOpThreads)
                    parseq30Session = openSession(modelStore.modelFile(OcrModelCatalog.parseq30Model), intraOpThreads)
                    parseq50Session = openSession(modelStore.modelFile(OcrModelCatalog.parseq50Model), intraOpThreads)
                    parseq100Session = openSession(modelStore.modelFile(OcrModelCatalog.parseq100Model), intraOpThreads)

                    val detector = DeimLayoutDetector(layoutSession)
                    val recognizer = ParseqRecognizer(parseq30Session, parseq50Session, parseq100Session, charset)
                    val figuresDir = OcrCheckpointStore.figuresDir(workDir)

                    var sessionPagesDone = 0
                    var sessionElapsedNanos = 0L

                    for (pageIndex in 0 until pageCount) {
                        coroutineContext.ensureActive()
                        if (pageIndex in checkpoint.completedPages) continue

                        val startNanos = System.nanoTime()
                        val pageImage = pdf.renderPage(pageIndex, dpi = renderDpi, maxDimension = maxDimension)

                        var coverFileName = checkpoint.coverFileName
                        if (pageIndex == 0 && coverFileName == null) {
                            val coverBytes = OcrPostProcessor.encodeCover(pageImage)
                            val coverFile = OcrCheckpointStore.coverFile(workDir)
                            if (writeAtomically(coverFile) { it.writeBytes(coverBytes) }) {
                                coverFileName = OcrCheckpointStore.COVER_FILE_NAME
                            }
                        }

                        coroutineContext.ensureActive()
                        val detections = detector.detect(pageImage)
                        val figures = OcrPostProcessor.cropFigures(
                            pageImage = pageImage,
                            detections = detections,
                            pageIndex = pageIndex,
                            figuresDir = figuresDir,
                        )

                        val recognizedLines = ArrayList<OcrLine>()
                        val recognizedRubies = ArrayList<OcrLine>()

                        for (det in detections) {
                            coroutineContext.ensureActive()
                            if (det.layoutClass.isHeaderFooterBlock) continue
                            if (!det.layoutClass.isTextLine && det.layoutClass != NdlLayoutClass.BLOCK_RUBI) continue
                            if (det.width <= 0 || det.height <= 0) continue

                            val crop = pageImage.crop(det.x1, det.y1, det.width, det.height)
                            val text = recognizer.recognizeLine(crop, det.predCharCount)
                            if (text.isBlank()) continue

                            val ocrLine = OcrLine(
                                text = text,
                                classIndex = det.layoutClass.classIndex,
                                x1 = det.x1,
                                y1 = det.y1,
                                x2 = det.x2,
                                y2 = det.y2,
                                score = det.score,
                            )
                            if (det.layoutClass == NdlLayoutClass.BLOCK_RUBI) {
                                recognizedRubies.add(ocrLine)
                            } else {
                                recognizedLines.add(ocrLine)
                            }
                        }

                        val pageResult = OcrPageResult(
                            pageIndex = pageIndex,
                            pageWidth = pageImage.width,
                            pageHeight = pageImage.height,
                            lines = recognizedLines,
                            rubyBoxes = recognizedRubies,
                            figures = figures,
                        )
                        checkpoint = checkpoint.copy(
                            coverFileName = coverFileName,
                            completedPages = checkpoint.completedPages + (pageIndex to pageResult),
                        )
                        OcrCheckpointStore.save(workDir, checkpoint)

                        sessionPagesDone++
                        sessionElapsedNanos += (System.nanoTime() - startNanos).coerceAtLeast(1L)
                        val remainingPages = (pageCount - checkpoint.completedPages.size).coerceAtLeast(0)
                        val avgSecondsPerPage = (sessionElapsedNanos / sessionPagesDone.toDouble()) / 1_000_000_000.0
                        val etaSeconds = if (remainingPages > 0) {
                            (avgSecondsPerPage * remainingPages).roundToInt().coerceAtLeast(1)
                        } else {
                            0
                        }
                        onProgress(
                            PdfOcrProgress(
                                stage = PdfOcrStage.RECOGNIZING_PAGES,
                                completedPages = checkpoint.completedPages.size,
                                totalPages = pageCount,
                                estimatedSecondsRemaining = etaSeconds,
                            ),
                        )
                    }
                } finally {
                    runCatching { layoutSession?.close() }
                    runCatching { parseq30Session?.close() }
                    runCatching { parseq50Session?.close() }
                    runCatching { parseq100Session?.close() }
                }
            }
        }

        coroutineContext.ensureActive()
        onProgress(
            PdfOcrProgress(
                stage = PdfOcrStage.ASSEMBLING_EPUB,
                completedPages = checkpoint.pageCount,
                totalPages = checkpoint.pageCount,
                estimatedSecondsRemaining = 1,
            ),
        )

        val orderedRawPages = (0 until checkpoint.pageCount).map { idx ->
            checkpoint.completedPages[idx] ?: OcrPageResult(
                pageIndex = idx,
                pageWidth = 0,
                pageHeight = 0,
                lines = emptyList(),
            )
        }

        val direction = OcrPostProcessor.detectWritingDirection(orderedRawPages)
        val processedPages = OcrPostProcessor.processPages(orderedRawPages, direction = direction)

        // Chapter detection runs on the header/footer-stripped, reading-order-sorted pages.
        val orderedForChapters = processedPages.map { p ->
            OcrPageResult(
                pageIndex = p.pageIndex,
                pageWidth = p.pageWidth,
                pageHeight = p.pageHeight,
                lines = p.lines.map { it.line },
                figures = p.figures,
            )
        }
        val detectedChapters = ChapterDetector.detect(
            pages = orderedForChapters,
            outline = metadata.outline,
            direction = direction,
            bookTitle = checkpoint.title,
        )

        val figuresDir = OcrCheckpointStore.figuresDir(workDir)
        val figureBytes = LinkedHashMap<String, ByteArray>()
        val epubChapters = detectedChapters.mapIndexed { idx, chapter ->
            val nextChapter = detectedChapters.getOrNull(idx + 1)
            val slicePages = sliceChapterPages(processedPages, chapter, nextChapter)
            for (page in slicePages) {
                for (fig in page.figures) {
                    if (fig.fileName !in figureBytes) {
                        val file = resolveContainedFile(figuresDir, fig.fileName)
                        if (file != null && file.isFile) {
                            runCatching { figureBytes[fig.fileName] = file.readBytes() }
                                .onFailure { HonmaniLog.w(TAG, "Could not read figure ${fig.fileName}", it) }
                        }
                    }
                }
            }
            val blocks = OcrPostProcessor.assembleBlocks(
                pages = slicePages,
                direction = direction,
                chapterHeading = chapter.title,
                skipFirstHeadingText = chapter.source == DetectedChapter.Source.HEURISTIC,
            )
            OcrEpubChapter(title = chapter.title, blocks = blocks)
        }

        val coverBytes = checkpoint.coverFileName?.let {
            val file = resolveContainedFile(workDir, it)
            if (file != null && file.isFile) runCatching { file.readBytes() }.getOrNull() else null
        }

        val epubBook = OcrEpubBook(
            title = checkpoint.title,
            author = checkpoint.author,
            direction = direction,
            coverJpeg = coverBytes,
            chapters = epubChapters,
            figures = figureBytes,
        )
        PdfOcrEpub.write(
            book = epubBook,
            identifier = "urn:sha256:$sourceHash",
            target = outputEpub,
        )

        onProgress(
            PdfOcrProgress(
                stage = PdfOcrStage.DONE,
                completedPages = checkpoint.pageCount,
                totalPages = checkpoint.pageCount,
                estimatedSecondsRemaining = 0,
            ),
        )
        outputEpub
    }

    private fun sliceChapterPages(
        pages: List<ProcessedPage>,
        chapter: DetectedChapter,
        nextChapter: DetectedChapter?,
    ): List<ProcessedPage> {
        val result = ArrayList<ProcessedPage>(chapter.pageCount + 1)
        val start = chapter.startPage.coerceIn(0, pages.size)
        val end = chapter.endPage.coerceIn(start, pages.size)
        for (p in start until end) {
            val page = pages[p]
            val sliced = if (p == start && chapter.startLineIndex > 0) {
                page.copy(lines = page.lines.drop(chapter.startLineIndex))
            } else {
                page
            }
            result.add(sliced)
        }
        // If the next chapter begins mid-page on `end`, lines before its heading belong to this chapter.
        if (nextChapter != null && nextChapter.startPage == end && nextChapter.startLineIndex > 0 && end < pages.size) {
            val boundaryPage = pages[end]
            val leadingLines = boundaryPage.lines.take(nextChapter.startLineIndex)
            if (leadingLines.isNotEmpty()) {
                result.add(boundaryPage.copy(lines = leadingLines, figures = emptyList()))
            }
        }
        return result
    }

    private fun resolveContainedFile(dir: File, name: String): File? {
        if (name.isBlank() || name == "." || name == ".." || '/' in name || '\\' in name) return null
        return try {
            val basePath = dir.canonicalPath + File.separator
            val candidate = File(dir, name)
            if (candidate.canonicalPath.startsWith(basePath)) candidate else null
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val TAG = "Honmani.ocr"
        const val DEFAULT_INTRA_OP_THREADS = 2
        private const val ESTIMATED_SECONDS_PER_PAGE = 2

        /**
         * Rough upfront time estimate in minutes for the PDF OCR confirmation sheet
         * (assuming ~2 seconds/page on-device CPU inference, always at least 1 minute).
         */
        fun estimateMinutes(pageCount: Int): Int {
            val pages = pageCount.coerceAtLeast(1)
            return ((pages * ESTIMATED_SECONDS_PER_PAGE + 59) / 60).coerceAtLeast(1)
        }
    }
}

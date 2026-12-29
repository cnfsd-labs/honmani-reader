package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OcrThreads
import app.honmani.reader.data.ocr.OnnxRuntime
import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.ocr.RgbImage
import app.honmani.reader.data.ocr.mapParallel
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Execution status for background batch chapter OCR jobs. */
enum class MangaOcrJobStatus {
    IDLE,
    RUNNING,
    COMPLETED,
    CANCELLED,
    FAILED,
}

/** Snapshot of an active or recently finished chapter OCR job for UI progress banners. */
data class MangaOcrJobState(
    val status: MangaOcrJobStatus = MangaOcrJobStatus.IDLE,
    val seriesId: String? = null,
    val chapterKey: String? = null,
    val chapterTitle: String? = null,
    val completedPages: Int = 0,
    val totalPages: Int = 0,
    val errorMessage: String? = null,
    /** Nobody asked for it ([MangaReadAhead]): it makes way for a chapter the reader wants. */
    val inAdvance: Boolean = false,
)

/** Abstraction for scheduling and cancelling batch chapter OCR (foreground service on Android or coroutine worker on desktop). */
interface MangaOcrScheduler {
    val state: StateFlow<MangaOcrJobState>

    fun enqueue(
        seriesId: String,
        chapterKey: String,
        chapterTitle: String,
        pageCount: Int,
        pageLoader: suspend (Int) -> RgbImage?,
        mokuroPages: Map<Int, MangaPageOcr> = emptyMap(),
        rightToLeft: Boolean = true,
        /** Not asked for by the reader ([MangaReadAhead]): it can wait for a charged battery and never replaces a job. */
        inAdvance: Boolean = false,
    ): Boolean

    /** Returns once [state] tells about jobs left from before the app started. */
    suspend fun ready() = Unit

    fun cancel(seriesId: String? = null, chapterKey: String? = null)

    fun dismissFinished()
}

/** Default coroutine-backed [MangaOcrScheduler] suitable for desktop and unit tests. */
class CoroutineMangaOcrScheduler(
    private val service: MangaPageOcrService,
    private val scope: CoroutineScope,
) : MangaOcrScheduler {
    private val _state = MutableStateFlow(MangaOcrJobState())
    override val state: StateFlow<MangaOcrJobState> = _state.asStateFlow()

    private val lock = Any()
    private var activeJob: Job? = null
    private var generation = 0L

    override fun enqueue(
        seriesId: String,
        chapterKey: String,
        chapterTitle: String,
        pageCount: Int,
        pageLoader: suspend (Int) -> RgbImage?,
        mokuroPages: Map<Int, MangaPageOcr>,
        rightToLeft: Boolean,
        inAdvance: Boolean,
    ): Boolean {
        synchronized(lock) {
            if (inAdvance && _state.value.status == MangaOcrJobStatus.RUNNING) return false
            activeJob?.cancel()
            _state.value = MangaOcrJobState(
                status = MangaOcrJobStatus.RUNNING,
                seriesId = seriesId,
                chapterKey = chapterKey,
                chapterTitle = chapterTitle,
                completedPages = 0,
                totalPages = pageCount.coerceAtLeast(0),
                inAdvance = inAdvance,
            )
            val job = ++generation
            fun report(change: (MangaOcrJobState) -> MangaOcrJobState) = synchronized(lock) {
                // A job that was replaced or cancelled has nothing to say about the one running now.
                if (job == generation) _state.value = change(_state.value)
            }
            activeJob = scope.launch(Dispatchers.Default) {
                try {
                    service.ocrChapter(
                        seriesId = seriesId,
                        chapterKey = chapterKey,
                        pageCount = pageCount,
                        pageLoader = pageLoader,
                        mokuroPages = mokuroPages,
                        rightToLeft = rightToLeft,
                        onProgress = { completed, total ->
                            report { it.copy(
                                completedPages = completed,
                                totalPages = total,
                            ) }
                        },
                    )
                    report { it.copy(
                        status = MangaOcrJobStatus.COMPLETED,
                        completedPages = pageCount.coerceAtLeast(0),
                    ) }
                } catch (e: CancellationException) {
                    report { it.copy(status = MangaOcrJobStatus.CANCELLED) }
                    throw e
                } catch (e: Throwable) {
                    // Errors too: a missing native library or too little memory must not leave it "running".
                    HonmaniLog.w(TAG, "Batch manga OCR failed for $seriesId/$chapterKey", e)
                    report { it.copy(
                        status = MangaOcrJobStatus.FAILED,
                        errorMessage = e.message ?: e.javaClass.simpleName,
                    ) }
                }
            }
        }
        return true
    }

    override fun cancel(seriesId: String?, chapterKey: String?) {
        synchronized(lock) {
            val current = _state.value
            if (seriesId != null && current.seriesId != seriesId) return
            if (chapterKey != null && current.chapterKey != chapterKey) return
            generation++
            activeJob?.cancel()
            activeJob = null
            if (current.status == MangaOcrJobStatus.RUNNING) {
                _state.value = current.copy(status = MangaOcrJobStatus.CANCELLED)
            }
        }
    }

    override fun dismissFinished() {
        synchronized(lock) {
            val status = _state.value.status
            if (status != MangaOcrJobStatus.RUNNING) {
                _state.value = MangaOcrJobState()
            }
        }
    }

    private companion object {
        const val TAG = "Honmani.manga.ocr"
    }
}

/**
 * Coordinates on-device manga OCR for page viewing, lookahead prefetch, manual region scanning,
 * single-bubble re-reads (with optional NDL OCR or AI Vision fallbacks), and batch chapter OCR.
 *
 * Lazily opens and reuses ONNX Runtime sessions behind a [Mutex] and [ReentrantLock] so inference
 * never races with [close].
 */
class MangaPageOcrService(
    private val modelStore: MangaOcrModelStore,
    private val cache: MangaOcrCache,
    private val sessionFactory: (File, Int) -> OnnxSession = { file, threads -> OnnxRuntime.openSession(file, threads) },
    private val ndlOcrFallback: (suspend (RgbImage) -> String)? = null,
    private val aiVisionFallback: (suspend (ByteArray) -> Result<String>)? = null,
    private val vocabProvider: () -> List<String> = { MangaOcrModelCatalog.loadVocab() },
    private val threads: OcrThreads = OcrThreads(),
) : AutoCloseable {
    private val inferenceMutex = Mutex()
    private val sessionLock = ReentrantLock()
    private val prefetchLock = Any()

    private var detectorSession: OnnxSession? = null
    private var recognizerSession: OnnxSession? = null
    private var detector: ComicTextDetector? = null
    private var recognizer: MangaOcrRecognizer? = null
    private var prefetchJob: Job? = null

    /**
     * Returns OCR results for one manga page, checking in priority order:
     * 1. Pre-computed [mokuroPage] sidecar (zero OCR compute)
     * 2. Disk [MangaOcrCache]
     * 3. On-device [ComicTextDetector] + [MangaOcrRecognizer], persisted to [cache].
     */
    suspend fun ocrPage(
        seriesId: String,
        chapterKey: String,
        pageIndex: Int,
        image: RgbImage,
        mokuroPage: MangaPageOcr? = null,
        rightToLeft: Boolean = true,
        forceRecompute: Boolean = false,
    ): MangaPageOcr {
        if (mokuroPage != null) {
            return mokuroPage.copy(pageIndex = pageIndex)
        }
        if (!forceRecompute) {
            upToDate(seriesId, chapterKey, pageIndex)?.let { return it }
        }
        return inferenceMutex.withLock {
            if (!forceRecompute) {
                upToDate(seriesId, chapterKey, pageIndex)?.let { return it }
            }
            // A page takes seconds and cannot be stopped halfway: keep the result even if the reader
            // has turned the page meanwhile.
            withContext(Dispatchers.Default + NonCancellable) {
                runPageInference(pageIndex, image, rightToLeft).also { cache.put(seriesId, chapterKey, it) }
            }
        }
    }

    /** What was read of a page before, unless it is worth reading again. */
    private fun upToDate(seriesId: String, chapterKey: String, pageIndex: Int): MangaPageOcr? =
        cache.get(seriesId, chapterKey, pageIndex)?.takeUnless { it.isOutdated }

    /**
     * Non-blocking, cancellable background prefetch of the pages after [currentPage], then of
     * those before it. Cancels any previous prefetch job automatically.
     */
    fun prefetchAround(
        scope: CoroutineScope,
        seriesId: String,
        chapterKey: String,
        currentPage: Int,
        pageCount: Int,
        loader: suspend (Int) -> RgbImage?,
        mokuroPages: Map<Int, MangaPageOcr> = emptyMap(),
        rightToLeft: Boolean = true,
    ): Job {
        val job = scope.launch(Dispatchers.Default) {
            val pages = (currentPage + 1 until pageCount) + (currentPage - 1 downTo 0)
            for (nextPage in pages) {
                ensureActive()
                if (nextPage in mokuroPages) continue
                if (upToDate(seriesId, chapterKey, nextPage) != null) continue
                try {
                    val img = loader(nextPage) ?: continue
                    ocrPage(
                        seriesId = seriesId,
                        chapterKey = chapterKey,
                        pageIndex = nextPage,
                        image = img,
                        mokuroPage = null,
                        rightToLeft = rightToLeft,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Errors too: too little memory for a page nobody asked for must not end the app.
                    HonmaniLog.w(TAG, "Prefetch OCR failed for $seriesId/$chapterKey page $nextPage", e)
                }
            }
        }
        synchronized(prefetchLock) {
            prefetchJob?.cancel()
            prefetchJob = job
        }
        return job
    }

    /**
     * Crops [normalizedRect] with a [margin] (see [cropAround]) from [fullResPage] and runs
     * [MangaOcrRecognizer] directly (used by "Scan visible area" and manual box selection).
     */
    suspend fun ocrRegion(
        fullResPage: RgbImage,
        normalizedRect: MangaBox,
        margin: Float = 0f,
    ): String {
        val crop = fullResPage.cropAround(normalizedRect, margin)
        return inferenceMutex.withLock {
            withContext(Dispatchers.Default) {
                sessionLock.withLock {
                    val (_, rec) = ensureEnginesLocked()
                    rec.recognize(crop)
                }
            }
        }
    }

    /**
     * The text at the point ([x], [y]: 0 to 1) of a page where reading the whole page found none, such as a slanted sign:
     * looked for with less certainty, first on the whole page and then closer up. Null: nothing there. Its id is empty.
     */
    suspend fun readSpot(page: RgbImage, x: Float, y: Float): MangaBubble? = inferenceMutex.withLock {
        withContext(Dispatchers.Default) {
            sessionLock.withLock {
                val (det, rec) = ensureEnginesLocked()
                val atX = x * page.width
                val atY = y * page.height
                val box = listOf(1f, CLOSER, CLOSEST).firstNotNullOfOrNull { share ->
                    val width = if (share == 1f) page.width else (minOf(page.width, page.height) * share).toInt()
                    val height = if (share == 1f) page.height else width
                    val left = (atX - width / 2f).toInt().coerceIn(0, page.width - width)
                    val top = (atY - height / 2f).toInt().coerceIn(0, page.height - height)
                    // Made smaller smoothly: pixels left out take an unsure text's last certainty.
                    val scale = minOf(1f, ComicTextDetector.INPUT_SIZE / maxOf(width, height).toFloat())
                    val part = page.crop(left, top, width, height)
                        .let { if (scale < 1f) it.resizeBicubic((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1)) else it }
                    val back = width / part.width.toFloat()
                    det.detect(part, unsureThreshold = ComicTextDetector.TAPPED_CONF_THRESHOLD)
                        .map { it.copy(x1 = left + it.x1 * back, y1 = top + it.y1 * back, x2 = left + it.x2 * back, y2 = top + it.y2 * back) }
                        .filter { atX in it.x1..it.x2 && atY in it.y1..it.y2 }.maxByOrNull { it.confidence }
                } ?: return@withLock null
                val area = page.areaAround(box.toNormalizedBox(page.width, page.height), MARGIN)
                partsOf(rec.read(page.crop(area.x, area.y, area.width, area.height)), area, page, box, rec)
                    .filter { bubble -> bubble.text.any { JapaneseText.isKanji(it.code) } || bubble.text.count(JapaneseText::isKana) >= 2 }
                    .minByOrNull { it.box.distanceTo(x, y) }
            }
        }
    }

    /**
     * Re-recognizes a single speech bubble crop from [fullResPage] using the chosen [engine]:
     * - [MangaOcrSource.LOCAL_MANGA_OCR]: wider full-res crop through the local manga model
     * - [MangaOcrSource.LOCAL_NDL_OCR]: invokes injected [ndlOcrFallback]
     * - [MangaOcrSource.AI_VISION]: JPEG-encodes the crop via [PlatformImages.encodeJpeg] and invokes [aiVisionFallback].
     */
    suspend fun rereadBubble(
        fullResPage: RgbImage,
        bubbleBox: MangaBox,
        engine: MangaOcrSource,
    ): Result<String> = when (engine) {
        MangaOcrSource.LOCAL_MANGA_OCR -> catchingFailures {
            ocrRegion(fullResPage, bubbleBox, margin = REREAD_MARGIN)
        }
        MangaOcrSource.LOCAL_NDL_OCR -> {
            val fallback = ndlOcrFallback
                ?: return Result.failure(UnsupportedOperationException("Local NDL OCR fallback is not configured"))
            catchingFailures {
                fallback(fullResPage.cropAround(bubbleBox, MARGIN))
            }
        }
        MangaOcrSource.AI_VISION -> {
            val fallback = aiVisionFallback
                ?: return Result.failure(UnsupportedOperationException("AI Vision fallback is not configured"))
            val crop = fullResPage.cropAround(bubbleBox, MARGIN)
            val jpeg = try {
                PlatformImages.encodeJpeg(crop, quality = 88)
            } catch (e: Exception) {
                return Result.failure(e)
            }
            fallback(jpeg)
        }
        MangaOcrSource.MOKURO -> Result.failure(
            UnsupportedOperationException("Mokuro annotations are static sidecar files and cannot be re-run"),
        )
    }

    /** Like [runCatching], but a cancelled re-read is not a failure to show. */
    private inline fun catchingFailures(read: () -> String): Result<String> = try {
        Result.success(read())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Runs batch OCR across all [pageCount] pages of a chapter, reporting progress after each page. */
    suspend fun ocrChapter(
        seriesId: String,
        chapterKey: String,
        pageCount: Int,
        pageLoader: suspend (Int) -> RgbImage?,
        mokuroPages: Map<Int, MangaPageOcr> = emptyMap(),
        rightToLeft: Boolean = true,
        onProgress: suspend (completedPages: Int, totalPages: Int) -> Unit = { _, _ -> },
    ): List<MangaPageOcr> {
        val total = pageCount.coerceAtLeast(0)
        val results = ArrayList<MangaPageOcr>(total)
        for (pageIndex in 0 until total) {
            currentCoroutineContext().ensureActive()
            val mokuro = mokuroPages[pageIndex]
            val pageOcr = when {
                mokuro != null -> mokuro.copy(pageIndex = pageIndex)
                else -> upToDate(seriesId, chapterKey, pageIndex) ?: run {
                    val img = pageLoader(pageIndex)
                    if (img != null) {
                        ocrPage(
                            seriesId = seriesId,
                            chapterKey = chapterKey,
                            pageIndex = pageIndex,
                            image = img,
                            mokuroPage = null,
                            rightToLeft = rightToLeft,
                        )
                    } else {
                        MangaPageOcr(
                            pageIndex = pageIndex,
                            imageWidth = 0,
                            imageHeight = 0,
                            bubbles = emptyList(),
                            source = MangaOcrSource.LOCAL_MANGA_OCR,
                        )
                    }
                }
            }
            results.add(pageOcr)
            onProgress(pageIndex + 1, total)
        }
        return results
    }

    /** Cancels any active prefetch and releases all open ONNX Runtime sessions cleanly. */
    override fun close() {
        synchronized(prefetchLock) {
            prefetchJob?.cancel()
            prefetchJob = null
        }
        sessionLock.withLock {
            runCatching { detectorSession?.close() }
            runCatching { recognizerSession?.close() }
            detectorSession = null
            recognizerSession = null
            detector = null
            recognizer = null
        }
    }

    private fun runPageInference(
        pageIndex: Int,
        image: RgbImage,
        rightToLeft: Boolean,
    ): MangaPageOcr = sessionLock.withLock {
        val (det, rec) = ensureEnginesLocked()
        val boxes = det.detect(image, rightToLeft = rightToLeft)
        // The lock belongs to this thread, so it waits here while others read the bubbles.
        val readings = runBlocking {
            boxes.mapParallel(threads.bubblesAtOnce) { box ->
                val area = image.areaAround(box.toNormalizedBox(image.width, image.height), MARGIN)
                val reading = rec.read(image.crop(area.x, area.y, area.width, area.height))
                partsOf(reading, area, image, box, rec)
            }
        }
        val bubbles = readings.flatten().filter { it.text.isNotBlank() }.mapIndexed { i, bubble -> bubble.copy(id = "p${pageIndex}_b$i") }
        MangaPageOcr(
            pageIndex = pageIndex,
            imageWidth = image.width,
            imageHeight = image.height,
            bubbles = bubbles,
            source = MangaOcrSource.LOCAL_MANGA_OCR,
        )
    }

    /** The bubbles in one found [box], read as [reading] in [area]: usually one ([MangaTextColumns]). */
    private fun partsOf(
        reading: MangaOcrRecognizer.Reading,
        area: MangaPixelBox,
        image: RgbImage,
        box: ComicTextDetector.DetectedBox,
        rec: MangaOcrRecognizer,
    ): List<MangaBubble> {
        val columns = MangaTextColumns(
            reading.text,
            reading.characters.map {
                MangaTextColumns.Place(
                    area.x + it.x * area.width, area.y + it.y * area.height, area.x + it.right * area.width, area.y + it.bottom * area.height,
                )
            },
        ).withNumbers { place -> rec.recognize(image.cut(place)) }
        val parts = columns.bubbles()
        return parts.map { part ->
            val text = columns.text.substring(part)
            MangaBubble(
                id = "",
                box = if (parts.size == 1) {
                    box.toNormalizedBox(image.width, image.height)
                } else {
                    columns.around(part).let { MangaBox.fromPixelRect(it.left, it.top, it.right, it.bottom, image.width, image.height) }
                },
                text = text,
                lines = listOf(text),
                vertical = columns.vertical ?: (box.height >= box.width),
                confidence = box.confidence,
                engine = MangaOcrSource.LOCAL_MANGA_OCR,
                characters = MangaBubble.packCharacters(
                    columns.places.drop(part.first).take(text.length)
                        .map { MangaBox.fromPixelRect(it.left, it.top, it.right, it.bottom, image.width, image.height) },
                ),
            )
        }
    }

    private fun ensureEnginesLocked(): Pair<ComicTextDetector, MangaOcrRecognizer> {
        val existingDet = detector
        val existingRec = recognizer
        if (existingDet != null && existingRec != null) {
            return existingDet to existingRec
        }
        check(modelStore.checkInstalled()) {
            "The Manga OCR models are missing. Download them in Settings."
        }
        val detSess = sessionFactory(modelStore.modelFile(MangaOcrModelCatalog.DETECTOR), threads.finding)
        val recSess = try {
            sessionFactory(modelStore.modelFile(MangaOcrModelCatalog.RECOGNIZER), threads.perBubble)
        } catch (e: Throwable) {
            runCatching { detSess.close() }
            throw e
        }
        val det = ComicTextDetector(detSess)
        val rec = MangaOcrRecognizer(recSess, vocabProvider())
        detectorSession = detSess
        recognizerSession = recSess
        detector = det
        recognizer = rec
        return det to rec
    }

    private companion object {
        const val TAG = "Honmani.manga.ocr"

        /** The detector's boxes are so tight that a "。" at the end was often cut off. */
        const val MARGIN = 0.1f

        /** The parts of a page's width looked at around a tap, after the whole page. */
        const val CLOSER = 0.7f
        const val CLOSEST = 0.5f

        /** Another look at the same bubble must be a different picture, or it reads the same. */
        const val REREAD_MARGIN = 0.2f
    }
}

/** The part of the page in [box], with [margin] of its shorter side added all around. */
internal fun RgbImage.cropAround(box: MangaBox, margin: Float): RgbImage =
    areaAround(box, margin).let { crop(it.x, it.y, it.width, it.height) }

private fun RgbImage.areaAround(box: MangaBox, margin: Float): MangaPixelBox {
    val pixels = box.toPixelBox(width, height)
    val extra = ceil(minOf(pixels.width, pixels.height) * margin).toInt()
    val left = (pixels.x - extra).coerceAtLeast(0)
    val top = (pixels.y - extra).coerceAtLeast(0)
    val right = (pixels.x + pixels.width + extra).coerceAtMost(width)
    val bottom = (pixels.y + pixels.height + extra).coerceAtMost(height)
    return MangaPixelBox(left, top, right - left, bottom - top)
}

private fun RgbImage.cut(place: MangaTextColumns.Place): RgbImage {
    val left = place.left.toInt().coerceIn(0, width - 1)
    val top = place.top.toInt().coerceIn(0, height - 1)
    return crop(left, top, (ceil(place.right).toInt() - left).coerceIn(1, width - left), (ceil(place.bottom).toInt() - top).coerceIn(1, height - top))
}

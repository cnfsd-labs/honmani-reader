package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OcrThreads
import app.honmani.reader.data.ocr.OnnxRuntime
import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.ocr.RgbImage
import app.honmani.reader.data.ocr.mapParallel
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
            cache.get(seriesId, chapterKey, pageIndex)?.let { return it }
        }
        return inferenceMutex.withLock {
            if (!forceRecompute) {
                cache.get(seriesId, chapterKey, pageIndex)?.let { return it }
            }
            // A page takes seconds and cannot be stopped halfway: keep the result even if the reader
            // has turned the page meanwhile.
            withContext(Dispatchers.Default + NonCancellable) {
                runPageInference(pageIndex, image, rightToLeft).also { cache.put(seriesId, chapterKey, it) }
            }
        }
    }

    /**
     * Non-blocking, cancellable background prefetch of the next [lookahead] (default 2) pages
     * after [currentPage]. Cancels any previous prefetch job automatically.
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
        lookahead: Int = 2,
    ): Job {
        val clampedLookahead = lookahead.coerceIn(1, 3)
        val job = scope.launch(Dispatchers.Default) {
            val end = minOf(pageCount - 1, currentPage + clampedLookahead)
            for (nextPage in (currentPage + 1)..end) {
                ensureActive()
                if (nextPage in mokuroPages) continue
                if (cache.get(seriesId, chapterKey, nextPage) != null) continue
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
                else -> cache.get(seriesId, chapterKey, pageIndex) ?: run {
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
                reading.text to reading.characters.map { it.within(area.toNormalized(image.width, image.height)) }
            }
        }
        val bubbles = ArrayList<MangaBubble>(boxes.size)
        for ((idx, box) in boxes.withIndex()) {
            val (text, characters) = readings[idx]
            if (text.isBlank()) continue
            bubbles.add(
                MangaBubble(
                    id = "p${pageIndex}_b$idx",
                    box = box.toNormalizedBox(image.width, image.height),
                    text = text,
                    lines = listOf(text),
                    vertical = box.height >= box.width,
                    confidence = box.confidence,
                    engine = MangaOcrSource.LOCAL_MANGA_OCR,
                    characters = MangaBubble.packCharacters(characters),
                ),
            )
        }
        MangaPageOcr(
            pageIndex = pageIndex,
            imageWidth = image.width,
            imageHeight = image.height,
            bubbles = bubbles,
            source = MangaOcrSource.LOCAL_MANGA_OCR,
        )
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

/** This box, given in shares of [area], in shares of what [area] is given in. */
private fun MangaBox.within(area: MangaBox): MangaBox =
    MangaBox(area.x + x * area.width, area.y + y * area.height, width * area.width, height * area.height)

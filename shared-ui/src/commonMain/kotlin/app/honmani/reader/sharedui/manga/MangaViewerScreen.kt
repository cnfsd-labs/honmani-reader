/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.inWriteTransaction
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.LocalSharedEInk
import app.honmani.reader.sharedui.platform.LocalSharedMotionEnabled
import app.honmani.reader.sharedui.platform.MangaLookupRequest
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val VIEWER_TAG = "Honmani.manga.viewer"
private const val STATS_IDLE_MS = 5 * 60_000L
private const val STATS_TICK_MS = 5_000L
private const val STATS_FLUSH_SECONDS = 30L
private const val MIN_PAGE_READ_MS = 3_000L
private const val MAX_CHARS_PER_SECOND = 30L

private data class ActiveMangaLookup(
    val request: MangaLookupRequest,
    val engine: MangaOcrSource,
    val bubbleId: String?,
)

/**
 * Full-featured 5-mode manga viewer with in-place `.cbz`/folder streaming, `.mokuro` sidecar
 * support, lazy on-device OCR + prefetch, zoom/pan gestures, bubble lookup sheet, draw-box &
 * visible-area OCR, desktop keyboard shortcuts, and automatic reading progress & stats tracking.
 */
@Composable
fun MangaViewerScreen(
    seriesId: String,
    chapterKey: String,
    onBack: () -> Unit,
    lookupSlot: @Composable (request: MangaLookupRequest, onClose: () -> Unit) -> Unit,
    onOpenChapter: (seriesId: String, chapterKey: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val layoutMode = LocalLayoutMode.current
    val motionEnabled = LocalSharedMotionEnabled.current
    val eInk = LocalSharedEInk.current
    val scope = rememberCoroutineScope()

    val store = container.mangaLibraryStore
    val snapshot by store.state.collectAsState()
    val mangaOcrInstalled by container.mangaOcrModelStore.isInstalled.collectAsState()

    val series = remember(snapshot, seriesId) { store.seriesById(seriesId) }
    val allChapters = remember(snapshot, seriesId) { store.chaptersOf(seriesId) }
    val chapter = remember(allChapters, chapterKey) {
        allChapters.firstOrNull { it.canonicalChapterKey == chapterKey }
    }
    val chapterEndState = remember(allChapters, chapterKey) {
        MangaViewerState.resolveChapterEndState(allChapters, chapterKey)
    }
    val previousChapter = remember(allChapters, chapterKey) {
        MangaViewerState.previousDownloadedChapter(allChapters, chapterKey)
    }
    val readingMode = series?.readingMode ?: MangaReadingMode.RTL_PAGED
    val seriesTitle = series?.title ?: "Manga"
    val chapterTitle = chapter?.title ?: chapterKey

    // Keep screen awake while reading manga.
    DisposableEffect(actions) {
        actions.keepScreenOn(true)
        onDispose { actions.keepScreenOn(false) }
    }

    // Open chapter in place on IO and close cleanly when leaving or switching chapters.
    var openedChapter by remember(seriesId, chapterKey) { mutableStateOf<OpenedMangaChapter?>(null) }
    var openError by remember(seriesId, chapterKey) { mutableStateOf<String?>(null) }
    var loadingChapter by remember(seriesId, chapterKey) { mutableStateOf(true) }

    LaunchedEffect(seriesId, chapterKey, chapter?.fileHandle) {
        loadingChapter = true
        openError = null
        val target = chapter
        if (target == null) {
            openedChapter = null
            openError = "Chapter metadata not found."
            loadingChapter = false
            return@LaunchedEffect
        }
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                openChapterInPlace(
                    chapter = target,
                    watchedFolders = store.watchedFolders(),
                    actions = actions,
                )
            }.onFailure {
                HonmaniLog.w(VIEWER_TAG, "Failed to open manga chapter $seriesId/$chapterKey", it)
            }.getOrNull()
        }
        if (opened == null || opened.source.pageCount <= 0) {
            opened?.close()
            openedChapter = null
            openError = "Could not open chapter files. Re-scan your manga folder if the file moved."
        } else {
            openedChapter = opened
        }
        loadingChapter = false
    }

    DisposableEffect(openedChapter) {
        val toClose = openedChapter
        onDispose {
            runCatching { toClose?.close() }
        }
    }

    val pageCount = openedChapter?.source?.pageCount ?: 0
    val bitmapCache = remember(seriesId, chapterKey) { MangaBitmapCache<Int>(maxEntries = 10) }
    val ocrByPage = remember(seriesId, chapterKey) { mutableStateMapOf<Int, MangaPageOcr>() }

    // Initial page starts at saved chapter.lastPage (clamped to valid range).
    var currentPageIndex by rememberSaveable(seriesId, chapterKey) {
        mutableIntStateOf((chapter?.lastPage ?: 0).coerceAtLeast(0))
    }
    LaunchedEffect(pageCount) {
        if (pageCount > 0 && currentPageIndex >= pageCount) {
            currentPageIndex = pageCount - 1
        }
    }

    var hudVisible by remember { mutableStateOf(true) }
    var showBubbleOutlines by rememberSaveable { mutableStateOf(false) }
    var drawBoxMode by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showEndOverlay by remember(seriesId, chapterKey) { mutableStateOf(false) }
    var shiftHeld by remember { mutableStateOf(false) }
    var modelHintDismissed by rememberSaveable { mutableStateOf(false) }
    var scanningRegion by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var activeLookup by remember(seriesId, chapterKey) { mutableStateOf<ActiveMangaLookup?>(null) }

    val activeZoomController = remember(seriesId, chapterKey, readingMode) { MangaZoomController() }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(seriesId, chapterKey) {
        runCatching { focusRequester.requestFocus() }
    }

    // Track active reading seconds and characters read for ReadingDao stats.
    val statsBookId = remember(seriesId) { MangaLibraryStore.mangaStatsBookId(seriesId) }
    var lastActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pageEnteredAtMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastTrackedPage by remember(seriesId, chapterKey) { mutableIntStateOf(-1) }
    val creditedPages = remember(seriesId, chapterKey) { HashSet<Int>() }
    var pendingSeconds by remember(seriesId, chapterKey) { mutableLongStateOf(0L) }
    var pendingChars by remember(seriesId, chapterKey) { mutableLongStateOf(0L) }

    fun markActivity() {
        lastActivityMs = System.currentTimeMillis()
    }

    suspend fun flushReadingStats() {
        val secs = pendingSeconds
        val chars = pendingChars
        if (secs <= 0L && chars <= 0L) return
        pendingSeconds = 0L
        pendingChars = 0L
        val day = container.dayClock.today().toString()
        runCatching {
            container.database.inWriteTransaction {
                container.readingDao.insertIfMissing(
                    ReadingDayEntity(bookId = statsBookId, day = day),
                )
                container.readingDao.add(
                    bookId = statsBookId,
                    day = day,
                    seconds = secs,
                    characters = chars,
                )
            }
        }.onFailure {
            HonmaniLog.w(VIEWER_TAG, "Failed to save manga reading statistics", it)
        }
    }

    LaunchedEffect(seriesId, chapterKey) {
        while (true) {
            delay(STATS_TICK_MS)
            val now = System.currentTimeMillis()
            if (now - lastActivityMs < STATS_IDLE_MS) {
                pendingSeconds += STATS_TICK_MS / 1_000L
            }
            if (pendingSeconds >= STATS_FLUSH_SECONDS || pendingChars > 0L) {
                flushReadingStats()
            }
        }
    }

    // Persist page progress and credit characters from the page just finished.
    LaunchedEffect(currentPageIndex, pageCount, readingMode) {
        if (pageCount <= 0) return@LaunchedEffect
        val now = System.currentTimeMillis()
        markActivity()

        if (lastTrackedPage in 0 until pageCount && lastTrackedPage != currentPageIndex) {
            val dwellMs = now - pageEnteredAtMs
            if (dwellMs >= MIN_PAGE_READ_MS && creditedPages.add(lastTrackedPage)) {
                val pageChars = ocrByPage[lastTrackedPage]?.bubbles
                    ?.sumOf { bubble -> bubble.text.count { !it.isWhitespace() } }
                    ?.toLong()
                    ?: 0L
                val maxAllowed = ((dwellMs / 1_000L) * MAX_CHARS_PER_SECOND).coerceAtLeast(1L)
                pendingChars += pageChars.coerceAtMost(maxAllowed)
            }
        }
        lastTrackedPage = currentPageIndex
        pageEnteredAtMs = now

        val reachedEnd = when (readingMode) {
            MangaReadingMode.DOUBLE_SPREAD -> {
                val spreads = MangaGestureMath.buildSpreads(pageCount, coverSingle = true)
                val spread = spreads.getOrNull(MangaGestureMath.spreadIndexForPage(spreads, currentPageIndex))
                spread != null && (spread.rightPageIndex >= pageCount - 1 || (spread.leftPageIndex ?: -1) >= pageCount - 1)
            }
            else -> currentPageIndex >= pageCount - 1
        }
        withContext(Dispatchers.IO) {
            store.recordProgress(
                seriesId = seriesId,
                canonicalChapterKey = chapterKey,
                pageIndex = currentPageIndex,
                pageCount = pageCount,
                completed = reachedEnd,
            )
        }
    }

    val latestPendingSeconds by rememberUpdatedState(pendingSeconds)
    val latestPendingChars by rememberUpdatedState(pendingChars)
    DisposableEffect(seriesId, chapterKey) {
        onDispose {
            val secs = latestPendingSeconds
            val chars = latestPendingChars
            if (secs > 0L || chars > 0L) {
                val day = container.dayClock.today().toString()
                container.applicationScope.launch(Dispatchers.IO) {
                    runCatching {
                        container.database.inWriteTransaction {
                            container.readingDao.insertIfMissing(
                                ReadingDayEntity(bookId = statsBookId, day = day),
                            )
                            container.readingDao.add(
                                bookId = statsBookId,
                                day = day,
                                seconds = secs,
                                characters = chars,
                            )
                        }
                    }
                }
            }
        }
    }

    // Load OCR for visible pages (Mokuro -> cache -> on-device Manga OCR) and prefetch lookahead.
    val visiblePageIndices = remember(currentPageIndex, pageCount, readingMode) {
        if (pageCount <= 0) {
            emptyList()
        } else if (readingMode == MangaReadingMode.DOUBLE_SPREAD) {
            val spreads = MangaGestureMath.buildSpreads(pageCount, coverSingle = true)
            val spread = spreads.getOrNull(MangaGestureMath.spreadIndexForPage(spreads, currentPageIndex))
            spread?.pageIndices ?: listOf(currentPageIndex.coerceIn(0, pageCount - 1))
        } else {
            listOf(currentPageIndex.coerceIn(0, pageCount - 1))
        }
    }

    LaunchedEffect(openedChapter, visiblePageIndices, mangaOcrInstalled, readingMode) {
        val opened = openedChapter ?: return@LaunchedEffect
        if (visiblePageIndices.isEmpty()) return@LaunchedEffect
        val rightToLeft = readingMode != MangaReadingMode.LTR_PAGED

        for (pIdx in visiblePageIndices) {
            if (pIdx in ocrByPage) continue
            val mokuro = opened.mokuroPages[pIdx]
            if (mokuro != null) {
                ocrByPage[pIdx] = mokuro
                continue
            }
            val cached = withContext(Dispatchers.IO) {
                container.mangaOcrCache.get(seriesId, chapterKey, pIdx)
            }
            if (cached != null) {
                ocrByPage[pIdx] = cached
                continue
            }
            if (!mangaOcrInstalled) continue
            val computed = withContext(Dispatchers.IO) {
                runCatching {
                    val img = opened.source.decodePage(pIdx) ?: return@runCatching null
                    container.mangaPageOcrService.ocrPage(
                        seriesId = seriesId,
                        chapterKey = chapterKey,
                        pageIndex = pIdx,
                        image = img,
                        mokuroPage = null,
                        rightToLeft = rightToLeft,
                    )
                }.onFailure {
                    HonmaniLog.w(VIEWER_TAG, "On-page OCR failed for page $pIdx", it)
                }.getOrNull()
            }
            if (computed != null) {
                ocrByPage[pIdx] = computed
            }
        }

        if (mangaOcrInstalled) {
            val anchor = visiblePageIndices.maxOrNull() ?: currentPageIndex
            container.mangaPageOcrService.prefetchAround(
                scope = scope,
                seriesId = seriesId,
                chapterKey = chapterKey,
                currentPage = anchor,
                pageCount = opened.source.pageCount,
                loader = { idx ->
                    withContext(Dispatchers.IO) {
                        runCatching { opened.source.decodePage(idx) }.getOrNull()
                    }
                },
                mokuroPages = opened.mokuroPages,
                rightToLeft = rightToLeft,
                lookahead = 2,
            )
        }
    }

    suspend fun encodePanelCropJpeg(pageIndex: Int, box: MangaBox): ByteArray? = withContext(Dispatchers.IO) {
        val opened = openedChapter ?: return@withContext null
        runCatching {
            val rgb = opened.source.decodePage(pageIndex, maxDimension = 1400) ?: return@runCatching null
            val padded = box.adjusted(0.25f)
            val px = padded.toPixelBox(rgb.width, rgb.height)
            val crop = rgb.crop(px.x, px.y, px.width, px.height)
            PlatformImages.encodeJpeg(crop, quality = 85)
        }.getOrNull()
    }

    fun openBubbleLookup(pageIndex: Int, bubble: MangaBubble) {
        markActivity()
        val opened = openedChapter ?: return
        val bubbles = ocrByPage[pageIndex]?.bubbles.orEmpty()
        val idx = bubbles.indexOfFirst { it.id == bubble.id }
        val (before, after) = MangaViewerState.extractSurroundingContext(bubbles, idx, maxEachSide = 3)
        scope.launch {
            val panelBytes = encodePanelCropJpeg(pageIndex, bubble.box)
            val request = MangaLookupRequest(
                text = bubble.text,
                sentence = bubble.text,
                beforeSentences = before,
                afterSentences = after,
                bubbleBox = bubble.box,
                panelImageBytes = panelBytes,
                seriesId = seriesId,
                seriesTitle = seriesTitle,
                chapterKey = chapterKey,
                pageIndex = pageIndex,
                onRereadBubble = { targetEngine ->
                    withContext(Dispatchers.IO) {
                        val fullRes = opened.source.decodePage(pageIndex)
                            ?: error("Could not decode page image")
                        container.mangaPageOcrService.rereadBubble(
                            fullResPage = fullRes,
                            bubbleBox = bubble.box,
                            engine = targetEngine,
                        ).getOrThrow()
                    }
                },
            )
            activeLookup = ActiveMangaLookup(
                request = request,
                engine = bubble.engine,
                bubbleId = bubble.id,
            )
        }
    }

    fun scanBoxRegion(pageIndex: Int, box: MangaBox) {
        markActivity()
        drawBoxMode = false
        val opened = openedChapter ?: return
        if (!mangaOcrInstalled) {
            statusBanner = "Download Manga OCR models in Settings to scan regions."
            return
        }
        if (scanningRegion) return
        scope.launch {
            scanningRegion = true
            statusBanner = null
            try {
                val recognized = withContext(Dispatchers.IO) {
                    val fullRes = opened.source.decodePage(pageIndex)
                        ?: error("Could not decode page image")
                    container.mangaPageOcrService.ocrRegion(fullRes, box).trim()
                }
                if (recognized.isEmpty()) {
                    statusBanner = "No text detected in selected region."
                    return@launch
                }
                val panelBytes = encodePanelCropJpeg(pageIndex, box)
                val request = MangaLookupRequest(
                    text = recognized,
                    sentence = recognized,
                    bubbleBox = box,
                    panelImageBytes = panelBytes,
                    seriesId = seriesId,
                    seriesTitle = seriesTitle,
                    chapterKey = chapterKey,
                    pageIndex = pageIndex,
                    onRereadBubble = { targetEngine ->
                        withContext(Dispatchers.IO) {
                            val fullRes = opened.source.decodePage(pageIndex)
                                ?: error("Could not decode page image")
                            container.mangaPageOcrService.rereadBubble(
                                fullResPage = fullRes,
                                bubbleBox = box,
                                engine = targetEngine,
                            ).getOrThrow()
                        }
                    },
                )
                activeLookup = ActiveMangaLookup(
                    request = request,
                    engine = MangaOcrSource.LOCAL_MANGA_OCR,
                    bubbleId = null,
                )
            } catch (e: Exception) {
                HonmaniLog.w(VIEWER_TAG, "Region OCR failed", e)
                statusBanner = "Region scan failed: ${e.message ?: "unknown error"}"
            } finally {
                scanningRegion = false
            }
        }
    }

    fun handleBackPress() {
        when {
            showEndOverlay -> showEndOverlay = false
            activeLookup != null -> activeLookup = null
            drawBoxMode -> drawBoxMode = false
            activeZoomController.isZoomed -> activeZoomController.reset()
            else -> onBack()
        }
    }

    PlatformBackHandler(onBack = ::handleBackPress)

    // Paging / scroll controllers bridged via a single navigation lambda for keyboard + tap zones.
    var navigateStepCallback by remember { mutableStateOf<(Int) -> Unit>({}) }
    var currentStepIndex by remember(seriesId, chapterKey, readingMode) {
        mutableIntStateOf(MangaViewerState.stepIndexForPage(readingMode, currentPageIndex, pageCount))
    }

    fun turnPage(direction: PageTurnDirection) {
        markActivity()
        if (pageCount <= 0) return
        val target = MangaViewerState.targetStepForTurn(
            mode = readingMode,
            currentStep = currentStepIndex,
            direction = direction,
            pageCount = pageCount,
            coverSingle = true,
        )
        if (target == null) {
            showEndOverlay = true
        } else {
            showEndOverlay = false
            activeZoomController.reset()
            navigateStepCallback(target)
        }
    }

    fun handleTapZone(normalizedX: Float) {
        markActivity()
        when {
            normalizedX < 0.25f -> {
                val dir = if (MangaViewerState.isRtlHorizontal(readingMode)) {
                    PageTurnDirection.NEXT
                } else {
                    PageTurnDirection.PREVIOUS
                }
                turnPage(dir)
            }
            normalizedX > 0.75f -> {
                val dir = if (MangaViewerState.isRtlHorizontal(readingMode)) {
                    PageTurnDirection.PREVIOUS
                } else {
                    PageTurnDirection.NEXT
                }
                turnPage(dir)
            }
            else -> hudVisible = !hudVisible
        }
    }

    val backgroundColor = if (eInk) MaterialTheme.colorScheme.background else Color(0xFF101014)

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.ShiftLeft || event.key == Key.ShiftRight) {
                    shiftHeld = event.type == KeyEventType.KeyDown &&
                        !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
                    return@onPreviewKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        turnPage(MangaViewerState.directionForArrowKey(readingMode, MangaArrowKey.LEFT))
                        true
                    }
                    Key.DirectionRight -> {
                        turnPage(MangaViewerState.directionForArrowKey(readingMode, MangaArrowKey.RIGHT))
                        true
                    }
                    Key.Spacebar -> {
                        turnPage(
                            if (event.isShiftPressed) PageTurnDirection.PREVIOUS else PageTurnDirection.NEXT,
                        )
                        true
                    }
                    Key.PageDown -> {
                        turnPage(PageTurnDirection.NEXT)
                        true
                    }
                    Key.PageUp -> {
                        turnPage(PageTurnDirection.PREVIOUS)
                        true
                    }
                    Key.Escape -> {
                        handleBackPress()
                        true
                    }
                    Key.Plus, Key.Equals, Key.NumPadAdd -> {
                        markActivity()
                        activeZoomController.zoomByDelta(0.5f)
                        true
                    }
                    Key.Minus, Key.NumPadSubtract -> {
                        markActivity()
                        activeZoomController.zoomByDelta(-0.5f)
                        true
                    }
                    Key.Zero, Key.NumPad0 -> {
                        markActivity()
                        activeZoomController.reset()
                        true
                    }
                    else -> false
                }
            },
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
        when {
            loadingChapter -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (motionEnabled) {
                        CircularProgressIndicator()
                    } else {
                        Text(
                            text = "Opening chapter…",
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            openError != null || openedChapter == null || pageCount == 0 -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp),
                        ) {
                            Text(
                                text = openError ?: "This chapter has no readable pages.",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Button(onClick = onBack) {
                                Text("Back")
                            }
                        }
                    }
                }
            }
            else -> {
                val opened = openedChapter!!
                key(seriesId, chapterKey, readingMode) {
                    when (readingMode) {
                    MangaReadingMode.RTL_PAGED,
                    MangaReadingMode.LTR_PAGED,
                    -> {
                        val isRtl = readingMode == MangaReadingMode.RTL_PAGED
                        val pagerState = rememberPagerState(
                            initialPage = currentPageIndex.coerceIn(0, pageCount - 1),
                            pageCount = { pageCount },
                        )
                        LaunchedEffect(pagerState.currentPage) {
                            currentStepIndex = pagerState.currentPage
                            currentPageIndex = pagerState.currentPage
                            activeZoomController.reset()
                        }
                        LaunchedEffect(pagerState, motionEnabled) {
                            navigateStepCallback = { target ->
                                scope.launch {
                                    if (motionEnabled) {
                                        pagerState.animateScrollToPage(target)
                                    } else {
                                        pagerState.scrollToPage(target)
                                    }
                                }
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            reverseLayout = isRtl,
                            userScrollEnabled = !activeZoomController.isZoomed && !drawBoxMode,
                            modifier = Modifier.fillMaxSize(),
                        ) { pageIdx ->
                            val bitmap = rememberPageBitmap(opened, bitmapCache, pageIdx)
                            val pageController = if (pageIdx == pagerState.currentPage) {
                                activeZoomController
                            } else {
                                remember(pageIdx) { MangaZoomController() }
                            }
                            MangaGestureCanvas(
                                rightPage = MangaRenderedPage(pageIdx, bitmap, ocrByPage[pageIdx]),
                                controller = pageController,
                                showBubbleOutlines = showBubbleOutlines,
                                drawBoxMode = drawBoxMode,
                                selectedBubbleId = activeLookup?.bubbleId,
                                shiftHeld = shiftHeld,
                                isVerticalPaging = false,
                                invertHorizontalTurn = isRtl,
                                onBubbleTap = ::openBubbleLookup,
                                onRegionSelected = ::scanBoxRegion,
                                onTapZone = ::handleTapZone,
                                onTurnPage = ::turnPage,
                            )
                        }
                    }

                    MangaReadingMode.DOUBLE_SPREAD -> {
                        val spreads = remember(pageCount) {
                            MangaGestureMath.buildSpreads(pageCount, coverSingle = true)
                        }
                        val initialSpread = remember(pageCount) {
                            MangaGestureMath.spreadIndexForPage(spreads, currentPageIndex)
                        }
                        val pagerState = rememberPagerState(
                            initialPage = initialSpread.coerceIn(0, (spreads.size - 1).coerceAtLeast(0)),
                            pageCount = { spreads.size },
                        )
                        LaunchedEffect(pagerState.currentPage, spreads) {
                            currentStepIndex = pagerState.currentPage
                            currentPageIndex = MangaGestureMath.pageIndexForSpread(spreads, pagerState.currentPage)
                            activeZoomController.reset()
                        }
                        LaunchedEffect(pagerState, motionEnabled) {
                            navigateStepCallback = { target ->
                                scope.launch {
                                    if (motionEnabled) {
                                        pagerState.animateScrollToPage(target)
                                    } else {
                                        pagerState.scrollToPage(target)
                                    }
                                }
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            reverseLayout = true,
                            userScrollEnabled = !activeZoomController.isZoomed && !drawBoxMode,
                            modifier = Modifier.fillMaxSize(),
                        ) { spreadIdx ->
                            val spread = spreads[spreadIdx]
                            val rightBmp = rememberPageBitmap(opened, bitmapCache, spread.rightPageIndex)
                            val leftBmp = spread.leftPageIndex?.let {
                                rememberPageBitmap(opened, bitmapCache, it)
                            }
                            val pageController = if (spreadIdx == pagerState.currentPage) {
                                activeZoomController
                            } else {
                                remember(spreadIdx) { MangaZoomController() }
                            }
                            MangaGestureCanvas(
                                rightPage = MangaRenderedPage(
                                    pageIndex = spread.rightPageIndex,
                                    bitmap = rightBmp,
                                    ocr = ocrByPage[spread.rightPageIndex],
                                ),
                                leftPage = spread.leftPageIndex?.let { lIdx ->
                                    MangaRenderedPage(
                                        pageIndex = lIdx,
                                        bitmap = leftBmp,
                                        ocr = ocrByPage[lIdx],
                                    )
                                },
                                controller = pageController,
                                showBubbleOutlines = showBubbleOutlines,
                                drawBoxMode = drawBoxMode,
                                selectedBubbleId = activeLookup?.bubbleId,
                                shiftHeld = shiftHeld,
                                isVerticalPaging = false,
                                invertHorizontalTurn = true,
                                onBubbleTap = ::openBubbleLookup,
                                onRegionSelected = ::scanBoxRegion,
                                onTapZone = ::handleTapZone,
                                onTurnPage = ::turnPage,
                            )
                        }
                    }

                    MangaReadingMode.VERTICAL_SNAP -> {
                        val pagerState = rememberPagerState(
                            initialPage = currentPageIndex.coerceIn(0, pageCount - 1),
                            pageCount = { pageCount },
                        )
                        LaunchedEffect(pagerState.currentPage) {
                            currentStepIndex = pagerState.currentPage
                            currentPageIndex = pagerState.currentPage
                            activeZoomController.reset()
                        }
                        LaunchedEffect(pagerState, motionEnabled) {
                            navigateStepCallback = { target ->
                                scope.launch {
                                    if (motionEnabled) {
                                        pagerState.animateScrollToPage(target)
                                    } else {
                                        pagerState.scrollToPage(target)
                                    }
                                }
                            }
                        }
                        VerticalPager(
                            state = pagerState,
                            userScrollEnabled = !activeZoomController.isZoomed && !drawBoxMode,
                            modifier = Modifier.fillMaxSize(),
                        ) { pageIdx ->
                            val bitmap = rememberPageBitmap(opened, bitmapCache, pageIdx)
                            val pageController = if (pageIdx == pagerState.currentPage) {
                                activeZoomController
                            } else {
                                remember(pageIdx) { MangaZoomController() }
                            }
                            MangaGestureCanvas(
                                rightPage = MangaRenderedPage(pageIdx, bitmap, ocrByPage[pageIdx]),
                                controller = pageController,
                                showBubbleOutlines = showBubbleOutlines,
                                drawBoxMode = drawBoxMode,
                                selectedBubbleId = activeLookup?.bubbleId,
                                shiftHeld = shiftHeld,
                                isVerticalPaging = true,
                                invertHorizontalTurn = false,
                                onBubbleTap = ::openBubbleLookup,
                                onRegionSelected = ::scanBoxRegion,
                                onTapZone = { hudVisible = !hudVisible },
                                onTurnPage = ::turnPage,
                            )
                        }
                    }

                    MangaReadingMode.CONTINUOUS_VERTICAL -> {
                        val listState = rememberLazyListState(
                            initialFirstVisibleItemIndex = currentPageIndex.coerceIn(0, pageCount - 1),
                        )
                        val firstVisible by remember {
                            derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, pageCount - 1) }
                        }
                        LaunchedEffect(firstVisible) {
                            currentStepIndex = firstVisible
                            currentPageIndex = firstVisible
                        }
                        LaunchedEffect(listState, motionEnabled) {
                            navigateStepCallback = { target ->
                                scope.launch {
                                    val clamped = target.coerceIn(0, pageCount - 1)
                                    if (motionEnabled) {
                                        listState.animateScrollToItem(clamped)
                                    } else {
                                        listState.scrollToItem(clamped)
                                    }
                                }
                            }
                        }
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = !drawBoxMode,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(count = pageCount, key = { it }) { pageIdx ->
                                val bitmap = rememberPageBitmap(opened, bitmapCache, pageIdx)
                                ContinuousVerticalPageItem(
                                    pageIndex = pageIdx,
                                    bitmap = bitmap,
                                    ocr = ocrByPage[pageIdx],
                                    showBubbleOutlines = showBubbleOutlines,
                                    drawBoxMode = drawBoxMode,
                                    selectedBubbleId = activeLookup?.bubbleId,
                                    shiftHeld = shiftHeld,
                                    eInk = eInk,
                                    motionEnabled = motionEnabled,
                                    onBubbleTap = ::openBubbleLookup,
                                    onRegionSelected = ::scanBoxRegion,
                                    onToggleHud = {
                                        markActivity()
                                        hudVisible = !hudVisible
                                    },
                                )
                            }
                            item(key = "continuous-end-card") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                ) {
                                    ChapterEndCard(
                                        endState = chapterEndState,
                                        mihonInstalled = actions.isMihonInstalled(),
                                        eInk = eInk,
                                        onNextChapter = { next ->
                                            onOpenChapter(seriesId, next.canonicalChapterKey)
                                        },
                                        onOpenMihon = { actions.openMihonApp() },
                                        onBackToSeries = onBack,
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
        }

        // Top HUD bar
        if (hudVisible && !loadingChapter) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (eInk) 1f else 0.92f),
                border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = seriesTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = chapterTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Bubble outlines toggle
                    TextButton(onClick = { showBubbleOutlines = !showBubbleOutlines }) {
                        Text(
                            text = if (showBubbleOutlines) "Boxes: On" else "Boxes: Off",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                    // Draw-box OCR toggle
                    IconButton(onClick = { drawBoxMode = !drawBoxMode }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Draw box OCR",
                            tint = if (drawBoxMode) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }

                    // 5 reading modes selector
                    Box {
                        TextButton(onClick = { showModeMenu = true }) {
                            Text(
                                text = MangaViewerState.readingModeShortLabel(readingMode),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        DropdownMenu(
                            expanded = showModeMenu,
                            onDismissRequest = { showModeMenu = false },
                        ) {
                            for (mode in MangaReadingMode.entries) {
                                DropdownMenuItem(
                                    text = { Text(MangaViewerState.readingModeLabel(mode)) },
                                    trailingIcon = if (readingMode == mode) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        showModeMenu = false
                                        store.setReadingMode(seriesId, mode)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Non-blocking prompt pills (draw-box mode, missing OCR models, scan status, or "Scan visible area")
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (hudVisible) 64.dp else 16.dp, start = 16.dp, end = 16.dp),
        ) {
            if (drawBoxMode) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Text(
                            text = "Drag a box over text to scan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        IconButton(
                            onClick = { drawBoxMode = false },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Exit draw box",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            val showMissingModelsHint = !loadingChapter &&
                openedChapter != null &&
                !mangaOcrInstalled &&
                !modelHintDismissed &&
                openedChapter?.mokuroPages.orEmpty().isEmpty() &&
                ocrByPage[currentPageIndex] == null

            if (showMissingModelsHint) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Text(
                            text = "Download Manga OCR models in Settings for live text detection",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        IconButton(
                            onClick = { modelHintDismissed = true },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            statusBanner?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        IconButton(
                            onClick = { statusBanner = null },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Floating "Scan visible area" pill whenever zoomed in (> 1.25f)
        if (activeZoomController.scale > 1.25f && activeLookup == null && !showEndOverlay) {
            FilledTonalButton(
                onClick = {
                    val box = activeZoomController.currentVisibleBox()
                    scanBoxRegion(activeZoomController.primaryPageIndex, box)
                },
                enabled = !scanningRegion,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (hudVisible) 88.dp else 24.dp),
            ) {
                if (scanningRegion && motionEnabled) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(if (scanningRegion) "Scanning…" else "Scan visible area")
            }
        }

        // Bottom HUD scrubber bar
        if (hudVisible && pageCount > 0 && activeLookup == null && !showEndOverlay) {
            val stepTotal = MangaViewerState.stepCount(readingMode, pageCount, coverSingle = true)
            val isRtlSlider = MangaViewerState.isRtlHorizontal(readingMode)
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (eInk) 1f else 0.92f),
                border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        IconButton(
                            onClick = {
                                if (isRtlSlider) {
                                    when (chapterEndState) {
                                        is ChapterEndState.NextChapterAvailable ->
                                            onOpenChapter(seriesId, chapterEndState.chapter.canonicalChapterKey)
                                        ChapterEndState.NoMoreDownloadedChapters -> showEndOverlay = true
                                    }
                                } else if (previousChapter != null) {
                                    onOpenChapter(seriesId, previousChapter.canonicalChapterKey)
                                }
                            },
                            enabled = if (isRtlSlider) true else previousChapter != null,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = if (isRtlSlider) "Next chapter" else "Previous chapter",
                            )
                        }

                        if (stepTotal > 1) {
                            val maxStep = (stepTotal - 1).toFloat()
                            val sliderVal = if (isRtlSlider) {
                                maxStep - currentStepIndex.coerceIn(0, stepTotal - 1).toFloat()
                            } else {
                                currentStepIndex.coerceIn(0, stepTotal - 1).toFloat()
                            }
                            Slider(
                                value = sliderVal,
                                onValueChange = { raw ->
                                    markActivity()
                                    val mapped = if (isRtlSlider) {
                                        (maxStep - raw).roundToInt()
                                    } else {
                                        raw.roundToInt()
                                    }.coerceIn(0, stepTotal - 1)
                                    navigateStepCallback(mapped)
                                },
                                valueRange = 0f..maxStep,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }

                        IconButton(
                            onClick = {
                                if (isRtlSlider) {
                                    if (previousChapter != null) {
                                        onOpenChapter(seriesId, previousChapter.canonicalChapterKey)
                                    }
                                } else {
                                    when (chapterEndState) {
                                        is ChapterEndState.NextChapterAvailable ->
                                            onOpenChapter(seriesId, chapterEndState.chapter.canonicalChapterKey)
                                        ChapterEndState.NoMoreDownloadedChapters -> showEndOverlay = true
                                    }
                                }
                            },
                            enabled = if (isRtlSlider) previousChapter != null else true,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = if (isRtlSlider) "Previous chapter" else "Next chapter",
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = "Page ${currentPageIndex + 1} / $pageCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val pageOcr = ocrByPage[currentPageIndex]
                        Text(
                            text = when {
                                pageOcr != null -> "${pageOcr.bubbles.size} bubbles · ${MangaViewerState.ocrSourceLabel(pageOcr.source)}"
                                mangaOcrInstalled -> "Detecting text…"
                                else -> "OCR models not installed"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // End-of-chapter overlay card
        if (showEndOverlay) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (eInk) 0.25f else 0.55f))
                    .padding(24.dp),
            ) {
                ChapterEndCard(
                    endState = chapterEndState,
                    mihonInstalled = actions.isMihonInstalled(),
                    eInk = eInk,
                    onNextChapter = { next ->
                        showEndOverlay = false
                        onOpenChapter(seriesId, next.canonicalChapterKey)
                    },
                    onOpenMihon = { actions.openMihonApp() },
                    onBackToSeries = onBack,
                    onStay = { showEndOverlay = false },
                )
            }
        }

        // Compact bubble lookup bottom sheet
        if (layoutMode != LayoutMode.Expanded) {
            activeLookup?.let { current ->
                MangaBubbleSheet(
                    request = current.request,
                    engine = current.engine,
                    onRequestUpdated = { updatedRequest, updatedEngine ->
                        activeLookup = current.copy(
                            request = updatedRequest,
                            engine = updatedEngine,
                        )
                    },
                    onClose = { activeLookup = null },
                    lookupSlot = lookupSlot,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
        }

        // Expanded docked lookup side-pane reflowing the manga canvas cleanly side-by-side
        if (layoutMode == LayoutMode.Expanded) {
            activeLookup?.let { current ->
                MangaBubbleSheet(
                    request = current.request,
                    engine = current.engine,
                    onRequestUpdated = { updatedRequest, updatedEngine ->
                        activeLookup = current.copy(
                            request = updatedRequest,
                            engine = updatedEngine,
                        )
                    },
                    onClose = { activeLookup = null },
                    lookupSlot = lookupSlot,
                )
            }
        }
    }
}

@Composable
private fun rememberPageBitmap(
    opened: OpenedMangaChapter,
    cache: MangaBitmapCache<Int>,
    pageIndex: Int,
): ImageBitmap? {
    val cached = remember(opened, pageIndex) { cache[pageIndex] }
    val loaded by produceState<ImageBitmap?>(initialValue = cached, key1 = opened, key2 = pageIndex) {
        if (value != null) return@produceState
        val bmp = withContext(Dispatchers.IO) {
            val bytes = runCatching { opened.source.readPageBytes(pageIndex) }.getOrNull()
                ?: return@withContext null
            runCatching { decodeImageBitmap(bytes) }.getOrNull()
        }
        if (bmp != null) {
            cache.put(pageIndex, bmp)
            value = bmp
        }
    }
    return loaded
}

@Composable
private fun ContinuousVerticalPageItem(
    pageIndex: Int,
    bitmap: ImageBitmap?,
    ocr: MangaPageOcr?,
    showBubbleOutlines: Boolean,
    drawBoxMode: Boolean,
    selectedBubbleId: String?,
    shiftHeld: Boolean = false,
    eInk: Boolean,
    motionEnabled: Boolean,
    onBubbleTap: (pageIndex: Int, bubble: MangaBubble) -> Unit,
    onRegionSelected: (pageIndex: Int, box: MangaBox) -> Unit,
    onToggleHud: () -> Unit,
) {
    var boxSize by remember { mutableStateOf(Size.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    var lastHoverPoint by remember { mutableStateOf<Offset?>(null) }
    var lastShiftHoverBubbleId by remember { mutableStateOf<String?>(null) }
    val latestOcr by rememberUpdatedState(ocr)
    val latestSelectedBubbleId by rememberUpdatedState(selectedBubbleId)
    val latestOnBubbleTap by rememberUpdatedState(onBubbleTap)
    val latestDrawBoxMode by rememberUpdatedState(drawBoxMode)

    fun triggerShiftHover(point: Offset) {
        if (boxSize.width <= 0f || boxSize.height <= 0f) return
        val nx = point.x / boxSize.width
        val ny = point.y / boxSize.height
        val hit = latestOcr?.bubbles
            ?.filter { b -> nx in b.box.x..b.box.right && ny in b.box.y..b.box.bottom }
            ?.minByOrNull { it.box.width * it.box.height }
        if (hit != null && hit.id != lastShiftHoverBubbleId && hit.id != latestSelectedBubbleId) {
            lastShiftHoverBubbleId = hit.id
            latestOnBubbleTap(pageIndex, hit)
        }
    }

    LaunchedEffect(shiftHeld) {
        if (shiftHeld && !latestDrawBoxMode) {
            lastHoverPoint?.let(::triggerShiftHover)
        } else if (!shiftHeld) {
            lastShiftHoverBubbleId = null
        }
    }

    val aspect = if (bitmap != null && bitmap.height > 0) {
        (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.35f, 3f)
    } else {
        0.7f
    }

    val bubbleStrokeColor = if (eInk) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    }
    val selectedStrokeColor = MaterialTheme.colorScheme.tertiary
    val drawBoxStrokeColor = MaterialTheme.colorScheme.secondary

    fun completeBox(start: Offset, end: Offset) {
        if (boxSize.width <= 0f || boxSize.height <= 0f) return
        val base = Rect(0f, 0f, boxSize.width, boxSize.height)
        val box = MangaGestureMath.normalizedRectFromPointsInRect(
            start = start,
            end = end,
            baseRect = base,
            scale = 1f,
            panOffset = Offset.Zero,
            containerSize = boxSize,
        )
        if (box.width >= 0.015f && box.height >= 0.015f) {
            onRegionSelected(pageIndex, box)
        }
    }

    val inputModifier = if (drawBoxMode) {
        Modifier.pointerInput(pageIndex, boxSize) {
            detectDragGestures(
                onDragStart = { s ->
                    dragStart = s
                    dragEnd = s
                },
                onDrag = { change, amount ->
                    change.consume()
                    dragEnd = (dragEnd ?: change.position) + amount
                },
                onDragEnd = {
                    val s = dragStart
                    val e = dragEnd
                    dragStart = null
                    dragEnd = null
                    if (s != null && e != null) completeBox(s, e)
                },
                onDragCancel = {
                    dragStart = null
                    dragEnd = null
                },
            )
        }
    } else {
        Modifier
            .pointerInput(pageIndex, boxSize) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Exit -> {
                                lastHoverPoint = null
                                lastShiftHoverBubbleId = null
                            }
                            PointerEventType.Move -> {
                                if (event.changes.none { it.pressed }) {
                                    val pos = event.changes.firstOrNull()?.position
                                    lastHoverPoint = pos
                                    val mods = event.keyboardModifiers
                                    if (pos != null &&
                                        mods.isShiftPressed &&
                                        !mods.isCtrlPressed &&
                                        !mods.isAltPressed &&
                                        !mods.isMetaPressed &&
                                        !latestDrawBoxMode
                                    ) {
                                        triggerShiftHover(pos)
                                    } else if (!mods.isShiftPressed) {
                                        lastShiftHoverBubbleId = null
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            .pointerInput(pageIndex, ocr, boxSize) {
                detectTapGestures(
                    onTap = { tap ->
                        if (boxSize.width <= 0f || boxSize.height <= 0f) {
                            onToggleHud()
                            return@detectTapGestures
                        }
                        val nx = tap.x / boxSize.width
                        val ny = tap.y / boxSize.height
                        val hit = ocr?.bubbles
                            ?.filter { b -> nx in b.box.x..b.box.right && ny in b.box.y..b.box.bottom }
                            ?.minByOrNull { it.box.width * it.box.height }
                        if (hit != null) {
                            onBubbleTap(pageIndex, hit)
                        } else {
                            onToggleHud()
                        }
                    },
                )
            }
            .pointerInput(pageIndex, boxSize) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { s ->
                        dragStart = s
                        dragEnd = s
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragEnd = (dragEnd ?: change.position) + amount
                    },
                    onDragEnd = {
                        val s = dragStart
                        val e = dragEnd
                        dragStart = null
                        dragEnd = null
                        if (s != null && e != null) completeBox(s, e)
                    },
                    onDragCancel = {
                        dragStart = null
                        dragEnd = null
                    },
                )
            }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .onSizeChanged { boxSize = it.toSize() }
            .then(inputModifier),
    ) {
        if (bitmap == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (motionEnabled) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                    Text(
                        text = "Page ${pageIndex + 1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                )
                val strokePx = 1.5.dp.toPx()
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                for (bubble in ocr?.bubbles.orEmpty()) {
                    val isSelected = selectedBubbleId != null && bubble.id == selectedBubbleId
                    if (!showBubbleOutlines && !isSelected) continue
                    val left = bubble.box.x * size.width
                    val top = bubble.box.y * size.height
                    val w = bubble.box.width * size.width
                    val h = bubble.box.height * size.height
                    if (w <= 1f || h <= 1f) continue
                    drawRoundRect(
                        color = if (isSelected) selectedStrokeColor else bubbleStrokeColor,
                        topLeft = Offset(left, top),
                        size = Size(w, h),
                        cornerRadius = corner,
                        style = Stroke(width = if (isSelected) 2.5.dp.toPx() else strokePx),
                    )
                }
                val s = dragStart
                val e = dragEnd
                if (s != null && e != null) {
                    val left = minOf(s.x, e.x)
                    val top = minOf(s.y, e.y)
                    val w = abs(e.x - s.x)
                    val h = abs(e.y - s.y)
                    if (w > 2f && h > 2f) {
                        drawRect(
                            color = drawBoxStrokeColor,
                            topLeft = Offset(left, top),
                            size = Size(w, h),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterEndCard(
    endState: ChapterEndState,
    mihonInstalled: Boolean,
    eInk: Boolean,
    onNextChapter: (app.honmani.reader.data.manga.MangaChapter) -> Unit,
    onOpenMihon: () -> Unit,
    onBackToSeries: () -> Unit,
    onStay: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp),
        ) {
            when (endState) {
                is ChapterEndState.NextChapterAvailable -> {
                    Text(
                        text = "Finished chapter",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Up next: ${endState.chapter.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { onNextChapter(endState.chapter) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Next chapter")
                    }
                }
                ChapterEndState.NoMoreDownloadedChapters -> {
                    Text(
                        text = "No more downloaded chapters",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Download more chapters to keep reading. Your progress here is saved.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (mihonInstalled) {
                        Button(
                            onClick = onOpenMihon,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Open Mihon")
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onBackToSeries,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Back to series")
                }
                if (onStay != null) {
                    TextButton(
                        onClick = onStay,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Stay on page")
                    }
                }
            }
        }
    }
}

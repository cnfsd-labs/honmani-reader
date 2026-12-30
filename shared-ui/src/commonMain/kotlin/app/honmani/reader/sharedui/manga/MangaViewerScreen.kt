/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
@file:OptIn(ExperimentalMaterial3Api::class)

package app.honmani.reader.sharedui.manga

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.honmani.reader.data.manga.MangaBackground
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaCut
import app.honmani.reader.data.manga.MangaEdgeTaps
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaOcrModelCatalog
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.manga.MangaPageFit
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.manga.MangaRotation
import app.honmani.reader.data.manga.MangaShelf
import app.honmani.reader.data.manga.MangaWidePages
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.SpotText
import app.honmani.reader.lookup.WordAtTap
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.inWriteTransaction
import app.honmani.reader.sharedui.ocr.bytesToMbInt
import app.honmani.reader.sharedui.platform.BackHandlers
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.MangaLookupRequest
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import app.honmani.reader.sharedui.resources.manga_draw_box_short
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.action_dismiss
import app.honmani.reader.sharedui.resources.action_more_options
import app.honmani.reader.sharedui.resources.ic_ambience
import app.honmani.reader.sharedui.resources.ic_bookmark
import app.honmani.reader.sharedui.resources.ic_bookmark_add
import app.honmani.reader.sharedui.resources.ic_bubble
import app.honmani.reader.sharedui.resources.ic_bubble_outline
import app.honmani.reader.sharedui.resources.ic_crop
import app.honmani.reader.sharedui.resources.ic_rotation
import app.honmani.reader.sharedui.resources.ic_skip_next
import app.honmani.reader.sharedui.resources.ic_skip_previous
import app.honmani.reader.sharedui.resources.ic_tune
import app.honmani.reader.sharedui.resources.manga_bookmark
import app.honmani.reader.sharedui.resources.manga_bookmark_remove
import app.honmani.reader.sharedui.resources.manga_bubble_frames
import app.honmani.reader.sharedui.resources.manga_chapter_empty
import app.honmani.reader.sharedui.resources.manga_chapter_open_failed
import app.honmani.reader.sharedui.resources.manga_chapter_unknown
import app.honmani.reader.sharedui.resources.manga_chapters
import app.honmani.reader.sharedui.resources.manga_crop_margins
import app.honmani.reader.sharedui.resources.manga_detecting_text
import app.honmani.reader.sharedui.resources.manga_display
import app.honmani.reader.sharedui.resources.manga_display_rotation
import app.honmani.reader.sharedui.resources.manga_draw_box
import app.honmani.reader.sharedui.resources.manga_draw_box_exit
import app.honmani.reader.sharedui.resources.manga_draw_box_hint
import app.honmani.reader.sharedui.resources.manga_find
import app.honmani.reader.sharedui.resources.manga_minutes_left
import app.honmani.reader.sharedui.resources.manga_models_downloading
import app.honmani.reader.sharedui.resources.manga_models_get
import app.honmani.reader.sharedui.resources.manga_models_hint
import app.honmani.reader.sharedui.resources.manga_next_chapter
import app.honmani.reader.sharedui.resources.manga_no_text_recognition
import app.honmani.reader.sharedui.resources.manga_opening_chapter
import app.honmani.reader.sharedui.resources.manga_page_ocr_failed
import app.honmani.reader.sharedui.resources.manga_page_of
import app.honmani.reader.sharedui.resources.manga_pages_of
import app.honmani.reader.sharedui.resources.manga_panels
import app.honmani.reader.sharedui.resources.manga_previous_chapter
import app.honmani.reader.sharedui.resources.manga_reading_direction
import app.honmani.reader.sharedui.resources.manga_region_empty
import app.honmani.reader.sharedui.resources.manga_region_failed
import app.honmani.reader.sharedui.resources.manga_scan_visible
import app.honmani.reader.sharedui.resources.manga_scan_visible_running
import app.honmani.reader.sharedui.resources.manga_scroll_on
import app.honmani.reader.sharedui.resources.settings_ambience
import app.honmani.reader.ui.PlainSlider
import app.honmani.reader.ui.onboarding.messageRes
import app.honmani.reader.ui.settings.AmbienceDialog
import app.honmani.reader.ui.settings.AmbienceWhileReading
import app.honmani.reader.ui.settings.OcrModelsSettingsScreen
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val VIEWER_TAG = "Honmani.manga.viewer"
private const val STATS_IDLE_MS = 5 * 60_000L
private const val STATS_TICK_MS = 5_000L
private const val STATS_FLUSH_SECONDS = 30L
private const val PAGE_SETTLE_MS = 160
/** A server that takes longer no longer moves the page being read. */
private const val SERVER_PATIENCE_MS = 5_000L

/** Pages passed quickly are not worth a word to the server. */
private const val SERVER_PAGE_REST_MS = 10_000L
private const val PAGES_REST_MS = 400L
private const val SLIDER_SETTLE_MS = 600L
private const val PAGE_SHIFT_MS = 220
private const val TURN_MS = 260
private const val END_REST_MS = 400L

/** From this width on a screen wider than high has room for the lookup beside the page. */
private val ROOM_BESIDE = 560.dp

/** Turns to [page], also right after a touch that stopped the pages while they moved. */
private suspend fun PagerState.turnTo(page: Int, motion: Boolean) {
    // Letting go of the pages makes them settle first; what comes later wins.
    if (isScrollInProgress) repeat(2) { withFrameNanos { } }
    if (motion) animateScrollToPage(page, animationSpec = tween(TURN_MS)) else scrollToPage(page)
}

private data class ActiveMangaLookup(
    val request: MangaLookupRequest,
    val engine: MangaOcrSource,
    val bubbleId: String?,
    /** The characters of the word shown, for marking it on the page. */
    val word: IntRange? = null,
)

/** This bubble read again: where the characters of another text are is not known. */
internal fun MangaBubble.withNewText(text: String, engine: MangaOcrSource): MangaBubble =
    copy(text = text, lines = listOf(text), engine = engine, characters = if (text == this.text) characters else emptyList())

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
    /** To the series' chapters, wherever the reader came from. */
    onOpenSeries: () -> Unit = onBack,
    /** Opens at this page instead of the saved one, which stays until the reader turns a page; null: the saved one. */
    atPage: Int? = null,
    /** The volume buttons turn the pages, as they do in books. */
    volumeKeys: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val wideLayout = LocalLayoutMode.current == LayoutMode.Expanded
    val motionEnabled = LocalMotionEnabled.current
    val eInk = LocalEInk.current
    val scope = rememberCoroutineScope()

    AmbienceWhileReading()
    var choosingAmbience by remember { mutableStateOf(false) }
    if (choosingAmbience) AmbienceDialog(onDismiss = { choosingAmbience = false })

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
    // A file of the reader's own, one from a server or in another folder has nothing to do with Mihon.
    val fromMihon = remember(chapter, snapshot.watchedFolders) {
        val folder = snapshot.watchedFolders.firstOrNull { it.id == chapter?.watchedFolderId }
        folder != null && MangaShelf.isMihons(folder, container.mangaFolders.backups.value[folder.id] ?: 0L) && actions.isMihonInstalled()
    }
    val previousChapter = remember(allChapters, chapterKey) {
        MangaViewerState.previousDownloadedChapter(allChapters, chapterKey)
    }
    val chosenMode = series?.readingMode ?: MangaReadingMode.RTL_PAGED
    val pairOnlyWide by container.mangaShelfSettings.pairOnlyWide.collectAsState()
    val pairSideways by container.mangaShelfSettings.pairSideways.collectAsState()
    val panelsForAll by container.mangaShelfSettings.panelByPanel.collectAsState()
    val panelByPanel = series?.panelByPanel ?: panelsForAll
    val wholePageFirst by container.mangaShelfSettings.wholePageFirst.collectAsState()
    val edgeTaps by container.mangaShelfSettings.edgeTaps.collectAsState()
    val edgesOverText by container.mangaShelfSettings.edgesOverText.collectAsState()
    val stripRoom by container.mangaShelfSettings.stripRoom.collectAsState()
    val stripGaps by container.mangaShelfSettings.stripGaps.collectAsState()
    val ownVolumeKeys by container.mangaShelfSettings.volumeKeys.collectAsState()
    val window = LocalWindowInfo.current.containerSize
    // A phone held sideways, too: from below, the panel would cover all of the page.
    val beside = wideLayout || (window.width > window.height && with(LocalDensity.current) { window.width.toDp() } >= ROOM_BESIDE)
    val readingMode = MangaViewerState.shownMode(chosenMode, pairOnlyWide, pairSideways && !panelByPanel, wide = window.width > window.height)
    // The cover stands alone, unless the pairs of this series only fit together the other way round.
    val coverSingle = series?.pairedFromCover != true
    // Double pages found so far: next to another one they would have half of the screen. Known when a page is loaded.
    var wide by remember(seriesId, chapterKey) { mutableStateOf(emptySet<Int>()) }
    val pageFit by container.mangaShelfSettings.pageFit.collectAsState()
    val widePages by container.mangaShelfSettings.widePages.collectAsState()
    val seriesTitle = series?.title.orEmpty()
    val chapterTitle = chapter?.title ?: chapterKey
    var hudVisible by remember { mutableStateOf(true) }

    // The page alone on the screen: the clock and the navigation bar go with the bars of the viewer.
    LifecycleResumeEffect(actions, hudVisible) {
        actions.showSystemBars(hudVisible)
        onPauseOrDispose { actions.showSystemBars(true) }
    }

    // Keep screen awake while reading manga.
    DisposableEffect(actions) {
        actions.keepScreenOn(true)
        onDispose { actions.keepScreenOn(false) }
    }

    val rotationOfAll by container.mangaShelfSettings.rotation.collectAsState()
    val rotation = series?.rotation ?: rotationOfAll
    DisposableEffect(actions, rotation) {
        actions.setRotation(rotation)
        onDispose { actions.setRotation(MangaRotation.AUTO) }
    }
    val look by container.mangaShelfSettings.look.collectAsState()
    val pageColors = remember(look) { if (look.plain) null else ColorFilter.colorMatrix(ColorMatrix(look.matrix())) }
    val pageNumber by container.mangaShelfSettings.pageNumber.collectAsState()

    // Open chapter in place on IO and close cleanly when leaving or switching chapters.
    var openedChapter by remember(seriesId, chapterKey) { mutableStateOf<OpenedMangaChapter?>(null) }
    var openError by remember(seriesId, chapterKey) { mutableStateOf<StringResource?>(null) }
    var loadingChapter by remember(seriesId, chapterKey) { mutableStateOf(true) }

    LaunchedEffect(seriesId, chapterKey, chapter?.fileHandle) {
        loadingChapter = true
        openError = null
        val target = chapter
        if (target == null) {
            openedChapter = null
            openError = Res.string.manga_chapter_unknown
            loadingChapter = false
            return@LaunchedEffect
        }
        var opened: OpenedMangaChapter? = null
        try {
            withContext(Dispatchers.IO) {
                opened = runCatching {
                    openChapterInPlace(
                        chapter = target,
                        watchedFolders = store.watchedFolders(),
                        openTree = actions::openDocumentTree,
                    )
                }.onFailure {
                    HonmaniLog.w(VIEWER_TAG, "Failed to open manga chapter $seriesId/$chapterKey", it)
                }.getOrNull()
            }
        } catch (e: CancellationException) {
            // Left while it was opening: nobody else closes it.
            opened?.close()
            throw e
        }
        val ready = opened?.takeIf { it.source.pageCount > 0 }
        if (ready == null) {
            opened?.close()
            openedChapter = null
            openError = Res.string.manga_chapter_open_failed
        } else {
            openedChapter = ready
        }
        loadingChapter = false
    }

    // After the pages: a tap on a bubble uses the splitter once it is there.
    LaunchedEffect(openedChapter != null) {
        if (openedChapter != null) container.wordMarker.prepare()
    }

    DisposableEffect(openedChapter) {
        val toClose = openedChapter
        onDispose {
            // Not here: closing waits for a page still being read.
            if (toClose != null) container.applicationScope.launch(Dispatchers.IO) { runCatching { toClose.close() } }
        }
    }

    val pageCount = openedChapter?.source?.pageCount ?: 0
    val bitmapCache = remember(seriesId, chapterKey) { MangaBitmapCache<Int>(maxEntries = 10) }
    val ocrByPage = remember(seriesId, chapterKey) { mutableStateMapOf<Int, MangaPageOcr>() }
    // Their text could not be recognised: the bar below says so instead of still looking for it.
    val failedPages = remember(seriesId, chapterKey) { mutableStateSetOf<Int>() }

    // The chapter reached by turning back from the one after it: it opens at its end.
    var backInto by remember { mutableStateOf<String?>(null) }
    val fromEnd = backInto == chapterKey
    // Starts at the saved page; a chapter read to its end starts over.
    var currentPageIndex by rememberSaveable(seriesId, chapterKey) {
        mutableIntStateOf(chapter?.takeIf { fromEnd }?.let(MangaViewerState::lastPage) ?: atPage ?: chapter?.let(MangaViewerState::startPage) ?: 0)
    }
    // Opened to look something up again: that alone doesn't move the reader's place.
    var turned by rememberSaveable(seriesId, chapterKey) { mutableStateOf(atPage == null) }
    // The slider's own page changes keep the bars; turned by hand, the page is what counts.
    var slidAt by remember { mutableLongStateOf(0L) }
    val barsForPage = remember(seriesId, chapterKey) { intArrayOf(currentPageIndex) }
    LaunchedEffect(currentPageIndex) {
        if (barsForPage[0] == currentPageIndex) return@LaunchedEffect
        barsForPage[0] = currentPageIndex
        if (System.currentTimeMillis() - slidAt > SLIDER_SETTLE_MS * 2) hudVisible = false
    }
    LaunchedEffect(currentPageIndex, pageCount) {
        // Read on from there, the pages come in from their start again.
        if (fromEnd && currentPageIndex < pageCount - 2) backInto = null
    }
    LaunchedEffect(pageCount) {
        if (pageCount > 0 && currentPageIndex >= pageCount) {
            currentPageIndex = pageCount - 1
        }
    }

    var showBubbleOutlines by rememberSaveable { mutableStateOf(false) }
    val cropAll by container.mangaShelfSettings.cropMargins.collectAsState()
    val cropMargins = series?.cropMargins ?: cropAll
    val byPanel = panelByPanel && (readingMode == MangaReadingMode.RTL_PAGED || readingMode == MangaReadingMode.LTR_PAGED || readingMode == MangaReadingMode.VERTICAL_SNAP)
    val splitWide = widePages == MangaWidePages.HALVES && !MangaViewerState.isContinuousOrPair(readingMode) &&
        MangaGestureMath.isUpright(window.width.toFloat() / window.height.coerceAtLeast(1))
    // Pages are gone through in parts: their panels, or the halves of a double page.
    val inSteps = byPanel || splitWide
    val fit = if (byPanel) MangaPageFit.WHOLE else pageFit
    var drawBoxMode by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    var showEndOverlay by remember(seriesId, chapterKey) { mutableStateOf(false) }
    // When the end was shown: a tap meant for the last page must not run on into the next chapter.
    var endShownAt by remember(seriesId, chapterKey) { mutableLongStateOf(0L) }
    // Before the first page: the chapter before is one more turn away.
    var showStartCard by remember(seriesId, chapterKey) { mutableStateOf(false) }
    fun openChapter(key: String, atEnd: Boolean = false) {
        backInto = if (atEnd) key else null
        onOpenChapter(seriesId, key)
    }

    val straightOn by container.mangaShelfSettings.straightOn.collectAsState()

    fun showEnd() {
        if (straightOn && chapterEndState is ChapterEndState.NextChapterAvailable) {
            openChapter(chapterEndState.chapter.canonicalChapterKey)
            return
        }
        if (!showEndOverlay) endShownAt = System.currentTimeMillis()
        showEndOverlay = true
    }
    var showDisplay by rememberSaveable { mutableStateOf(false) }
    var showChapters by rememberSaveable { mutableStateOf(false) }
    var showFind by rememberSaveable { mutableStateOf(false) }
    var heldPage by remember(seriesId, chapterKey) { mutableStateOf<PageSpot?>(null) }
    var shiftHeld by remember { mutableStateOf(false) }
    val modelHintDismissed by container.mangaShelfSettings.recognitionOffered.collectAsStateWithLifecycle()
    // The page that downloads the models, over the chapter.
    var showModels by rememberSaveable { mutableStateOf(false) }
    var scanningRegion by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<StringResource?>(null) }
    var activeLookup by remember(seriesId, chapterKey) { mutableStateOf<ActiveMangaLookup?>(null) }
    // The search for the word under the last tap, before its lookup opens.
    // Marked from the tap on; the panel opens when the word is found.
    var tappedBubbleId by remember(seriesId, chapterKey) { mutableStateOf<String?>(null) }
    var findingWord by remember(seriesId, chapterKey) { mutableStateOf<Job?>(null) }

    var currentStepIndex by remember(seriesId, chapterKey, readingMode, coverSingle, wide) {
        mutableIntStateOf(MangaViewerState.stepIndexForPage(readingMode, currentPageIndex, pageCount, coverSingle, wide))
    }

    // Each page keeps its own controller: a page's gesture handlers hold on to the one they started with.
    val zoomControllers = remember(seriesId, chapterKey, readingMode, coverSingle, wide) { HashMap<Int, MangaZoomController>() }
    fun zoomControllerOf(step: Int): MangaZoomController = zoomControllers.getOrPut(step) { MangaZoomController() }

    /** The magnification while the pages are one below the other. */
    val stripZoom = remember(seriesId, chapterKey) { MangaStripZoom() }
    val haptics = rememberHaptics()

    /** A double tap while the pages still move: the one coming to rest is zoomed, without waiting for it. */
    fun zoomMovingPage(pager: PagerState, at: Offset) {
        val step = pager.targetPage
        zoomControllerOf(step).doubleTap?.invoke(at)
        scope.launch {
            // The touch itself still holds the pages; what moves them after it must not be fought over.
            withTimeoutOrNull(PAGES_REST_MS) { snapshotFlow { pager.isScrollInProgress }.first { !it } }
            if (pager.currentPage == step && pager.currentPageOffsetFraction == 0f) return@launch
            if (motionEnabled) pager.animateScrollToPage(step, animationSpec = tween(PAGE_SETTLE_MS)) else pager.scrollToPage(step)
        }
    }
    val activeZoomController = zoomControllerOf(currentStepIndex)
    LaunchedEffect(zoomControllers, currentStepIndex) {
        for ((step, controller) in zoomControllers) {
            if (step != currentStepIndex) controller.reset()
        }
    }

    val focusRequester = remember { FocusRequester() }
    // While the lookup has the focus (the AI question field), keys are for typing there.
    var lookupFocused by remember { mutableStateOf(false) }
    fun takeFocus() {
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(seriesId, chapterKey, activeLookup == null) {
        if (activeLookup == null) {
            lookupFocused = false
            takeFocus()
        }
    }

    // Track active reading seconds and characters read for ReadingDao stats.
    val statsBookId = remember(seriesId) { MangaLibraryStore.mangaStatsBookId(seriesId) }
    var lastActivityMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val stats = remember(seriesId, chapterKey) { MangaChapterStats(ocrByPage, container.mangaShelfSettings::noteRead) }

    var readingSpot by remember(seriesId, chapterKey) { mutableStateOf<Job?>(null) }
    // Places tapped where there was no text: a tap there only shows the bars.
    val emptySpots = remember(seriesId, chapterKey) { mutableListOf<PageSpot>() }

    fun markActivity() {
        lastActivityMs = System.currentTimeMillis()
        // Whoever goes on reading no longer waits for a text at the place tapped before.
        readingSpot?.cancel()
    }

    suspend fun flushReadingStats(chapterStats: MangaChapterStats) {
        val (secs, chars) = chapterStats.take()
        if (secs <= 0L && chars <= 0L) return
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

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(seriesId, chapterKey, lifecycle) {
        // Not with the screen off or another app in front: that is not reading.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            markActivity()
            try {
                while (true) {
                    delay(STATS_TICK_MS)
                    val now = System.currentTimeMillis()
                    if (now - lastActivityMs < STATS_IDLE_MS) {
                        stats.addSeconds(STATS_TICK_MS / 1_000L)
                    }
                    if (stats.seconds >= STATS_FLUSH_SECONDS || stats.characters > 0L) {
                        // Not cut off by leaving the chapter: the numbers are already taken.
                        withContext(NonCancellable) { flushReadingStats(stats) }
                    }
                }
            } finally {
                container.mangaServers.send(seriesId, chapterKey)
                // The system may end the app in the background.
                withContext(NonCancellable) { flushReadingStats(stats) }
            }
        }
    }

    LaunchedEffect(seriesId, chapterKey, currentPageIndex) {
        delay(SERVER_PAGE_REST_MS)
        container.mangaServers.send(seriesId, chapterKey)
    }

    // Persist page progress and credit characters from the page just finished.
    LaunchedEffect(currentPageIndex, pageCount, readingMode) {
        if (pageCount <= 0) return@LaunchedEffect
        markActivity()
        stats.show(MangaViewerState.pagesShownWith(readingMode, currentPageIndex, pageCount, coverSingle, wide), System.currentTimeMillis())

        // Shown together with its neighbour, the page asked for may be the second of the two.
        if (!turned && atPage in MangaViewerState.pagesShownWith(readingMode, currentPageIndex, pageCount, coverSingle, wide)) return@LaunchedEffect
        turned = true
        val reachedEnd = when (readingMode) {
            MangaReadingMode.DOUBLE_SPREAD -> {
                val spreads = MangaGestureMath.buildSpreads(pageCount, coverSingle = coverSingle, wide = wide)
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

    DisposableEffect(seriesId, chapterKey) {
        val saveAtExit: suspend () -> Unit = {
            stats.show(emptyList(), System.currentTimeMillis())
            flushReadingStats(stats)
        }
        container.unsavedReading += saveAtExit
        onDispose {
            container.unsavedReading -= saveAtExit
            stats.show(emptyList(), System.currentTimeMillis())
            container.applicationScope.launch(Dispatchers.IO) { flushReadingStats(stats) }
        }
    }

    // Load OCR for visible pages (Mokuro -> cache -> on-device Manga OCR) and prefetch lookahead.
    var continuousPages by remember(seriesId, chapterKey, readingMode) { mutableStateOf(emptyList<Int>()) }
    val visiblePageIndices = remember(currentPageIndex, pageCount, readingMode, coverSingle, wide, continuousPages) {
        continuousPages.ifEmpty { MangaViewerState.pagesShownWith(readingMode, currentPageIndex, pageCount, coverSingle, wide) }
    }

    // A pair counts as both its pages; a strip only as the page it is at.
    val pagesTogether = remember(currentPageIndex, pageCount, readingMode, coverSingle, wide) {
        MangaViewerState.pagesShownWith(readingMode, currentPageIndex, pageCount, coverSingle, wide)
    }

    // Its pages are of a chapter that is closed when another is opened.
    val prefetching = remember { object { var job: Job? = null } }
    DisposableEffect(openedChapter) { onDispose { prefetching.job?.cancel() } }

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
                // An outdated one is shown until it is read again.
                if (!cached.isOutdated) continue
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
            // Swiped away meanwhile: that is no failure.
            ensureActive()
            if (computed != null) {
                failedPages -= pIdx
                ocrByPage[pIdx] = computed
            } else if (cached == null) {
                failedPages += pIdx
            }
        }

        if (mangaOcrInstalled) {
            val anchor = visiblePageIndices.maxOrNull() ?: currentPageIndex
            prefetching.job = container.mangaPageOcrService.prefetchAround(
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
            )
        }
    }

    suspend fun encodePanelCropJpeg(pageIndex: Int, box: MangaBox): ByteArray? = withContext(Dispatchers.IO) {
        val opened = openedChapter ?: return@withContext null
        runCatching {
            val rgb = opened.source.decodePage(pageIndex, maxDimension = 1400) ?: return@runCatching null
            val scene = MangaCut.scene(box, MangaPanels.find(rgb, readingMode != MangaReadingMode.LTR_PAGED), rgb.width.toFloat() / rgb.height)
            val px = scene.toPixelBox(rgb.width, rgb.height)
            val crop = rgb.crop(px.x, px.y, px.width, px.height)
            PlatformImages.encodeJpeg(crop, quality = 85)
        }.getOrNull()
    }

    fun openBubbleLookup(pageIndex: Int, bubble: MangaBubble, wordStart: Int) {
        markActivity()
        val opened = openedChapter ?: return
        val bubbles = ocrByPage[pageIndex]?.bubbles.orEmpty()
        val idx = bubbles.indexOfFirst { it.id == bubble.id }
        val (before, after) = MangaViewerState.extractSurroundingContext(bubbles, idx, maxEachSide = 3)
        takeFocus()
        val request = MangaLookupRequest(
            text = bubble.text,
            sentence = bubble.text,
            wordStart = wordStart,
            // Also called for a word tapped in the panel's sentence.
            onWordFound = { start, length ->
                activeLookup?.takeIf { it.bubbleId == bubble.id }?.let { activeLookup = it.copy(word = start until start + length) }
            },
            beforeSentences = before,
            afterSentences = after,
            bubbleBox = bubble.box,
            panelImage = { encodePanelCropJpeg(pageIndex, bubble.box) },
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
        // The panel doesn't look the same word up again, so its mark stays.
        val marked = activeLookup?.takeIf { it.bubbleId == bubble.id }?.word?.takeIf { it.first == wordStart }
        activeLookup = ActiveMangaLookup(
            request = request,
            engine = bubble.engine,
            bubbleId = bubble.id,
            word = marked,
        )
    }

    /** Looks up the word at the tapped [character] of a bubble, or its first one if the places of the characters are not known. */
    fun onBubbleTap(pageIndex: Int, bubble: MangaBubble, character: Int?) {
        markActivity()
        findingWord?.cancel()
        tappedBubbleId = null
        if (character == null) {
            openBubbleLookup(pageIndex, bubble, wordStart = 0)
            return
        }
        tappedBubbleId = bubble.id
        if (activeLookup?.bubbleId == bubble.id) container.mangaShelfSettings.wordsHintDone()
        findingWord = scope.launch {
            val misread = bubble.engine == MangaOcrSource.LOCAL_MANGA_OCR && withContext(Dispatchers.IO) {
                SpotText.isMisread(bubble.text, bubble.box.width * bubble.box.height) { text ->
                    container.dictionaryLookup.lookup(text).entries.firstOrNull()?.source?.length ?: 0
                }
            }
            if (misread) {
                // As a tap on the art beside it.
                tappedBubbleId = null
                if (activeLookup != null) activeLookup = null else hudVisible = !hudVisible
                return@launch
            }
            val start = withContext(Dispatchers.IO) {
                WordAtTap.start(bubble.text, character) { text ->
                    LookupGroups.from(container.dictionaryLookup.lookup(text)).firstOrNull()?.source?.length ?: 0
                }
            }
            openBubbleLookup(pageIndex, bubble, start)
            tappedBubbleId = null
        }
    }

    /**
     * Looks for text at a place where reading the page found none, such as a slanted sign, and looks it up. [asked]:
     * chosen in the menu of a held page, so it says when there is nothing.
     */
    fun readSpot(spot: PageSpot?, asked: Boolean = false) {
        val opened = openedChapter ?: return
        val page = spot?.takeIf { it.isOnPage }?.let { ocrByPage[it.pageIndex] }
        if (!asked && (spot == null || page == null || !mangaOcrInstalled || emptySpots.any { it.isNear(spot) })) return
        if (!mangaOcrInstalled) {
            showModels = true
            return
        }
        if (spot == null || page == null) {
            statusBanner = Res.string.manga_region_empty
            return
        }
        readingSpot?.cancel()
        readingSpot = scope.launch {
            if (asked) scanningRegion = true
            try {
                val found = withContext(Dispatchers.IO) {
                    opened.source.decodePage(spot.pageIndex)?.let { container.mangaPageOcrService.readSpot(it, spot.x, spot.y) }
                }
                ensureActive()
                if (found == null) {
                    emptySpots += spot
                    if (asked) statusBanner = Res.string.manga_region_empty
                    return@launch
                }
                // Nobody asked for it: something that is no word is left alone, and the menu stays.
                val worth = asked || withContext(Dispatchers.IO) {
                    SpotText.isWorthShowing(found.text) { text ->
                        container.dictionaryLookup.lookup(text).entries.firstOrNull()?.source?.length ?: 0
                    }
                }
                if (!worth) {
                    emptySpots += spot
                    return@launch
                }
                val bubble = found.copy(id = "p${spot.pageIndex}_s${page.bubbles.size}")
                val updated = page.copy(bubbles = page.bubbles + bubble)
                ocrByPage[spot.pageIndex] = updated
                if (page.source != MangaOcrSource.MOKURO) {
                    launch(Dispatchers.IO + NonCancellable) { runCatching { container.mangaOcrCache.put(seriesId, chapterKey, updated) } }
                }
                readingSpot = null
                hudVisible = false
                onBubbleTap(spot.pageIndex, bubble, bubble.characterAt(spot.x, spot.y))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w(VIEWER_TAG, "Reading a tapped place failed", e)
                if (asked) statusBanner = Res.string.manga_region_failed
            } finally {
                if (asked) scanningRegion = false
            }
        }
    }

    /** Shows a re-read bubble's new text and keeps it, so the next tap on the bubble finds it too. */
    fun updateLookup(current: ActiveMangaLookup, request: MangaLookupRequest, engine: MangaOcrSource) {
        // A slow answer must not push away the lookup of a bubble tapped since.
        if (activeLookup?.request === current.request) {
            val word = current.word.takeIf { request.text == current.request.text }
            activeLookup = current.copy(request = request, engine = engine, word = word)
        }
        val page = ocrByPage[request.pageIndex] ?: return
        if (current.bubbleId == null) return
        val updated = page.copy(
            bubbles = page.bubbles.map {
                if (it.id == current.bubbleId) it.withNewText(request.text, engine) else it
            },
        )
        ocrByPage[request.pageIndex] = updated
        // A .mokuro file is read again each time and wins over the cache.
        if (page.source != MangaOcrSource.MOKURO) {
            scope.launch(Dispatchers.IO) {
                runCatching { container.mangaOcrCache.put(seriesId, chapterKey, updated) }
            }
        }
    }

    fun scanBoxRegion(pageIndex: Int, box: MangaBox) {
        markActivity()
        drawBoxMode = false
        val opened = openedChapter ?: return
        if (!mangaOcrInstalled) {
            showModels = true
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
                    statusBanner = Res.string.manga_region_empty
                    return@launch
                }
                val request = MangaLookupRequest(
                    text = recognized,
                    sentence = recognized,
                    bubbleBox = box,
                    panelImage = { encodePanelCropJpeg(pageIndex, box) },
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w(VIEWER_TAG, "Region OCR failed", e)
                statusBanner = Res.string.manga_region_failed
            } finally {
                scanningRegion = false
            }
        }
    }

    fun handleBackPress() {
        when {
            showEndOverlay -> showEndOverlay = false
            showStartCard -> showStartCard = false
            activeLookup != null -> activeLookup = null
            drawBoxMode -> drawBoxMode = false
            activeZoomController.isMagnified && !activeZoomController.onPanel -> activeZoomController.reset()
            readingMode == MangaReadingMode.CONTINUOUS_VERTICAL && stripZoom.isZoomed -> stripZoom.reset()
            else -> onBack()
        }
    }

    // The bubble looked up stays in view: the page makes room for the panel, and comes back after it.
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var panelHeight by remember { mutableIntStateOf(0) }
    val shiftGap = with(LocalDensity.current) { 16.dp.toPx() }
    val shiftTop = with(LocalDensity.current) { (if (hudVisible) 112.dp else 48.dp).toPx() }
    val lookedUp = activeLookup?.request?.takeIf { !beside }
    val wantedShift = remember(lookedUp?.pageIndex, lookedUp?.bubbleBox, panelHeight, viewSize) {
        val box = lookedUp?.bubbleBox ?: return@remember 0f
        val (top, bottom) = if (readingMode == MangaReadingMode.CONTINUOUS_VERTICAL) {
            stripZoom.bandInWindow(lookedUp.pageIndex, box.y, box.bottom)
        } else {
            activeZoomController.bandInView(lookedUp.pageIndex, box)
        } ?: return@remember 0f
        MangaGestureMath.shiftAbovePanel(top, bottom, viewSize.height.toFloat(), panelHeight.toFloat(), shiftTop, shiftGap)
    }
    val pageShift = animateFloatAsState(wantedShift, if (motionEnabled) tween(PAGE_SHIFT_MS) else snap(), label = "pageShift")

    PlatformBackHandler(onBack = { handleBackPress() })

    // Paging / scroll controllers bridged via a single navigation lambda for keyboard + tap zones.
    var navigateStepCallback by remember { mutableStateOf<(Int) -> Unit>({}) }

    // Read on elsewhere: there, unless pages were turned here before the server answered.
    val stepOfPage by rememberUpdatedState { page: Int ->
        if (pageCount == 0) null else MangaViewerState.stepIndexForPage(readingMode, page.coerceAtMost(pageCount - 1), pageCount, coverSingle, wide)
    }
    LaunchedEffect(seriesId, chapterKey) {
        if (atPage != null || fromEnd) return@LaunchedEffect
        val asked = System.currentTimeMillis()
        val opened = currentPageIndex
        val page = container.mangaServers.pull(seriesId, chapterKey) ?: return@LaunchedEffect
        if (currentPageIndex != opened || System.currentTimeMillis() - asked > SERVER_PATIENCE_MS) return@LaunchedEffect
        val step = stepOfPage(page)
        if (step == null) currentPageIndex = page else navigateStepCallback(step)
    }
    // Continuous mode only: scrolls by a share of the window's height.
    var scrollByWindow by remember(readingMode) { mutableStateOf<((Float) -> Unit)?>(null) }

    /** The panel goes with a tap beside it, as over a book; where there is room for it anyway, it stays. */
    fun closePanel(): Boolean {
        if (wideLayout || activeLookup == null) return false
        activeLookup = null
        return true
    }

    /** On into the next chapter, from its announcement after the last page. */
    fun goOn() {
        if (System.currentTimeMillis() - endShownAt < END_REST_MS) return
        if (chapterEndState is ChapterEndState.NextChapterAvailable) {
            showEndOverlay = false
            openChapter(chapterEndState.chapter.canonicalChapterKey)
        }
    }

    /** Back into the chapter before, to its last page. */
    fun goBack() {
        if (previousChapter == null || System.currentTimeMillis() - endShownAt < END_REST_MS) return
        showStartCard = false
        openChapter(previousChapter.canonicalChapterKey, atEnd = true)
    }

    fun showStart() {
        if (previousChapter == null || showStartCard) return
        endShownAt = System.currentTimeMillis()
        showStartCard = true
    }

    // Where the last turn leads and when it began: a quick second one goes on from there, not from the page still leaving.
    val turningTo = remember(seriesId, chapterKey, readingMode, coverSingle, wide) { longArrayOf(-1L, 0L) }

    /** The page a turn starts from: the one being turned to, right after another turn. */
    fun stepNow(): Int =
        if (turningTo[0] >= 0 && System.currentTimeMillis() - turningTo[1] < TURN_MS * 2) turningTo[0].toInt() else currentStepIndex

    fun turnPage(direction: PageTurnDirection) {
        markActivity()
        closePanel()
        if (pageCount <= 0) return
        if (showEndOverlay) {
            if (direction == PageTurnDirection.NEXT) goOn() else showEndOverlay = false
            return
        }
        if (showStartCard) {
            if (direction == PageTurnDirection.PREVIOUS) goBack() else showStartCard = false
            return
        }
        val now = System.currentTimeMillis()
        val from = stepNow()
        if (inSteps && zoomControllerOf(from).stepPanel(forward = direction == PageTurnDirection.NEXT)) {
            // The next panel is what counts now, as after a page turned by hand.
            hudVisible = false
            return
        }
        val target = MangaViewerState.targetStepForTurn(
            mode = readingMode,
            currentStep = from,
            direction = direction,
            pageCount = pageCount,
            coverSingle = coverSingle,
            wide = wide,
        )
        if (target == null) {
            if (direction == PageTurnDirection.NEXT) showEnd() else showStart()
        } else {
            turningTo[0] = target.toLong()
            turningTo[1] = now
            if (inSteps) {
                zoomControllerOf(target).showPanel(if (direction == PageTurnDirection.NEXT) 0 else LAST_PANEL)
            } else {
                activeZoomController.reset()
            }
            navigateStepCallback(target)
        }
    }

    fun cardShown() = showEndOverlay || showStartCard

    /** Moves a page larger than the window on, if there is more of it that way. */
    fun panOn(step: Int, direction: PageTurnDirection): Boolean {
        if (cardShown() || zoomControllerOf(step).panOn?.invoke(direction == PageTurnDirection.NEXT) != true) return false
        hudVisible = false
        return true
    }

    /** Keys: a page, or in continuous mode part of a window (a strip there can be many windows long). */
    fun turnByKey(direction: PageTurnDirection, windowShare: Float = 0.85f) {
        val scroll = scrollByWindow
        if (scroll == null) {
            if (panOn(stepNow(), direction)) markActivity() else turnPage(direction)
        } else {
            markActivity()
            scroll(if (direction == PageTurnDirection.NEXT) windowShare else -windowShare)
        }
    }

    // The volume buttons, while no panel or page over the chapter is in the way.
    val latestTurnByKey by rememberUpdatedState { next: Boolean ->
        turnByKey(if (next) PageTurnDirection.NEXT else PageTurnDirection.PREVIOUS)
    }
    val keysTurn = (ownVolumeKeys ?: volumeKeys) && !showModels && pageCount > 0
    DisposableEffect(actions, keysTurn) {
        actions.setVolumePageTurn(if (keysTurn) { next -> latestTurnByKey(next) } else null)
        onDispose { actions.setVolumePageTurn(null) }
    }

    /** The page the last tap on an edge turned away from; -1: it did not turn one, [NOWHERE]: there is none on that side. */
    val turnedFrom = remember(zoomControllers) { intArrayOf(-1) }
    /** Where the slider or a search goes to, and since when: its page opens on the first panel, from whichever side it comes in. */
    val jumpingTo = remember(zoomControllers) { longArrayOf(-1, 0) }
    fun startAtFirstPanel(step: Int) {
        if (!inSteps) return
        jumpingTo[0] = step.toLong()
        jumpingTo[1] = System.currentTimeMillis()
        zoomControllerOf(step).showPanel(0)
    }
    val edgeRhythm = remember(zoomControllers) { MangaEdgeRhythm() }

    /** Back to the page left by the first of two quick taps, zoomed where they were. */
    fun zoomLeftPage(step: Int, at: Offset) {
        turningTo[0] = step.toLong()
        turningTo[1] = System.currentTimeMillis()
        navigateStepCallback(step)
        val controller = zoomControllerOf(step)
        scope.launch {
            withTimeoutOrNull(TURN_MS * 2L) {
                // Out of sight already, the page has to be there again and know its size.
                if (controller.doubleTap == null) {
                    while (controller.doubleTap == null) withFrameNanos { }
                    repeat(2) { withFrameNanos { } }
                }
                val size = controller.containerSize
                controller.doubleTap?.invoke(Offset(at.x * size.width, at.y * size.height))
            }
        }
    }

    fun tapEdge(direction: PageTurnDirection, at: Offset) {
        val from = turnedFrom[0]
        // Read in parts, taps on the edge go from one to the next.
        val whole = from >= 0 && zoomControllerOf(from).panels.size < 2
        when (edgeRhythm.tap(System.currentTimeMillis(), at.x, at.y)) {
            EdgeTap.ZOOM -> when {
                whole -> return zoomLeftPage(from, at)
                from == NOWHERE && zoomControllerOf(stepNow()).panels.size < 2 -> return zoomLeftPage(stepNow(), at)
            }
            EdgeTap.LEAF_ON -> if (whole) {
                zoomControllerOf(from).reset()
                turningTo[0] = from.toLong()
                turningTo[1] = System.currentTimeMillis()
                turnedFrom[0] = -1
                repeat(3) { turnPage(direction) }
                return
            }
            EdgeTap.TURN -> Unit
        }
        val step = stepNow()
        turnedFrom[0] = -1
        if (panOn(step, direction)) return
        turnPage(direction)
        if (!cardShown()) turnedFrom[0] = if (stepNow() != step) step else NOWHERE
    }

    fun turnsAt(x: Float, y: Float) = MangaViewerState.edgeTurn(edgeTaps, readingMode, x, y) != null

    fun handleTapZone(at: Offset, spot: PageSpot? = null) {
        markActivity()
        takeFocus()
        if (closePanel()) return
        val direction = MangaViewerState.edgeTurn(edgeTaps, readingMode, at.x, at.y)
        if (direction == null) {
            hudVisible = !hudVisible
            readSpot(spot)
        } else {
            tapEdge(direction, at)
        }
    }

    /** A tap beside the bubbles of a strip, at these shares of the window. Magnified, the edges are only places to look at. */
    fun tapStrip(x: Float, y: Float, spot: PageSpot?) {
        val direction = if (stripZoom.isZoomed) null else MangaViewerState.stripTurn(edgeTaps, x, y)
        markActivity()
        takeFocus()
        when {
            closePanel() -> Unit
            direction == null -> {
                hudVisible = !hudVisible
                readSpot(spot)
            }
            else -> {
                hudVisible = false
                turnByKey(direction, windowShare = STRIP_TAP_SHARE)
            }
        }
    }

    /** The bytes of a page as they are in the chapter's file, to save, send or keep as the cover. */
    suspend fun pageFile(pageIndex: Int): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { openedChapter?.source?.readPageBytes(pageIndex) }.getOrNull()
    }

    val around by container.mangaShelfSettings.background.collectAsState()
    val backgroundColor = when {
        eInk -> MaterialTheme.colorScheme.background
        around == MangaBackground.BLACK -> Color.Black
        around == MangaBackground.WHITE -> Color.White
        else -> Color(0xFF101014)
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                // The page over the chapter; Escape closes it below.
                if (showModels && event.key != Key.Escape) return@onPreviewKeyEvent false
                if (event.key == Key.ShiftLeft || event.key == Key.ShiftRight) {
                    shiftHeld = event.type == KeyEventType.KeyDown &&
                        !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed
                    return@onPreviewKeyEvent false
                }
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (lookupFocused && event.key != Key.Escape) return@onPreviewKeyEvent false
                val strip = readingMode == MangaReadingMode.CONTINUOUS_VERTICAL
                when (event.key) {
                    Key.DirectionLeft -> {
                        turnByKey(MangaViewerState.directionForArrowKey(readingMode, MangaArrowKey.LEFT))
                        true
                    }
                    Key.DirectionRight -> {
                        turnByKey(MangaViewerState.directionForArrowKey(readingMode, MangaArrowKey.RIGHT))
                        true
                    }
                    Key.DirectionUp -> {
                        turnByKey(MangaViewerState.directionForArrowKey(readingMode, MangaArrowKey.UP), windowShare = 0.2f)
                        true
                    }
                    Key.DirectionDown -> {
                        turnByKey(MangaViewerState.directionForArrowKey(readingMode, MangaArrowKey.DOWN), windowShare = 0.2f)
                        true
                    }
                    Key.Spacebar -> {
                        turnByKey(
                            if (event.isShiftPressed) PageTurnDirection.PREVIOUS else PageTurnDirection.NEXT,
                        )
                        true
                    }
                    Key.PageDown -> {
                        turnByKey(PageTurnDirection.NEXT)
                        true
                    }
                    Key.PageUp -> {
                        turnByKey(PageTurnDirection.PREVIOUS)
                        true
                    }
                    Key.Escape -> {
                        // On desktop the lookup panel over the page comes first.
                        if (!BackHandlers.back()) handleBackPress()
                        true
                    }
                    Key.Plus, Key.Equals, Key.NumPadAdd -> {
                        markActivity()
                        if (strip) stripZoom.zoomBy(0.5f) else activeZoomController.zoomByDelta(0.5f)
                        true
                    }
                    Key.Minus, Key.NumPadSubtract -> {
                        markActivity()
                        if (strip) stripZoom.zoomBy(-0.5f) else activeZoomController.zoomByDelta(-0.5f)
                        true
                    }
                    Key.Zero, Key.NumPad0 -> {
                        markActivity()
                        if (strip) stripZoom.reset() else activeZoomController.reset()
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
        Box(Modifier.fillMaxSize().onSizeChanged { viewSize = it }.graphicsLayer { translationY = pageShift.value }) {
        when {
            loadingChapter -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (motionEnabled) {
                        MotionSpinner()
                    } else {
                        Text(
                            text = stringResource(Res.string.manga_opening_chapter),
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
                                text = stringResource(openError ?: Res.string.manga_chapter_empty),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Button(onClick = onBack) {
                                Text(stringResource(Res.string.action_back))
                            }
                        }
                    }
                }
            }
            else -> {
                val opened = openedChapter!!
                val fromRight = readingMode != MangaReadingMode.LTR_PAGED
                val findPanels = remember(byPanel, fromRight) { if (byPanel) { page: ImageBitmap -> MangaPanels.find(page, fromRight) } else null }
                val pageLoader = remember(opened, cropMargins, findPanels) {
                    MangaPageLoader(bitmapCache, if (cropMargins) PageMargins::contentOf else null, findPanels) { page -> opened.source.readPageBytes(page)?.let(::decodeImageBitmap) }
                }
                LaunchedEffect(zoomControllers, inSteps) {
                    // By the page: the step is still that of an empty chapter.
                    if (inSteps) zoomControllerOf(currentPageIndex).showPanel(if (fromEnd) LAST_PANEL else 0)
                }
                // Pages beside this one come in on the panel next to it.
                LaunchedEffect(currentStepIndex, inSteps) {
                    if (!inSteps) return@LaunchedEffect
                    val aim = if (System.currentTimeMillis() - jumpingTo[1] < JUMP_MS) jumpingTo[0].toInt() else -1
                    if (currentStepIndex == aim) jumpingTo[0] = -1
                    zoomControllerOf(currentStepIndex + 1).showPanel(0)
                    if (currentStepIndex - 1 != aim) zoomControllerOf(currentStepIndex - 1).showPanel(LAST_PANEL)
                }
                // The next pages are ready before they are turned to.
                LaunchedEffect(pageLoader, visiblePageIndices) {
                    withContext(Dispatchers.IO) { pageLoader.loadAround(visiblePageIndices, pageCount) }
                    if (readingMode != MangaReadingMode.DOUBLE_SPREAD) return@LaunchedEffect
                    val found = wide + (0 until pageCount).filter { page -> pageLoader.loaded(page)?.let { MangaGestureMath.isWidePage(it.width, it.height) } == true }
                    // Pairs change only while no page is on its way.
                    while (System.currentTimeMillis() - turningTo[1] < TURN_MS * 2) delay(TURN_MS.toLong())
                    wide = found
                }
                CompositionLocalProvider(LocalMangaPageColors provides pageColors) {
                key(seriesId, chapterKey, readingMode, coverSingle, wide) {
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
                        }
                        LaunchedEffect(pagerState, motionEnabled) {
                            navigateStepCallback = { target ->
                                scope.launch { pagerState.turnTo(target, motionEnabled) }
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            reverseLayout = isRtl,
                            userScrollEnabled = !activeZoomController.isZoomed && !activeZoomController.onPanel && !drawBoxMode,
                            modifier = Modifier.fillMaxSize().onDoubleTapWhileMoving(pagerState, moving = { pagerState.isScrollInProgress && !drawBoxMode }, onEdgeTap = { x, y -> handleTapZone(Offset(x, y)) }, edges = ::turnsAt, tapOpen = { edgeRhythm.isOpen(System.currentTimeMillis()) }) { at -> zoomMovingPage(pagerState, at) }.onSwipePastEnd(pagerState, Offset(if (isRtl) 1f else -1f, 0f), onBefore = { showStart() }, onPast = { showEnd() }),
                        ) { pageIdx ->
                            val page = rememberPageBitmap(pageLoader, pageIdx)
                            ShowPanels(pageLoader, pageIdx, zoomControllerOf(pageIdx), fromRight, halves = splitWide, wholeFirst = byPanel && wholePageFirst)
                            MangaGestureCanvas(
                                rightPage = MangaRenderedPage(pageIdx, page.bitmap, ocrByPage[pageIdx], page.failed, page.content),
                                controller = zoomControllerOf(pageIdx),
                                showBubbleOutlines = showBubbleOutlines,
                                drawBoxMode = drawBoxMode,
                                selectedBubbleId = tappedBubbleId ?: activeLookup?.bubbleId,
                                selectedCharacters = activeLookup?.word,
                                shiftHeld = shiftHeld,
                                isVerticalPaging = false,
                                invertHorizontalTurn = isRtl,
                                turnsAt = { turnsAt(it.x, it.y) },
                                edgesOverText = edgesOverText,
                                fit = fit,
                                onBubbleTap = { page, bubble, character -> onBubbleTap(page, bubble, character) },
                                onRegionSelected = { page, box -> scanBoxRegion(page, box) },
                                onTapZone = { at, spot -> handleTapZone(at, spot) },
                                onTurnPage = { step -> turnPage(step) },
                                onHoldPage = { heldPage = it },
                            )
                        }
                    }

                    MangaReadingMode.DOUBLE_SPREAD -> {
                        val spreads = remember(pageCount) {
                            MangaGestureMath.buildSpreads(pageCount, coverSingle = coverSingle, wide = wide)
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
                        }
                        LaunchedEffect(pagerState, motionEnabled) {
                            navigateStepCallback = { target ->
                                scope.launch { pagerState.turnTo(target, motionEnabled) }
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            reverseLayout = true,
                            userScrollEnabled = !activeZoomController.isZoomed && !activeZoomController.onPanel && !drawBoxMode,
                            modifier = Modifier.fillMaxSize().onDoubleTapWhileMoving(pagerState, moving = { pagerState.isScrollInProgress && !drawBoxMode }, onEdgeTap = { x, y -> handleTapZone(Offset(x, y)) }, edges = ::turnsAt, tapOpen = { edgeRhythm.isOpen(System.currentTimeMillis()) }) { at -> zoomMovingPage(pagerState, at) }.onSwipePastEnd(pagerState, Offset(1f, 0f), onBefore = { showStart() }, onPast = { showEnd() }),
                        ) { spreadIdx ->
                            val spread = spreads[spreadIdx]
                            val rightImage = rememberPageBitmap(pageLoader, spread.rightPageIndex)
                            val leftImage = spread.leftPageIndex?.let {
                                rememberPageBitmap(pageLoader, it)
                            }
                            MangaGestureCanvas(
                                rightPage = MangaRenderedPage(
                                    pageIndex = spread.rightPageIndex,
                                    bitmap = rightImage.bitmap,
                                    ocr = ocrByPage[spread.rightPageIndex],
                                    failed = rightImage.failed,
                                    content = rightImage.content,
                                ),
                                leftPage = spread.leftPageIndex?.let { lIdx ->
                                    MangaRenderedPage(
                                        pageIndex = lIdx,
                                        bitmap = leftImage?.bitmap,
                                        ocr = ocrByPage[lIdx],
                                        failed = leftImage?.failed == true,
                                        content = leftImage?.content,
                                    )
                                },
                                controller = zoomControllerOf(spreadIdx),
                                showBubbleOutlines = showBubbleOutlines,
                                drawBoxMode = drawBoxMode,
                                selectedBubbleId = tappedBubbleId ?: activeLookup?.bubbleId,
                                selectedCharacters = activeLookup?.word,
                                shiftHeld = shiftHeld,
                                isVerticalPaging = false,
                                invertHorizontalTurn = true,
                                turnsAt = { turnsAt(it.x, it.y) },
                                edgesOverText = edgesOverText,
                                fit = fit,
                                onBubbleTap = { page, bubble, character -> onBubbleTap(page, bubble, character) },
                                onRegionSelected = { page, box -> scanBoxRegion(page, box) },
                                onTapZone = { at, spot -> handleTapZone(at, spot) },
                                onTurnPage = { step -> turnPage(step) },
                                onHoldPage = { heldPage = it },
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
                        }
                        LaunchedEffect(pagerState, motionEnabled) {
                            navigateStepCallback = { target ->
                                scope.launch { pagerState.turnTo(target, motionEnabled) }
                            }
                        }
                        VerticalPager(
                            state = pagerState,
                            userScrollEnabled = !activeZoomController.isZoomed && !activeZoomController.onPanel && !drawBoxMode,
                            modifier = Modifier.fillMaxSize().onDoubleTapWhileMoving(pagerState, moving = { pagerState.isScrollInProgress && !drawBoxMode }) { at -> zoomMovingPage(pagerState, at) }.onSwipePastEnd(pagerState, Offset(0f, -1f), onBefore = { showStart() }, onPast = { showEnd() }),
                        ) { pageIdx ->
                            val page = rememberPageBitmap(pageLoader, pageIdx)
                            ShowPanels(pageLoader, pageIdx, zoomControllerOf(pageIdx), fromRight, halves = splitWide, wholeFirst = byPanel && wholePageFirst)
                            MangaGestureCanvas(
                                rightPage = MangaRenderedPage(pageIdx, page.bitmap, ocrByPage[pageIdx], page.failed, page.content),
                                controller = zoomControllerOf(pageIdx),
                                showBubbleOutlines = showBubbleOutlines,
                                drawBoxMode = drawBoxMode,
                                selectedBubbleId = tappedBubbleId ?: activeLookup?.bubbleId,
                                selectedCharacters = activeLookup?.word,
                                shiftHeld = shiftHeld,
                                isVerticalPaging = true,
                                fit = fit,
                                invertHorizontalTurn = false,
                                onBubbleTap = { page, bubble, character -> onBubbleTap(page, bubble, character) },
                                onRegionSelected = { page, box -> scanBoxRegion(page, box) },
                                onTapZone = { _, spot ->
                                    if (!closePanel()) {
                                        hudVisible = !hudVisible
                                        readSpot(spot)
                                    }
                                },
                                onTurnPage = { step -> turnPage(step) },
                                onHoldPage = { heldPage = it },
                            )
                        }
                    }

                    MangaReadingMode.CONTINUOUS_VERTICAL -> {
                        val listState = rememberLazyListState(
                            // The card after the last page, coming back into the chapter from below.
                            initialFirstVisibleItemIndex = if (fromEnd) pageCount else currentPageIndex.coerceIn(0, pageCount - 1),
                        )
                        // The first page in the window, or the last one once its end is in view: a short
                        // last page never gets to the top, and the chapter would stay unfinished.
                        val shownPage by remember {
                            derivedStateOf {
                                val layout = listState.layoutInfo
                                val last = layout.visibleItemsInfo.firstOrNull { it.index == pageCount - 1 }
                                val lastEndsInView = last != null && last.offset + last.size <= layout.viewportEndOffset
                                if (lastEndsInView) pageCount - 1 else listState.firstVisibleItemIndex.coerceIn(0, pageCount - 1)
                            }
                        }
                        val pagesInView by remember {
                            derivedStateOf {
                                listState.layoutInfo.visibleItemsInfo.map { it.index }.filter { it < pageCount }
                            }
                        }
                        LaunchedEffect(shownPage) {
                            currentStepIndex = shownPage
                            currentPageIndex = shownPage
                        }
                        LaunchedEffect(pagesInView) { continuousPages = pagesInView }
                        LaunchedEffect(listState, motionEnabled) {
                            scrollByWindow = { share ->
                                if (share > 0f && !listState.canScrollForward) goOn() else if (share < 0f && !listState.canScrollBackward) goBack() else scope.launch {
                                    val distance = listState.layoutInfo.viewportSize.height * share
                                    if (motionEnabled) listState.animateScrollBy(distance) else listState.scrollBy(distance)
                                }
                            }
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
                        // Pages grow when their pictures come, and pushed the end out of sight: there again once the last one is loaded.
                        LaunchedEffect(listState) {
                            if (!fromEnd) return@LaunchedEffect
                            withContext(Dispatchers.IO) { pageLoader.load(pageCount - 1) }
                            repeat(2) { withFrameNanos { } }
                            if (!listState.isScrollInProgress) listState.scrollToItem(pageCount)
                        }
                        // The panel beside the pages makes them smaller: the bubble looked up must not slide away.
                        val lookedUpBeside = activeLookup?.request?.takeIf { beside }
                        LaunchedEffect(lookedUpBeside?.pageIndex, lookedUpBeside?.bubbleBox) {
                            val request = lookedUpBeside ?: return@LaunchedEffect
                            repeat(2) { withFrameNanos { } }
                            val band = stripZoom.bandInWindow(request.pageIndex, request.bubbleBox.y, request.bubbleBox.bottom)
                            val height = viewSize.height.toFloat()
                            if (band == null) listState.scrollToItem(request.pageIndex)
                            val (top, bottom) = band ?: stripZoom.bandInWindow(request.pageIndex, request.bubbleBox.y, request.bubbleBox.bottom) ?: return@LaunchedEffect
                            if (top < 0f || bottom > height) listState.scrollBy((top + bottom - height) / 2 / stripZoom.view.scale)
                        }
                        SideEffect { stripZoom.contentOf = pageLoader::content }
                        val swipedOn = Modifier.onSwipePastEnd(listState, Offset(0f, -1f), distance = SCROLL_ON, onBefore = { goBack() }, onPast = { goOn() })
                        val latestTapStrip by rememberUpdatedState { at: Offset -> tapStrip(at.x / viewSize.width.coerceAtLeast(1), at.y / viewSize.height.coerceAtLeast(1), null) }
                        val latestTurnsBeside by rememberUpdatedState { at: Offset ->
                            !stripZoom.isZoomed && activeLookup == null &&
                                MangaViewerState.stripTurn(edgeTaps, at.x / viewSize.width.coerceAtLeast(1), at.y / viewSize.height.coerceAtLeast(1)) != null
                        }
                        val latestMotion by rememberUpdatedState(motionEnabled)
                        // Beside and between the pages: they take the taps on themselves first.
                        val besidePages = if (drawBoxMode) Modifier else Modifier.pointerInput(stripZoom) {
                            var turned = false
                            detectTapGestures(
                                onPress = { at ->
                                    val pressed = System.nanoTime()
                                    turned = latestTurnsBeside(at)
                                    if (turned && tryAwaitRelease() && (System.nanoTime() - pressed) / 1_000_000 < viewConfiguration.longPressTimeoutMillis) latestTapStrip(at)
                                },
                                onDoubleTap = { if (!turned) stripZoom.doubleTap(it, scope, latestMotion) },
                                onTap = { if (!turned) latestTapStrip(it) },
                            )
                        }
                        ZoomableStrip(stripZoom, listState, enabled = !drawBoxMode, modifier = Modifier.fillMaxSize().then(besidePages).then(swipedOn), edges = { x, y -> !stripZoom.isZoomed && MangaViewerState.stripTurn(edgeTaps, x, y) != null }, onEdgeTap = { x, y -> tapStrip(x, y, null) }) { stripModifier ->
                        LazyColumn(
                            state = listState,
                            userScrollEnabled = !drawBoxMode,
                            verticalArrangement = Arrangement.spacedBy(if (stripGaps) 12.dp else 0.dp),
                            modifier = stripModifier,
                        ) {
                            items(count = pageCount, key = { it }) { pageIdx ->
                                val page = rememberPageBitmap(pageLoader, pageIdx)
                                ContinuousVerticalPageItem(
                                    pageIndex = pageIdx,
                                    bitmap = page.bitmap,
                                    failed = page.failed,
                                    ocr = ocrByPage[pageIdx],
                                    showBubbleOutlines = showBubbleOutlines,
                                    drawBoxMode = drawBoxMode,
                                    selectedBubbleId = tappedBubbleId ?: activeLookup?.bubbleId,
                                    selectedCharacters = activeLookup?.word,
                                    shiftHeld = shiftHeld,
                                    eInk = eInk,
                                    motionEnabled = motionEnabled,
                                    onBubbleTap = { page, bubble, character -> onBubbleTap(page, bubble, character) },
                                    onRegionSelected = { page, box -> scanBoxRegion(page, box) },
                                    onDoubleTap = { at, width -> stripZoom.doubleTap(stripZoom.inWindow(pageIdx, at, width), scope, motionEnabled) },
                                    onHoldPage = { heldPage = it },
                                    content = page.content,
                                    edgesOverText = edgesOverText,
                                    room = stripRoom.share,
                                    onTap = { at, width, onPage ->
                                        val spot = stripZoom.inWindow(pageIdx, at, width)
                                        tapStrip(spot.x / viewSize.width.coerceAtLeast(1), spot.y / viewSize.height.coerceAtLeast(1), onPage)
                                    },
                                    turnsAt = { at, width ->
                                        val spot = stripZoom.inWindow(pageIdx, at, width)
                                        !stripZoom.isZoomed && activeLookup == null &&
                                            MangaViewerState.stripTurn(edgeTaps, spot.x / viewSize.width.coerceAtLeast(1), spot.y / viewSize.height.coerceAtLeast(1)) != null
                                    },
                                )
                            }
                            item(key = "continuous-end-card") {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                                        // Room below for the page bar, so the card's last button is never behind it.
                                        .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                                ) {
                                    ChapterEndCard(
                                        endState = chapterEndState,
                                        fromMihon = fromMihon,
                                        eInk = eInk,
                                        onNextChapter = { goOn() },
                                        onOpenMihon = { actions.openMihonApp() },
                                        onBackToSeries = onOpenSeries,
                                        turnOn = Res.string.manga_scroll_on,
                                    )
                                }
                            }
                        }
                        }
                    }
                }
                }
                }
            }
        }
        }

        val topBarInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        val bottomBarInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)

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
                    // Clear of the clock and the camera; only the bar's background reaches the edge.
                    modifier = Modifier
                        .windowInsetsPadding(topBarInsets)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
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

                    if (chapter != null) {
                        IconButton(
                            onClick = {
                                haptics.perform(Haptic.Confirm)
                                // Writes the whole library file.
                                container.applicationScope.launch(Dispatchers.IO) { store.setBookmarked(seriesId, listOf(chapterKey), !chapter.bookmarked) }
                            },
                        ) {
                            Icon(
                                painterResource(if (chapter.bookmarked) Res.drawable.ic_bookmark else Res.drawable.ic_bookmark_add),
                                contentDescription = stringResource(if (chapter.bookmarked) Res.string.manga_bookmark_remove else Res.string.manga_bookmark),
                                tint = if (chapter.bookmarked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                    }
                    IconButton(onClick = { showChapters = true }) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(Res.string.manga_chapters))
                    }
                    IconButton(onClick = { showDisplay = true }) {
                        Icon(painterResource(Res.drawable.ic_tune), contentDescription = stringResource(Res.string.manga_display))
                    }

                    // Direction, frames and drawing a box, each by its name: as bare icons nobody knew them.
                    Box {
                        IconButton(onClick = { showModeMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.action_more_options))
                        }
                        DropdownMenu(
                            expanded = showModeMenu,
                            onDismissRequest = { showModeMenu = false },
                            shape = RoundedCornerShape(24.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.manga_find)) },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                enabled = pageCount > 0,
                                onClick = {
                                    showModeMenu = false
                                    showFind = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.manga_draw_box)) },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                trailingIcon = if (drawBoxMode) ({ MenuCheck() }) else null,
                                modifier = Modifier.semantics { selected = drawBoxMode },
                                onClick = {
                                    showModeMenu = false
                                    drawBoxMode = !drawBoxMode
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.manga_bubble_frames)) },
                                leadingIcon = {
                                    Icon(
                                        painterResource(if (showBubbleOutlines) Res.drawable.ic_bubble else Res.drawable.ic_bubble_outline),
                                        contentDescription = null,
                                    )
                                },
                                trailingIcon = if (showBubbleOutlines) ({ MenuCheck() }) else null,
                                modifier = Modifier.semantics { selected = showBubbleOutlines },
                                onClick = {
                                    showModeMenu = false
                                    showBubbleOutlines = !showBubbleOutlines
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.settings_ambience)) },
                                leadingIcon = { Icon(painterResource(Res.drawable.ic_ambience), contentDescription = null) },
                                onClick = {
                                    showModeMenu = false
                                    choosingAmbience = true
                                },
                            )
                            HorizontalDivider()
                            Text(
                                stringResource(Res.string.manga_reading_direction),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                            for (mode in MangaReadingMode.entries) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(MangaViewerState.readingModeLabel(mode))) },
                                    trailingIcon = if (chosenMode == mode) ({ MenuCheck() }) else null,
                                    modifier = Modifier.semantics { selected = chosenMode == mode },
                                    onClick = {
                                        showModeMenu = false
                                        // Writes the whole library file.
                                        container.applicationScope.launch(Dispatchers.IO) { store.setReadingMode(seriesId, mode) }
                                    },
                                )
                            }
                            NewSeriesModeItem(chosenMode) { showModeMenu = false }
                            // Two pages side by side or a strip have no panel to stay on.
                            if (chosenMode != MangaReadingMode.DOUBLE_SPREAD && chosenMode != MangaReadingMode.CONTINUOUS_VERTICAL) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(Res.string.manga_panels)) },
                                    trailingIcon = if (panelByPanel) ({ MenuCheck() }) else null,
                                    modifier = Modifier.semantics { selected = panelByPanel },
                                    onClick = {
                                        showModeMenu = false
                                        container.applicationScope.launch(Dispatchers.IO) {
                                            store.setOwnLook(seriesId, series?.rotation, series?.cropMargins, (!panelByPanel).takeIf { it != panelsForAll })
                                        }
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
                .windowInsetsPadding(topBarInsets)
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
                            text = stringResource(Res.string.manga_draw_box_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        IconButton(
                            onClick = { drawBoxMode = false },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(Res.string.manga_draw_box_exit),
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
                val download by container.mangaOcrModelDownload.state.collectAsState()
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
                            text = when {
                                download.running ->
                                    stringResource(Res.string.manga_models_downloading, (download.fraction * 100).roundToInt())
                                else -> download.error?.let { stringResource(it.messageRes()) }
                                    ?: stringResource(Res.string.manga_models_hint, bytesToMbInt(MangaOcrModelCatalog.TOTAL_SIZE_BYTES))
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!download.running) {
                            TextButton(onClick = container.mangaOcrModelDownload::start) { Text(stringResource(Res.string.manga_models_get)) }
                        }
                        IconButton(
                            onClick = container.mangaShelfSettings::dismissRecognitionOffer,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(Res.string.action_dismiss),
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
                            text = stringResource(msg),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            // Leaves room for the button on a narrow screen.
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        // Drawn letters are read once their place is known.
                        if (msg == Res.string.manga_region_empty) TextButton(
                            onClick = {
                                statusBanner = null
                                drawBoxMode = true
                                hudVisible = false
                            },
                        ) { Text(stringResource(Res.string.manga_draw_box_short)) }
                        IconButton(
                            onClick = { statusBanner = null },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(Res.string.action_dismiss),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // The button to read what is on screen: there while the page is zoomed or moved, then out of the picture's way.
        var scanOffered by remember(activeZoomController) { mutableStateOf(true) }
        LaunchedEffect(activeZoomController) {
            snapshotFlow { activeZoomController.scale to activeZoomController.panOffset }.collectLatest {
                scanOffered = true
                delay(SCAN_OFFER_MS)
                scanOffered = false
            }
        }
        val scanAlpha by animateFloatAsState(
            if (scanOffered || scanningRegion || hudVisible) 1f else 0f,
            if (motionEnabled) motionEffects() else snap(),
            label = "scan button",
        )
        if (scanAlpha > 0f && readingMode != MangaReadingMode.CONTINUOUS_VERTICAL && activeZoomController.showsPart && !activeZoomController.onPanel && activeLookup == null && !showEndOverlay) {
            FilledTonalButton(
                onClick = {
                    val (page, box) = activeZoomController.currentVisiblePart()
                    scanBoxRegion(page, box)
                },
                enabled = !scanningRegion,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(bottomBarInsets)
                    .padding(bottom = if (hudVisible) 104.dp else 24.dp)
                    .graphicsLayer { alpha = scanAlpha },
            ) {
                if (scanningRegion && motionEnabled) {
                    MotionSpinner(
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
                Text(stringResource(if (scanningRegion) Res.string.manga_scan_visible_running else Res.string.manga_scan_visible))
            }
        }

        // Bottom HUD scrubber bar
        if (hudVisible && pageCount > 0 && activeLookup == null && !showEndOverlay && !showStartCard) {
            val stepTotal = MangaViewerState.stepCount(readingMode, pageCount, coverSingle = coverSingle, wide = wide)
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
                        .windowInsetsPadding(bottomBarInsets)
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
                                            openChapter(chapterEndState.chapter.canonicalChapterKey)
                                        ChapterEndState.NoMoreDownloadedChapters -> showEnd()
                                    }
                                } else if (previousChapter != null) {
                                    openChapter(previousChapter.canonicalChapterKey)
                                }
                            },
                            enabled = if (isRtlSlider) true else previousChapter != null,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_skip_previous),
                                contentDescription = stringResource(if (isRtlSlider) Res.string.manga_next_chapter else Res.string.manga_previous_chapter),
                            )
                        }

                        if (stepTotal > 1) {
                            val maxStep = (stepTotal - 1).toFloat()
                            // Mirrored as a whole, so it fills from the right as the pages do.
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (isRtlSlider) LayoutDirection.Rtl else LayoutDirection.Ltr,
                            ) {
                                // While sliding, the thumb follows the finger instead of the pages still turning.
                                var slid by remember(stepTotal) { mutableStateOf<Int?>(null) }
                                var sliding by remember(stepTotal) { mutableStateOf(false) }
                                LaunchedEffect(sliding, slid, currentStepIndex) {
                                    if (!sliding && slid != null) {
                                        if (slid != currentStepIndex) delay(SLIDER_SETTLE_MS)
                                        slid = null
                                    }
                                }
                                PlainSlider(
                                    value = (slid ?: currentStepIndex).coerceIn(0, stepTotal - 1).toFloat(),
                                    onValueChange = { raw ->
                                        markActivity()
                                        slidAt = System.currentTimeMillis()
                                        val step = raw.roundToInt().coerceIn(0, stepTotal - 1)
                                        sliding = true
                                        if (step != (slid ?: currentStepIndex)) {
                                            haptics.perform(Haptic.Tick)
                                            startAtFirstPanel(step)
                                            navigateStepCallback(step)
                                        }
                                        slid = step
                                    },
                                    onValueChangeFinished = {
                                        sliding = false
                                        slidAt = System.currentTimeMillis()
                                    },
                                    valueRange = 0f..maxStep,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }

                        IconButton(
                            onClick = {
                                if (isRtlSlider) {
                                    if (previousChapter != null) {
                                        openChapter(previousChapter.canonicalChapterKey)
                                    }
                                } else {
                                    when (chapterEndState) {
                                        is ChapterEndState.NextChapterAvailable ->
                                            openChapter(chapterEndState.chapter.canonicalChapterKey)
                                        ChapterEndState.NoMoreDownloadedChapters -> showEnd()
                                    }
                                }
                            },
                            enabled = if (isRtlSlider) previousChapter != null else true,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_skip_next),
                                contentDescription = stringResource(if (isRtlSlider) Res.string.manga_previous_chapter else Res.string.manga_next_chapter),
                            )
                        }
                    }

                    // The page's text only where it is not as it should be: one that is ready says so by being tappable.
                    val textState = when {
                        ocrByPage[currentPageIndex] != null -> null
                        currentPageIndex in failedPages -> stringResource(Res.string.manga_page_ocr_failed)
                        mangaOcrInstalled -> stringResource(Res.string.manga_detecting_text)
                        else -> stringResource(Res.string.manga_no_text_recognition)
                    }
                    val pageLabel = if (pagesTogether.size > 1) {
                        stringResource(Res.string.manga_pages_of, MangaViewerState.pageNumbers(pagesTogether), pageCount)
                    } else {
                        stringResource(Res.string.manga_page_of, currentPageIndex + 1, pageCount)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // What Mihon's readers switch most often, one tap away; for this manga alone, as in the display sheet.
                        fun setLook(rotation: MangaRotation, crop: Boolean) {
                            markActivity()
                            container.applicationScope.launch(Dispatchers.IO) {
                                store.setOwnLook(seriesId, rotation.takeIf { it != rotationOfAll }, crop.takeIf { it != cropAll }, series?.panelByPanel)
                            }
                        }
                        IconToggleButton(checked = cropMargins, onCheckedChange = { setLook(rotation, it) }, modifier = Modifier.size(40.dp)) {
                            Icon(painterResource(Res.drawable.ic_crop), contentDescription = stringResource(Res.string.manga_crop_margins), modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = listOfNotNull(
                                pageLabel,
                                MangaViewerState.minutesLeft(container.mangaShelfSettings.millisPerPage, pagesTogether.maxOrNull() ?: currentPageIndex, pageCount)
                                    ?.let { stringResource(Res.string.manga_minutes_left, it) },
                                textState,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        if (actions.isDesktop) Spacer(Modifier.width(40.dp)) else RotationButton(rotation) { setLook(it, cropMargins) }
                    }
                }
            }
        }

        if (pageNumber && !hudVisible && pageCount > 0 && activeLookup == null && !showEndOverlay && !showStartCard) {
            Text(
                text = "${MangaViewerState.pageNumbers(pagesTogether)} / $pageCount",
                style = MaterialTheme.typography.labelSmall,
                color = if (eInk) MaterialTheme.colorScheme.onBackground else Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(bottomBarInsets)
                    .padding(bottom = 4.dp)
                    // Readable on a white page as on the black around it.
                    .background(if (eInk) MaterialTheme.colorScheme.background else Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }

        // End-of-chapter overlay card
        if (showEndOverlay) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (eInk) 0.25f else 0.55f))
                    // Turning on, by a swipe or the edge that turns, leads into the next chapter; back closes the card.
                    .onPageTurnGesture(readingMode, edgeTaps) { direction -> if (direction == null) showEndOverlay = false else turnPage(direction) }
                    .padding(24.dp),
            ) {
                ChapterEndCard(
                    endState = chapterEndState,
                    fromMihon = fromMihon,
                    eInk = eInk,
                    onNextChapter = { next ->
                        showEndOverlay = false
                        openChapter(next.canonicalChapterKey)
                    },
                    onOpenMihon = { actions.openMihonApp() },
                    onBackToSeries = onOpenSeries,
                    onStay = { showEndOverlay = false },
                )
            }
        }
        if (showStartCard && previousChapter != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                    // Nothing behind it is reached; a turn on or back is one here, too.
                    .onPageTurnGesture(readingMode, edgeTaps) { direction -> if (direction == null) showStartCard = false else turnPage(direction) }
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(24.dp),
            ) {
                ChapterStartCard(previousChapter, eInk, onPrevious = { goBack() }, onStay = { showStartCard = false })
            }
        }

        // Compact bubble lookup bottom sheet
        if (!beside) {
            activeLookup?.let { current ->
                MangaBubbleSheet(
                    request = current.request,
                    engine = current.engine,
                    onRequestUpdated = { request, engine -> updateLookup(current, request, engine) },
                    onClose = { activeLookup = null },
                    lookupSlot = lookupSlot,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { panelHeight = it.height }
                        .onFocusChanged { lookupFocused = it.hasFocus },
                )
            }
        }
        }

        // Expanded docked lookup side-pane reflowing the manga canvas cleanly side-by-side
        if (beside) {
            activeLookup?.let { current ->
                CompositionLocalProvider(LocalLayoutMode provides LayoutMode.Expanded) {
                MangaBubbleSheet(
                    request = current.request,
                    engine = current.engine,
                    onRequestUpdated = { request, engine -> updateLookup(current, request, engine) },
                    onClose = { activeLookup = null },
                    lookupSlot = lookupSlot,
                    modifier = Modifier
                        .widthIn(max = with(LocalDensity.current) { window.width.toDp() } * 0.55f)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                        .onFocusChanged { lookupFocused = it.hasFocus },
                )
                }
            }
        }
    }

    if (showDisplay) {
        MangaDisplaySheet(series = series, volumeKeys = (ownVolumeKeys ?: volumeKeys).takeUnless { actions.isDesktop }, onDismiss = { showDisplay = false })
    }
    if (showFind) {
        MangaTextSearchSheet(
            pages = {
                val fromFile = openedChapter?.mokuroPages.orEmpty()
                (container.mangaOcrCache.pages(seriesId, chapterKey).filter { it.pageIndex !in fromFile } + fromFile.values).sortedBy { it.pageIndex }
            },
            pageCount = pageCount,
            onOpen = { page ->
                showFind = false
                startAtFirstPanel(page)
                navigateStepCallback(MangaViewerState.stepIndexForPage(readingMode, page, pageCount, coverSingle, wide))
            },
            onDismiss = { showFind = false },
        )
    }
    if (showChapters) {
        MangaChapterPicker(
            chapters = allChapters.filter { it.isDownloaded },
            current = chapterKey,
            onOpen = { key ->
                showChapters = false
                if (key != chapterKey) openChapter(key)
            },
            onDismiss = { showChapters = false },
        )
    }
    heldPage?.let { spot ->
        val page = spot.pageIndex
        MangaPageMenu(
            pageNumber = page + 1,
            seriesId = seriesId,
            name = "$seriesTitle $chapterTitle ${page + 1}",
            bytes = { pageFile(page) },
            onRead = { readSpot(spot, asked = true) }.takeIf { spot.isOnPage },
            onDismiss = { heldPage = null },
        )
    }

    if (showModels) {
        OcrModelsSettingsScreen(
            onBack = {
                showModels = false
                focusRequester.requestFocus()
            },
        )
    }
}

/**
 * Calls [onPast] when the last page is swiped on towards the next one, which [forward] points to, and [onBefore] when
 * the first one is swiped back. Taps and keys already know when there is no further page; the pages themselves just stop.
 */
@Composable
private fun Modifier.onSwipePastEnd(pages: ScrollableState, forward: Offset, distance: Dp = SWIPE_ON, onBefore: () -> Unit, onPast: () -> Unit): Modifier {
    val latestBefore by rememberUpdatedState(onBefore)
    val latestPast by rememberUpdatedState(onPast)
    val haptics = rememberHaptics()
    val threshold = with(LocalDensity.current) { distance.toPx() }
    val connection = remember(pages, forward, threshold) {
        object : NestedScrollConnection {
            private var past = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val onwards = available.x * forward.x + available.y * forward.y
                val stopped = (onwards > 0f && !pages.canScrollForward) || (onwards < 0f && !pages.canScrollBackward)
                past = if (source == NestedScrollSource.UserInput && stopped) past + onwards else 0f
                if (abs(past) >= threshold) {
                    haptics.perform(Haptic.ThresholdOn)
                    if (past > 0f) latestPast() else latestBefore()
                    past = 0f
                }
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}

/** Tells what a swipe or a tap means for the pages: which way to turn, or null for a tap elsewhere. */
private fun Modifier.onPageTurnGesture(mode: MangaReadingMode, edgeTaps: MangaEdgeTaps, action: (PageTurnDirection?) -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(action)
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    val vertical = MangaViewerState.isVertical(mode)
    val rtl = MangaViewerState.isRtlHorizontal(mode)
    pointerInput(mode, edgeTaps) {
        detectTapGestures { at -> latest(MangaViewerState.edgeTurn(edgeTaps, mode, at.x / size.width.coerceAtLeast(1), at.y / size.height.coerceAtLeast(1))) }
    }.pointerInput(mode) {
        var moved = Offset.Zero
        detectDragGestures(
            onDragStart = { moved = Offset.Zero },
            onDragEnd = {
                val onwards = if (vertical) -moved.y else if (rtl) moved.x else -moved.x
                if (onwards >= threshold) latest(PageTurnDirection.NEXT) else if (onwards <= -threshold) latest(PageTurnDirection.PREVIOUS)
            },
        ) { change, amount ->
            change.consume()
            moved += amount
        }
    }
}

/** In place of a page turned from: the tap found none on that side. */
private const val NOWHERE = -2

/** How long a jump may take until its page is there. */
private const val JUMP_MS = 1_000L

/** How much of the window a tap on a strip's edge scrolls: the last lines stay in sight. */
private const val STRIP_TAP_SHARE = 0.8f

/** The picture of a page: not there while it loads, and never when the file is damaged or gone ([failed]). */
private class PageBitmap(val bitmap: ImageBitmap?, val failed: Boolean = false, val content: MangaBox? = null)

@Composable
private fun rememberPageBitmap(loader: MangaPageLoader, pageIndex: Int): PageBitmap {
    var shown by remember(pageIndex) { mutableStateOf(PageBitmap(loader.loaded(pageIndex), content = loader.content(pageIndex))) }
    // Another loader (page margins cut or not): what was shown stays until the page is ready again.
    LaunchedEffect(loader, pageIndex) {
        val bitmap = loader.loaded(pageIndex) ?: withContext(Dispatchers.IO) { loader.load(pageIndex) }
        val content = loader.content(pageIndex)
        if (bitmap == null || bitmap !== shown.bitmap || content != shown.content) shown = PageBitmap(bitmap, failed = bitmap == null, content = content)
    }
    return shown
}

/** Hands the page's panels to its [controller] once they are found. */
@Composable
private fun ShowPanels(loader: MangaPageLoader, pageIndex: Int, controller: MangaZoomController, rightToLeft: Boolean, halves: Boolean, wholeFirst: Boolean) {
    val window = LocalWindowInfo.current.containerSize
    val viewAspect = window.width.toFloat() / window.height.coerceAtLeast(1)
    LaunchedEffect(loader, pageIndex, controller, viewAspect, halves, wholeFirst) {
        val panels = loader.foundPanels(pageIndex) ?: withContext(Dispatchers.IO) { loader.panels(pageIndex) }
        val page = loader.loaded(pageIndex) ?: if (halves) withContext(Dispatchers.IO) { loader.load(pageIndex) } else null
        val steps = when {
            page == null -> panels
            halves && panels.size < 2 && MangaGestureMath.isWidePage(page.width, page.height) -> MangaGestureMath.halves(rightToLeft)
            else -> MangaGestureMath.panelSteps(panels, page.width.toFloat() / page.height, viewAspect, rightToLeft)
        }
        controller.panels = if (wholeFirst) MangaGestureMath.wholeFirst(steps) else steps
    }
}

/** The tick of what is on or chosen in the menu. */
@Composable
private fun MenuCheck() {
    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
}

/** How far a swipe goes past the end to be meant. In a strip further: there a swipe is also how the end is reached. */
internal val SWIPE_ON = 48.dp
private val SCROLL_ON = 96.dp

/** How the screen turns with this manga, from a small menu. */
@Composable
private fun RotationButton(chosen: MangaRotation, onChoose: (MangaRotation) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
            Icon(
                painterResource(Res.drawable.ic_rotation),
                contentDescription = stringResource(Res.string.manga_display_rotation),
                tint = if (chosen == MangaRotation.AUTO) LocalContentColor.current else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (rotation in MangaRotation.entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(rotationName(rotation))) },
                    leadingIcon = { Box(Modifier.size(24.dp)) { if (rotation == chosen) Icon(Icons.Filled.Check, contentDescription = null) } },
                    onClick = {
                        open = false
                        onChoose(rotation)
                    },
                )
            }
        }
    }
}

/** How long the button to read what is on screen stays after the page was last zoomed or moved. */
private const val SCAN_OFFER_MS = 2_500L

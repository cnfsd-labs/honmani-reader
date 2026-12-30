/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaPageFit
import app.honmani.reader.data.manga.MangaPageLook
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.bubbleAt
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.manga_loading_page
import app.honmani.reader.sharedui.resources.manga_page_unreadable
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Reports a dragged box from the exact point pressed to the pointer. The usual drag detector starts
 * only after the touch slop, which cut that much off the box at its start and its end. [onEnd]
 * gets no end point if the drag was given up (a second finger, or another gesture took it).
 */
internal suspend fun PointerInputScope.detectBoxDrag(
    onChange: (start: Offset, end: Offset) -> Unit,
    onEnd: (start: Offset, end: Offset?) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    onChange(down.position, down.position)
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null || change.isConsumed || event.changes.count { it.pressed } > 1) {
            onEnd(down.position, null)
            break
        }
        change.consume()
        if (!change.pressed) {
            onEnd(down.position, change.position)
            break
        }
        onChange(down.position, change.position)
    }
}

/**
 * Two quick taps of which the first came while the pages were still [moving].
 * The pager takes such a touch to stop the pages, so the page below never hears of it, and
 * zooming in right after turning a page did nothing.
 */
internal fun Modifier.onDoubleTapWhileMoving(
    key: Any,
    moving: () -> Boolean,
    /** Takes the first tap at once, if it is on an edge that turns the page: turning on must not wait for the pages. */
    onEdgeTap: (normalizedX: Float, normalizedY: Float) -> Unit = { _, _ -> },
    edges: (normalizedX: Float, normalizedY: Float) -> Boolean = { _, _ -> false },
    /** Whether the last tap on an edge may still become a double one: the next is taken here, whatever lies below it by then. */
    tapOpen: () -> Boolean = { false },
    onDoubleTap: (at: Offset) -> Unit,
): Modifier = composed {
    val latestTapOpen by rememberUpdatedState(tapOpen)
    val latestEdgeTap by rememberUpdatedState(onEdgeTap)
    val latestEdges by rememberUpdatedState(edges)
    val latest by rememberUpdatedState(onDoubleTap)
    val latestMoving by rememberUpdatedState(moving)
    pointerInput(key) {
        // Before the pager and the pages see them.
        val pass = PointerEventPass.Initial
        suspend fun AwaitPointerEventScope.tapEnds(down: PointerInputChange): PointerInputChange? {
            while (true) {
                val event = awaitPointerEvent(pass)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return null
                if (event.changes.size > 1 || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) return null
                if (!change.pressed) return change
            }
        }
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = pass)
            val x = first.position.x / size.width.coerceAtLeast(1)
            val y = first.position.y / size.height.coerceAtLeast(1)
            if (!latestMoving()) {
                if (!latestTapOpen() || !latestEdges(x, y)) return@awaitEachGesture
                first.consume()
            }
            val timing = viewConfiguration
            withTimeoutOrNull(timing.longPressTimeoutMillis) { tapEnds(first) } ?: return@awaitEachGesture
            if (latestEdges(x, y)) {
                latestEdgeTap(x, y)
                return@awaitEachGesture
            }
            val second = withTimeoutOrNull(timing.doubleTapTimeoutMillis) { awaitFirstDown(requireUnconsumed = false, pass = pass) }
                ?: return@awaitEachGesture
            second.consume()
            val up = withTimeoutOrNull(timing.longPressTimeoutMillis) { tapEnds(second) } ?: return@awaitEachGesture
            up.consume()
            latest(up.position)
        }
    }
}

/** Rendered bitmap + optional OCR overlay data for a single page inside [MangaGestureCanvas]. */
internal data class MangaRenderedPage(
    val pageIndex: Int,
    val bitmap: ImageBitmap?,
    val ocr: MangaPageOcr?,
    /** The picture could not be read, so waiting for it is pointless. */
    val failed: Boolean = false,
    /** The part to show, without the page's empty edges; null for the whole page. */
    val content: MangaBox? = null,
) {
    /** The size of what is shown of [bitmap]. */
    fun shownSize(bitmap: ImageBitmap) = Size(bitmap.width * (content?.width ?: 1f), bitmap.height * (content?.height ?: 1f))
}

/**
 * Shared zoom/pan state controller exposed to [MangaViewerScreen] so keyboard shortcuts (`+`/`-`/`0`)
 * and the floating "Scan visible area" action stay in sync with the active page canvas.
 */
/** How long the page takes to a double tap's zoom or to the next panel. */
private const val PANEL_MS = 160

/** The last panel, however many there are. */
internal const val LAST_PANEL = Int.MAX_VALUE

internal class MangaZoomController {
    var scale by mutableFloatStateOf(MangaGestureMath.MIN_SCALE)
        private set
    var panOffset by mutableStateOf(Offset.Zero)
        private set
    var containerSize by mutableStateOf(Size.Zero)
        internal set
    var contentBaseSize by mutableStateOf(Size.Zero)
        internal set
    var primaryPageIndex by mutableIntStateOf(0)
        internal set
    var primaryBaseRect by mutableStateOf(Rect.Zero)
        internal set

    /** Where each page shown lies: two of them side by side. */
    var pageRects by mutableStateOf<Map<Int, Rect>>(emptyMap())
        internal set

    /** What a double tap at a point of the canvas does, for one that began while the pages were moving. */
    var doubleTap: ((Offset) -> Unit)? = null
        internal set

    /** Moves a page larger than the window on; false when it has nothing more to show that way. */
    var panOn: ((forward: Boolean) -> Boolean)? = null
        internal set

    /** How the page comes in, and what zooming out goes back to: whole, or filling the width or height. */
    var rest by mutableStateOf(ZoomTarget(MangaGestureMath.MIN_SCALE, Offset.Zero))
        private set

    fun changeRest(target: ZoomTarget) {
        if (target == rest) return
        val rests = !isMagnified && !onPanel
        rest = target
        if (rests) {
            scale = target.scale
            panOffset = target.panOffset
        }
    }

    /** Larger than it came in. */
    val isMagnified: Boolean by derivedStateOf { scale > rest.scale * MangaGestureMath.ZOOMED_THRESHOLD }

    // Derived, so the screen around the page is drawn again when these change, not at every step of a pinch.
    val isZoomed: Boolean by derivedStateOf { scale > MangaGestureMath.ZOOMED_THRESHOLD }

    /** Zoomed in far enough to offer "Scan visible area". */
    val showsPart: Boolean by derivedStateOf { scale > rest.scale * 1.25f }

    fun updateTransform(newScale: Float, newPan: Offset) {
        val clampedScale = newScale.coerceIn(MangaGestureMath.MIN_SCALE, MangaGestureMath.MAX_SCALE)
        scale = clampedScale
        panOffset = if (clampedScale <= MangaGestureMath.ZOOMED_THRESHOLD) {
            Offset.Zero
        } else {
            MangaGestureMath.clampOffsetForContent(
                offset = newPan,
                scale = clampedScale,
                containerSize = containerSize,
                contentBaseSize = contentBaseSize,
            )
        }
    }

    fun zoomByDelta(delta: Float) {
        val target = (scale + delta).coerceIn(MangaGestureMath.MIN_SCALE, MangaGestureMath.MAX_SCALE)
        updateTransform(target, if (target <= MangaGestureMath.ZOOMED_THRESHOLD) Offset.Zero else panOffset)
    }

    fun zoomByFactor(factor: Float) {
        val target = (scale * factor).coerceIn(MangaGestureMath.MIN_SCALE, MangaGestureMath.MAX_SCALE)
        updateTransform(target, if (target <= MangaGestureMath.ZOOMED_THRESHOLD) Offset.Zero else panOffset)
    }

    fun reset() {
        scale = rest.scale
        panOffset = rest.panOffset
        showsPanel = false
    }

    /** The page's panels while it is read panel by panel; empty otherwise. */
    var panels by mutableStateOf<List<MangaBox>>(emptyList())

    /** The panel to show; [LAST_PANEL] for a page come back to. */
    var panel by mutableIntStateOf(0)
        private set

    /** Not after a double tap or a pinch: then the page is moved freely until the next one. */
    private var showsPanel by mutableStateOf(true)

    /** On one of several panels: a swipe or a tap goes to the next one. */
    val onPanel: Boolean by derivedStateOf { showsPanel && panels.size > 1 }

    val shownPanel: MangaBox? by derivedStateOf { if (onPanel) panels[panel.coerceIn(panels.indices)] else null }

    fun showPanel(index: Int) {
        panel = index
        showsPanel = true
    }

    fun leavePanel() {
        showsPanel = false
    }

    /** The next panel, or the one before; false when the page has no more of them. */
    fun stepPanel(forward: Boolean): Boolean {
        if (!onPanel) return false
        val next = panel.coerceIn(panels.indices) + if (forward) 1 else -1
        if (next !in panels.indices) return false
        panel = next
        return true
    }

    /** From where to where [box] of the page [pageIndex] reaches in the view, top to bottom; null before the page is there. */
    fun bandInView(pageIndex: Int, box: MangaBox): Pair<Float, Float>? {
        val base = pageRects[pageIndex]?.takeUnless { it.isEmpty } ?: primaryBaseRect
        if (base.isEmpty) return null
        val rect = MangaGestureMath.boxToViewportRectInRect(box, base, scale, panOffset, containerSize)
        return rect.top to rect.bottom
    }

    /** The page most of the view shows, and the part of it that is seen, for "Scan visible area". */
    fun currentVisiblePart(): Pair<Int, MangaBox> {
        val whole = primaryPageIndex to MangaBox(0f, 0f, 1f, 1f)
        if (containerSize.width <= 0f || containerSize.height <= 0f) return whole
        return pageRects.filterValues { !it.isEmpty }
            .map { (page, rect) -> Triple(page, MangaGestureMath.visibleImageBoxInRect(rect, scale, panOffset, containerSize), rect) }
            .maxByOrNull { (_, box, rect) -> box.width * box.height * rect.width * rect.height }
            ?.let { (page, box) -> page to box } ?: whole
    }
}

/** [contentRect] is where the shown part of the page lies, [baseRect] the whole page around it (its edges are not drawn). */
private data class PageLayoutRect(
    val page: MangaRenderedPage,
    val contentRect: Rect,
    val baseRect: Rect = MangaGestureMath.wholePage(contentRect, page.content),
)

/**
 * Interactive manga page / double-page spread canvas supporting:
 * - Pinch-to-zoom (`1f..5f`), smooth double-tap zoom (bubble-aware), and desktop Ctrl+wheel zoom
 * - Clamped panning when zoomed with clean edge page-turn handoff
 * - Toggleable subtle bubble outlines projected with exact [MangaGestureMath] transforms
 * - Bubble tap hit-testing and draw-a-box region OCR (via toolbar toggle or long-press + drag).
 */
@Composable
internal fun MangaGestureCanvas(
    rightPage: MangaRenderedPage,
    leftPage: MangaRenderedPage? = null,
    controller: MangaZoomController = remember { MangaZoomController() },
    showBubbleOutlines: Boolean = false,
    drawBoxMode: Boolean = false,
    selectedBubbleId: String? = null,
    shiftHeld: Boolean = false,
    isVerticalPaging: Boolean = false,
    invertHorizontalTurn: Boolean = true,
    /** Whether a tap at this place of the window (shares of it) turns the page. */
    turnsAt: (at: Offset) -> Boolean = { false },
    /** How large the page comes in. */
    fit: MangaPageFit = MangaPageFit.WHOLE,
    /** The characters of the word looked up in the selected bubble. */
    selectedCharacters: IntRange? = null,
    onBubbleTap: (pageIndex: Int, bubble: MangaBubble, character: Int?) -> Unit = { _, _, _ -> },
    onRegionSelected: (pageIndex: Int, box: MangaBox) -> Unit = { _, _ -> },
    /** A tap beside the text: where in the window (shares of it), and where on the page (null: beside the page). */
    onTapZone: (at: Offset, spot: PageSpot?) -> Unit = { _, _ -> },
    /** The edges turn even over a bubble, which a held finger opens there. */
    edgesOverText: Boolean = false,
    onTurnPage: (PageTurnDirection) -> Unit = {},
    /** A page held without drawing a box. */
    onHoldPage: (spot: PageSpot) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val motionEnabled = LocalMotionEnabled.current
    val eInk = LocalEInk.current
    val scope = rememberCoroutineScope()

    var containerSize by remember { mutableStateOf(Size.Zero) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    var lastHoverPoint by remember { mutableStateOf<Offset?>(null) }
    var lastShiftHover by remember { mutableStateOf<Pair<String, Int?>?>(null) }

    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }

    val latestRightPage by rememberUpdatedState(rightPage)
    val latestLeftPage by rememberUpdatedState(leftPage)
    val latestDrawBoxMode by rememberUpdatedState(drawBoxMode)
    val latestSelectedBubbleId by rememberUpdatedState(selectedBubbleId)
    val latestSelectedCharacters by rememberUpdatedState(selectedCharacters)
    val latestMotionEnabled by rememberUpdatedState(motionEnabled)
    val latestOnBubbleTap by rememberUpdatedState(onBubbleTap)
    val latestOnRegionSelected by rememberUpdatedState(onRegionSelected)
    val latestOnTapZone by rememberUpdatedState(onTapZone)
    val latestEdgesOverText by rememberUpdatedState(edgesOverText)
    val latestOnTurnPage by rememberUpdatedState(onTurnPage)
    val latestOnHoldPage by rememberUpdatedState(onHoldPage)
    val latestIsVertical by rememberUpdatedState(isVerticalPaging)
    val latestTurnsAt by rememberUpdatedState(turnsAt)
    val latestInvertHorizontal by rememberUpdatedState(invertHorizontalTurn)

    // Compute exact unzoomed base rectangles for single page or RTL double spread.
    val pageLayouts: List<PageLayoutRect> = remember(
        // The whole pages: their text is often found after the picture is on screen.
        containerSize,
        rightPage,
        leftPage,
    ) {
        if (containerSize.width <= 0f || containerSize.height <= 0f) {
            emptyList()
        } else if (leftPage == null) {
            val bmp = rightPage.bitmap
            val rect = if (bmp != null) {
                MangaGestureMath.fitImageRect(
                    containerSize = containerSize,
                    imageSize = rightPage.shownSize(bmp),
                )
            } else {
                Rect.Zero
            }
            listOf(PageLayoutRect(rightPage, rect))
        } else {
            val halfW = containerSize.width / 2f
            val leftSlot = Rect(0f, 0f, halfW, containerSize.height)
            val rightSlot = Rect(halfW, 0f, containerSize.width, containerSize.height)
            val leftRect = leftPage.bitmap?.let { bmp ->
                MangaGestureMath.fitImageInSlot(
                    slotRect = leftSlot,
                    imageSize = leftPage.shownSize(bmp),
                    alignRight = true,
                )
            } ?: Rect.Zero
            val rightRect = rightPage.bitmap?.let { bmp ->
                MangaGestureMath.fitImageInSlot(
                    slotRect = rightSlot,
                    imageSize = rightPage.shownSize(bmp),
                    alignRight = false,
                )
            } ?: Rect.Zero
            listOf(
                PageLayoutRect(leftPage, leftRect),
                PageLayoutRect(rightPage, rightRect),
            )
        }
    }

    val contentBaseSize: Size = remember(pageLayouts) {
        val nonEmpty = pageLayouts.map { it.contentRect }.filter { !it.isEmpty }
        if (nonEmpty.isEmpty()) {
            Size.Zero
        } else {
            val minL = nonEmpty.minOf { it.left }
            val minT = nonEmpty.minOf { it.top }
            val maxR = nonEmpty.maxOf { it.right }
            val maxB = nonEmpty.maxOf { it.bottom }
            Size(maxR - minL, maxB - minT)
        }
    }

    val latestLayouts by rememberUpdatedState(pageLayouts)
    val latestContentBaseSize by rememberUpdatedState(contentBaseSize)

    val inParts = controller.panels.size > 1
    LaunchedEffect(containerSize, contentBaseSize, pageLayouts, rightPage.pageIndex, fit, inParts) {
        controller.containerSize = containerSize
        controller.contentBaseSize = contentBaseSize
        // From the right even when the pages go down: these are Japanese ones.
        val fromRight = isVerticalPaging || invertHorizontalTurn
        controller.changeRest(MangaGestureMath.restTarget(if (inParts) MangaPageFit.WHOLE else fit, containerSize, contentBaseSize, fromRight))
        controller.primaryPageIndex = rightPage.pageIndex
        controller.primaryBaseRect = pageLayouts.firstOrNull { it.page.pageIndex == rightPage.pageIndex }?.baseRect
            ?: Rect.Zero
        controller.pageRects = pageLayouts.associate { it.page.pageIndex to it.baseRect }
        if (controller.scale > MangaGestureMath.MIN_SCALE && containerSize.width > 0f && containerSize.height > 0f) {
            val clamped = MangaGestureMath.clampOffsetForContent(
                offset = controller.panOffset,
                scale = controller.scale,
                containerSize = containerSize,
                contentBaseSize = contentBaseSize,
            )
            if (clamped != controller.panOffset) {
                controller.updateTransform(controller.scale, clamped)
            }
        }
    }

    /** Whether the point lies on what is shown of the page: two pages' cut margins lie over each other. */
    fun isOnShownPart(layout: PageLayoutRect, viewportPoint: Offset): Boolean {
        val norm = MangaGestureMath.viewportToImageInRect(
            viewportPoint = viewportPoint,
            baseRect = layout.contentRect,
            scale = controller.scale,
            panOffset = controller.panOffset,
            containerSize = containerSize,
        )
        return norm.x in 0f..1f && norm.y in 0f..1f
    }

    fun findHitBubble(viewportPoint: Offset): BubbleHit? {
        val currentScale = controller.scale
        val currentPan = controller.panOffset
        for (layout in latestLayouts) {
            val baseRect = layout.baseRect
            val bubbles = layout.page.ocr?.bubbles.orEmpty()
            if (baseRect.isEmpty || bubbles.isEmpty() || !isOnShownPart(layout, viewportPoint)) continue
            val norm = MangaGestureMath.viewportToImageInRect(
                viewportPoint = viewportPoint,
                baseRect = baseRect,
                scale = currentScale,
                panOffset = currentPan,
                containerSize = containerSize,
            )
            if (norm.x !in 0f..1f || norm.y !in 0f..1f) continue
            val bubble = layout.page.ocr?.bubbleAt(norm.x, norm.y, near = NEAR_TEXT / currentScale) ?: continue
            return BubbleHit(layout, bubble, bubble.characterAt(norm.x, norm.y))
        }
        return null
    }

    fun triggerShiftHover(point: Offset) {
        val hit = findHitBubble(point)
        if (hit != null && isNewHover(hit.bubble, hit.character, lastShiftHover, latestSelectedBubbleId, latestSelectedCharacters)) {
            lastShiftHover = hit.bubble.id to hit.character
            latestOnBubbleTap(hit.layout.page.pageIndex, hit.bubble, hit.character)
        }
    }

    LaunchedEffect(shiftHeld) {
        if (shiftHeld && !latestDrawBoxMode) {
            lastHoverPoint?.let(::triggerShiftHover)
        } else if (!shiftHeld) {
            lastShiftHover = null
        }
    }

    fun resolveLayoutForViewportPoint(viewportPoint: Offset): PageLayoutRect? {
        val layouts = latestLayouts.filter { !it.baseRect.isEmpty }
        if (layouts.isEmpty()) return null
        if (layouts.size == 1) return layouts.first()
        for (layout in layouts) {
            if (isOnShownPart(layout, viewportPoint)) return layout
        }
        return layouts.first()
    }

    fun spotAt(viewportPoint: Offset): PageSpot? {
        val layout = resolveLayoutForViewportPoint(viewportPoint) ?: return null
        val at = MangaGestureMath.viewportToImageInRect(viewportPoint, layout.baseRect, controller.scale, controller.panOffset, containerSize)
        return PageSpot(layout.page.pageIndex, at.x, at.y).takeIf { it.isOnPage }
    }

    fun finishSelectionBox(start: Offset, end: Offset) {
        val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
        val layout = resolveLayoutForViewportPoint(mid) ?: return
        val box = MangaGestureMath.normalizedRectFromPointsInRect(
            start = start,
            end = end,
            baseRect = layout.baseRect,
            scale = controller.scale,
            panOffset = controller.panOffset,
            containerSize = containerSize,
        )
        if (box.width >= 0.015f && box.height >= 0.015f) {
            latestOnRegionSelected(layout.page.pageIndex, box)
        }
    }

    fun animateOrSnapZoom(target: ZoomTarget) {
        zoomAnimJob?.cancel()
        if (!latestMotionEnabled) {
            controller.updateTransform(target.scale, target.panOffset)
            return
        }
        val startScale = controller.scale
        val startPan = controller.panOffset
        zoomAnimJob = scope.launch {
            val progress = Animatable(0f)
            progress.animateTo(1f, animationSpec = tween(durationMillis = PANEL_MS)) {
                val t = value
                val s = startScale + (target.scale - startScale) * t
                val p = Offset(
                    x = startPan.x + (target.panOffset.x - startPan.x) * t,
                    y = startPan.y + (target.panOffset.y - startPan.y) * t,
                )
                controller.updateTransform(s, p)
            }
            controller.updateTransform(target.scale, target.panOffset)
        }
    }

    // The panel being read, with the bubbles that reach out of it. The rest of the page steps back behind it, unless it is
    // half of a double page.
    val focus = remember(controller.shownPanel, rightPage.ocr) {
        controller.shownPanel?.let { panel -> MangaGestureMath.withItsBubbles(panel, rightPage.ocr?.bubbles.orEmpty().map { it.box }) }
    }
    var lastFocus by remember { mutableStateOf(Rect(0f, 0f, 1f, 1f)) }
    if (focus != null) lastFocus = Rect(focus.x, focus.y, focus.right, focus.bottom)
    val lit = animateRectAsState(lastFocus, if (motionEnabled) tween(PANEL_MS) else snap(), label = "panel")
    val shade = animateFloatAsState(if (focus != null && focus.height < 1f) 1f else 0f, if (motionEnabled) tween(PANEL_MS) else snap(), label = "shade")
    val shadeColor = if (eInk) Color.White.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.6f)

    // A page read panel by panel comes in on its first panel, and moves from one to the next.
    var panelShown by remember(controller) { mutableStateOf(false) }
    LaunchedEffect(controller, controller.shownPanel, containerSize, pageLayouts, rightPage.ocr) {
        val panel = controller.shownPanel
        val layout = pageLayouts.singleOrNull()?.takeIf { !it.baseRect.isEmpty }
        if (layout == null || (panel == null && !panelShown)) return@LaunchedEffect
        if (panel == null) {
            // Switched off, or not found in another reading of the page.
            if (controller.panels.isEmpty()) controller.updateTransform(controller.rest.scale, controller.rest.panOffset)
            panelShown = false
            return@LaunchedEffect
        }
        val target = MangaGestureMath.panelTarget(focus ?: panel, layout.baseRect, layout.contentRect, containerSize)
        if (panelShown) {
            animateOrSnapZoom(target)
        } else {
            controller.containerSize = containerSize
            controller.contentBaseSize = contentBaseSize
            controller.updateTransform(target.scale, target.panOffset)
        }
        panelShown = true
    }

    val haptics = rememberHaptics()
    fun zoomAt(tap: Offset) {
        if (controller.panels.size > 1) {
            // From the whole page, shown before its panels, to the one tapped.
            if (controller.shownPanel?.let(MangaGestureMath::isWholePage) == false) {
                controller.leavePanel()
                animateOrSnapZoom(ZoomTarget(MangaGestureMath.MIN_SCALE, Offset.Zero))
                return
            }
            val layout = latestLayouts.singleOrNull()?.takeIf { !controller.isZoomed && !it.baseRect.isEmpty }
            if (layout != null) {
                val at = MangaGestureMath.viewportToImageInRect(tap, layout.baseRect, controller.scale, controller.panOffset, containerSize)
                val index = MangaGestureMath.panelAt(controller.panels, at)
                panelShown = true
                controller.showPanel(index)
                return
            }
        }
        // Further in than the page came in, too.
        val zoomIn = maxOf(MangaGestureMath.DEFAULT_DOUBLE_TAP_ZOOM, controller.rest.scale * 1.6f)
        val hit = findHitBubble(tap)
        val primaryBmp = latestRightPage.bitmap
        val target = if (controller.isMagnified) {
            controller.rest
        } else if (latestLeftPage == null && primaryBmp != null) {
            MangaGestureMath.doubleTapTarget(
                tapPoint = tap,
                currentScale = controller.scale,
                currentPan = controller.panOffset,
                containerSize = containerSize,
                imageSize = Size(primaryBmp.width.toFloat(), primaryBmp.height.toFloat()),
                tappedBubble = hit?.bubble?.box,
                content = latestRightPage.content,
                defaultZoom = zoomIn,
                rest = controller.rest,
            )
        } else {
            // Double-spread zoom centered around the tapped viewport location.
            val targetScale = zoomIn
            val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
            val desiredPan = (center + controller.panOffset - tap) * (targetScale / controller.scale)
            ZoomTarget(
                scale = targetScale,
                panOffset = MangaGestureMath.clampOffsetForContent(
                    offset = desiredPan,
                    scale = targetScale,
                    containerSize = containerSize,
                    contentBaseSize = latestContentBaseSize,
                ),
            )
        }
        animateOrSnapZoom(target)
    }
    val latestZoomAt by rememberUpdatedState { tap: Offset -> zoomAt(tap) }
    // Where the page is moving to: a quick second tap goes on from there.
    var panGoal by remember(controller) { mutableStateOf<Offset?>(null) }
    fun panOn(forward: Boolean): Boolean {
        if (controller.onPanel || !controller.isZoomed) return false
        val from = panGoal?.takeIf { zoomAnimJob?.isActive == true } ?: controller.panOffset
        val to = MangaGestureMath.panStep(
            forward = forward,
            rightToLeft = latestIsVertical || latestInvertHorizontal,
            // A page as wide as the screen is read down; zoomed into by hand, an edge only looks that way.
            alsoDown = !controller.isMagnified,
            scale = controller.scale,
            pan = from,
            containerSize = containerSize,
            content = latestContentBaseSize,
        ) ?: return false
        panGoal = to
        animateOrSnapZoom(ZoomTarget(controller.scale, to))
        return true
    }
    val latestPanOn by rememberUpdatedState { forward: Boolean -> panOn(forward) }
    DisposableEffect(controller) {
        controller.doubleTap = { latestZoomAt(it) }
        controller.panOn = { latestPanOn(it) }
        onDispose {
            controller.doubleTap = null
            controller.panOn = null
        }
    }

    val bubbleStrokeColor = if (eInk) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    }
    val bubbleFillColor = if (eInk) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
    }
    val selectedStrokeColor = MaterialTheme.colorScheme.tertiary
    val selectedFillColor = if (eInk) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
    }
    val drawBoxStrokeColor = MaterialTheme.colorScheme.secondary
    val drawBoxFillColor = if (eInk) {
        Color.Transparent
    } else {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
    }

    val gestureModifier = if (drawBoxMode) {
        Modifier.pointerInput(Unit) {
            detectBoxDrag(
                onChange = { start, end ->
                    dragStart = start
                    dragEnd = end
                },
                onEnd = { start, end ->
                    dragStart = null
                    dragEnd = null
                    if (end != null) finishSelectionBox(start, end)
                },
            )
        }
    } else {
        Modifier
            // Desktop Ctrl + mouse wheel zoom & Shift + hover bubble lookup (Yomitan-style)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Scroll -> {
                                if (event.keyboardModifiers.isCtrlPressed) {
                                    val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (scrollY != 0f) {
                                        val factor = if (scrollY < 0f) 1.15f else 1f / 1.15f
                                        controller.zoomByFactor(factor)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                            PointerEventType.Exit -> {
                                lastHoverPoint = null
                                lastShiftHover = null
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
                                        lastShiftHover = null
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
            // Pinch-to-zoom, zoomed pan, and edge page-turn handoff
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var edgeAccumulated = 0f
                    // Where the page was; two fingers move and zoom it, and then it was nowhere in particular.
                    var startPan: Offset? = controller.panOffset
                    // A finger is never quite still: below this distance it is still a tap.
                    var unmovedPan = Offset.Zero
                    var panning = false
                    var turnedThisGesture = false
                    var swiped = Offset.Zero

                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount == 0) break
                        if (latestDrawBoxMode || dragStart != null) continue

                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val isMultiTouch = pressedCount >= 2

                        if (isMultiTouch) {
                            startPan = null
                            controller.leavePanel()
                            zoomAnimJob?.cancel()
                        }
                        // A panel is seen whole: a swipe goes on to the next one.
                        if (controller.onPanel || turnedThisGesture) {
                            swiped += panChange
                            val along = if (latestIsVertical) swiped.y else swiped.x
                            val aside = if (latestIsVertical) swiped.x else swiped.y
                            if (!turnedThisGesture && abs(along) > SWIPE_ON.toPx() && abs(along) > abs(aside)) {
                                turnedThisGesture = true
                                val forward = if (!latestIsVertical && latestInvertHorizontal) along > 0f else along < 0f
                                latestOnTurnPage(if (forward) PageTurnDirection.NEXT else PageTurnDirection.PREVIOUS)
                            }
                            if (swiped.getDistance() >= viewConfiguration.touchSlop) event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }
                        if (isMultiTouch || controller.isZoomed) {
                            if (!panning) {
                                unmovedPan += panChange
                                if (!isMultiTouch && unmovedPan.getDistance() < viewConfiguration.touchSlop) continue
                                panning = true
                            }
                            val oldScale = controller.scale
                            val targetScale = (oldScale * zoomChange).coerceIn(
                                MangaGestureMath.MIN_SCALE,
                                MangaGestureMath.MAX_SCALE,
                            )
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                            val scaleRatio = if (oldScale > 0f) targetScale / oldScale else 1f
                            val zoomShift = if (isMultiTouch && centroid != Offset.Unspecified) {
                                (center - centroid) * (scaleRatio - 1f)
                            } else {
                                Offset.Zero
                            }

                            val rawPan = controller.panOffset * scaleRatio + panChange + zoomShift
                            val maxPan = MangaGestureMath.maxPanOffset(
                                scale = targetScale,
                                containerSize = containerSize,
                                contentBaseSize = latestContentBaseSize,
                            )
                            val clampedPan = MangaGestureMath.clampOffsetForContent(
                                offset = rawPan,
                                scale = targetScale,
                                containerSize = containerSize,
                                contentBaseSize = latestContentBaseSize,
                            )
                            controller.updateTransform(targetScale, clampedPan)

                            // Track edge overscroll on single-finger pan when firmly pinned at edge.
                            val cameFrom = startPan
                            if (cameFrom != null && !turnedThisGesture && targetScale > MangaGestureMath.ZOOMED_THRESHOLD) {
                                val axisDelta = if (latestIsVertical) panChange.y else panChange.x
                                val axisCurrent = if (latestIsVertical) clampedPan.y else clampedPan.x
                                val axisMax = if (latestIsVertical) maxPan.y else maxPan.x
                                val pinnedAtEdge =
                                    (axisDelta > 0f && axisCurrent >= axisMax - 4f) ||
                                        (axisDelta < 0f && axisCurrent <= -axisMax + 4f)
                                if (pinnedAtEdge) {
                                    edgeAccumulated += axisDelta
                                    val turn = MangaGestureMath.shouldTurnPageAtEdge(
                                        dragDelta = edgeAccumulated,
                                        scale = targetScale,
                                        currentOffsetAxis = axisCurrent,
                                        maxOffsetAxis = axisMax,
                                        thresholdPx = SWIPE_ON.toPx(),
                                        startOffsetAxis = if (latestIsVertical) cameFrom.y else cameFrom.x,
                                        invertDirection = !latestIsVertical && latestInvertHorizontal,
                                    )
                                    if (turn != null) {
                                        turnedThisGesture = true
                                        controller.reset()
                                        latestOnTurnPage(turn)
                                    }
                                } else if (abs(axisDelta) > 2f) {
                                    edgeAccumulated = 0f
                                }
                            }

                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            // Tap bubble / HUD zones & bubble-aware double-tap zoom
            .pointerInput(Unit) {
                /** An edge turns the page as soon as the finger is up; everywhere else a second tap may follow. */
                fun shareOf(at: Offset) = Offset((at.x / containerSize.width).coerceIn(0f, 1f), (at.y / containerSize.height).coerceIn(0f, 1f))
                fun turnsAtOnce(tap: Offset) = !latestIsVertical && (!controller.isMagnified || controller.onPanel) && containerSize.width > 0f &&
                    latestTurnsAt(shareOf(tap)) && (latestEdgesOverText || findHitBubble(tap) == null)
                var turnedAt: Offset? = null
                detectTapGestures(
                    onPress = { at ->
                        val pressed = System.nanoTime()
                        val atOnce = turnsAtOnce(at)
                        turnedAt = at.takeIf { atOnce }
                        val held = { (System.nanoTime() - pressed) / 1_000_000 >= viewConfiguration.longPressTimeoutMillis }
                        if (atOnce && tryAwaitRelease() && !held()) latestOnTapZone(shareOf(at), null)
                    },
                    onTap = onTap@{ tap ->
                        if (turnedAt != null) return@onTap
                        val hit = findHitBubble(tap)
                        if (hit != null) {
                            latestOnBubbleTap(hit.layout.page.pageIndex, hit.bubble, hit.character)
                        } else if (containerSize.width > 0f) {
                            latestOnTapZone(shareOf(tap), spotAt(tap))
                        }
                    },
                    onDoubleTap = { tap -> if (turnedAt == null) zoomAt(tap) },
                )
            }
            // Long-press + drag anywhere to draw a quick ad-hoc OCR box
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { start ->
                        haptics.perform(Haptic.LongPress)
                        dragStart = start
                        dragEnd = start
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        dragEnd = change.position
                    },
                    onDragEnd = {
                        val s = dragStart
                        val e = dragEnd
                        dragStart = null
                        dragEnd = null
                        if (s != null && e != null) {
                            if ((e - s).getDistance() < viewConfiguration.touchSlop) {
                                val left = latestLeftPage?.takeIf { s.x < containerSize.width / 2f }
                                val covered = findHitBubble(s)?.takeIf { latestEdgesOverText && !latestIsVertical && latestTurnsAt(Offset(s.x / containerSize.width, s.y / containerSize.height)) }
                                if (covered != null) latestOnBubbleTap(covered.layout.page.pageIndex, covered.bubble, covered.character) else latestOnHoldPage(spotAt(s) ?: PageSpot((left ?: latestRightPage).pageIndex, -1f, -1f))
                            } else {
                                finishSelectionBox(s, e)
                            }
                        }
                    },
                    onDragCancel = {
                        dragStart = null
                        dragEnd = null
                    },
                )
            }
    }

    val pageColors = LocalMangaPageColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it.toSize() }
            .then(gestureModifier),
    ) {
        val anyBitmap = rightPage.bitmap != null || leftPage?.bitmap != null
        if (!anyBitmap) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (rightPage.failed || leftPage?.failed == true) {
                    UnreadablePage()
                } else if (motionEnabled) {
                    MotionSpinner()
                } else {
                    Text(
                        text = stringResource(Res.string.manga_loading_page),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            // Page image canvas transformed via graphicsLayer matching MangaGestureMath exactly.
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = controller.scale
                        scaleY = controller.scale
                        translationX = controller.panOffset.x
                        translationY = controller.panOffset.y
                        transformOrigin = TransformOrigin.Center
                    },
            ) {
                for (layout in pageLayouts) {
                    val bmp = layout.page.bitmap ?: continue
                    val rect = layout.contentRect
                    if (rect.isEmpty) continue
                    val part = layout.page.content
                    val from = part?.let { IntOffset((it.x * bmp.width).toInt(), (it.y * bmp.height).toInt()) } ?: IntOffset.Zero
                    val shown = layout.page.shownSize(bmp)
                    drawImage(
                        image = bmp,
                        srcOffset = from,
                        srcSize = IntSize(
                            shown.width.roundToInt().coerceIn(1, bmp.width - from.x),
                            shown.height.roundToInt().coerceIn(1, bmp.height - from.y),
                        ),
                        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                        dstSize = IntSize(
                            width = rect.width.roundToInt().coerceAtLeast(1),
                            height = rect.height.roundToInt().coerceAtLeast(1),
                        ),
                        colorFilter = pageColors,
                    )
                }
            }

            // One half of a spread that cannot be read, beside one that can.
            if (leftPage != null && (rightPage.failed || leftPage.failed)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(if (leftPage.failed) Alignment.CenterStart else Alignment.CenterEnd)
                        .fillMaxWidth(0.5f),
                ) { UnreadablePage() }
            }

            // Crisp viewport-space overlay for bubble outlines and active draw-box selection.
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 1.5.dp.toPx()
                val selectedStrokePx = 2.5.dp.toPx()
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                val page = pageLayouts.singleOrNull()
                if (page != null && shade.value > 0f && !page.baseRect.isEmpty) {
                    fun inView(box: Rect) = MangaGestureMath.boxToViewportRectInRect(
                        MangaBox(box.left, box.top, box.width, box.height), page.baseRect, controller.scale, controller.panOffset, containerSize,
                    )
                    val part = page.page.content
                    val whole = inView(if (part == null) Rect(0f, 0f, 1f, 1f) else Rect(part.x, part.y, part.right, part.bottom))
                    val clear = inView(lit.value).inflate(4.dp.toPx()).intersect(whole)
                    fun dim(left: Float, top: Float, right: Float, bottom: Float) {
                        if (right > left && bottom > top) drawRect(shadeColor, Offset(left, top), Size(right - left, bottom - top), alpha = shade.value)
                    }
                    dim(whole.left, whole.top, whole.right, clear.top)
                    dim(whole.left, clear.bottom, whole.right, whole.bottom)
                    dim(whole.left, clear.top, clear.left, clear.bottom)
                    dim(clear.right, clear.top, whole.right, clear.bottom)
                }

                for (layout in pageLayouts) {
                    val baseRect = layout.baseRect
                    val bubbles = layout.page.ocr?.bubbles.orEmpty()
                    if (baseRect.isEmpty || bubbles.isEmpty()) continue
                    for (bubble in bubbles) {
                        val isSelected = selectedBubbleId != null && bubble.id == selectedBubbleId
                        if (!showBubbleOutlines && !isSelected) continue
                        val vpRect = MangaGestureMath.boxToViewportRectInRect(
                            box = bubble.box,
                            baseRect = baseRect,
                            scale = controller.scale,
                            panOffset = controller.panOffset,
                            containerSize = containerSize,
                        )
                        if (vpRect.width <= 1f || vpRect.height <= 1f) continue
                        // The box ends at the text: the outline of the chosen one keeps clear of the characters.
                        val outline = if (isSelected) vpRect.inflate(SELECTED_ROOM.toPx()) else vpRect
                        val fill = if (isSelected) selectedFillColor else bubbleFillColor
                        val stroke = if (isSelected) selectedStrokeColor else bubbleStrokeColor
                        if (fill != Color.Transparent) {
                            drawRoundRect(
                                color = fill,
                                topLeft = outline.topLeft,
                                size = outline.size,
                                cornerRadius = corner,
                            )
                        }
                        drawRoundRect(
                            color = stroke,
                            topLeft = outline.topLeft,
                            size = outline.size,
                            cornerRadius = corner,
                            style = Stroke(width = if (isSelected) selectedStrokePx else strokePx),
                        )
                        if (isSelected && selectedCharacters != null) {
                            for (word in bubble.boxesOf(selectedCharacters)) {
                                val wordRect = MangaGestureMath.boxToViewportRectInRect(
                                    box = word,
                                    baseRect = baseRect,
                                    scale = controller.scale,
                                    panOffset = controller.panOffset,
                                    containerSize = containerSize,
                                )
                                drawWordMark(wordRect, selectedStrokeColor)
                            }
                        }
                    }
                }

                val s = dragStart
                val e = dragEnd
                if (s != null && e != null) {
                    val left = minOf(s.x, e.x)
                    val top = minOf(s.y, e.y)
                    val width = abs(e.x - s.x)
                    val height = abs(e.y - s.y)
                    if (width > 2f && height > 2f) {
                        if (drawBoxFillColor != Color.Transparent) {
                            drawRect(
                                color = drawBoxFillColor,
                                topLeft = Offset(left, top),
                                size = Size(width, height),
                            )
                        }
                        drawRect(
                            color = drawBoxStrokeColor,
                            topLeft = Offset(left, top),
                            size = Size(width, height),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            }
        }
    }
}

/** Dimmed, warm or inverted pages ([MangaPageLook]); null: as drawn. */
internal val LocalMangaPageColors = compositionLocalOf<ColorFilter?> { null }

/** How far the outline of the chosen bubble stands off its text. */
internal val SELECTED_ROOM = 5.dp

private data class BubbleHit(val layout: PageLayoutRect, val bubble: MangaBubble, val character: Int?)

/** Whether Shift hover has come to another word: not the one just asked for or the one shown. */
internal fun isNewHover(
    bubble: MangaBubble,
    character: Int?,
    last: Pair<String, Int?>?,
    selectedBubbleId: String?,
    selectedCharacters: IntRange?,
): Boolean {
    if (last == bubble.id to character) return false
    if (bubble.id != selectedBubbleId) return true
    return character != null && (selectedCharacters == null || character !in selectedCharacters)
}

/** Marks the word looked up; see-through on every screen, as it covers the word itself. */
internal fun DrawScope.drawWordMark(rect: Rect, color: Color) {
    drawRect(color = color.copy(alpha = 0.3f), topLeft = rect.topLeft, size = rect.size)
}

/** Stands in for a page whose picture is damaged or gone. */
@Composable
internal fun UnreadablePage() {
    Text(
        text = stringResource(Res.string.manga_page_unreadable),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(24.dp),
    )
}

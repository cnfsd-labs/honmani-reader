/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaPageFit
import kotlin.math.abs

/** Direction of a page-turn handoff emitted when dragging unzoomed or pinned at an image edge. */
enum class PageTurnDirection {
    PREVIOUS,
    NEXT,
}

/** Target scale and pan offset for a zoom gesture such as double-tap. */
data class ZoomTarget(
    val scale: Float,
    val panOffset: Offset,
)

/**
 * One spread entry in `DOUBLE_SPREAD` mode in Japanese RTL visual order:
 * [rightPageIndex] is the lower page index (displayed on the right) and [leftPageIndex] is the
 * optional higher page index (displayed on the left).
 */
data class MangaSpread(
    val rightPageIndex: Int,
    val leftPageIndex: Int?,
) {
    val primaryPageIndex: Int get() = rightPageIndex

    val pageIndices: List<Int>
        get() = if (leftPageIndex != null) listOf(rightPageIndex, leftPageIndex) else listOf(rightPageIndex)
}

/**
 * Pure geometry and gesture helpers for manga page rendering, coordinate mapping, double-tap
 * zoom targeting, edge page-turn handoff, and RTL double-page spread pairing.
 */
object MangaGestureMath {
    /** How much of the width, on either side, turns the page. */
    private const val EDGE_SHARE = 0.25f
    const val MIN_SCALE: Float = 1f
    const val MAX_SCALE: Float = 5f
    const val ZOOMED_THRESHOLD: Float = 1.05f
    const val DEFAULT_DOUBLE_TAP_ZOOM: Float = 2.2f
    const val MAX_BUBBLE_ZOOM: Float = 3.5f

    /** A small panel is not blown up further, and one has this much of the view around it. */
    const val MAX_PANEL_ZOOM: Float = 3f

    /** A panel this wide (of the page) and this much wider than high is shown in halves, each a little over half of it. */
    private const val WIDE_PANEL = 0.75f
    private const val WIDE_PANEL_ASPECT = 1.4f
    private const val HALF_PANEL = 0.56f

    /** From this width by height on, a page is two pages scanned as one. */
    private const val WIDE_PAGE = 1.15f

    /** A page is not made larger than this to fill the width or the height. */
    private const val MAX_FIT = 3f

    /** How much of the window a tap moves a page that is larger than it. */
    private const val PAN_SHARE = 0.85f

    /** Less than this is not worth a tap of its own. */
    private const val PAN_LEAST = 0.03f

    /** Up to this width by height the screen is held upright. */
    private const val UPRIGHT = 0.8f
    private const val PANEL_ROOM = 1.04f

    /**
     * Computes the aspect-fit rectangle of [imageSize] centered inside [containerSize] at
     * `scale = 1f` and `panOffset = Offset.Zero`.
     */
    fun fitImageRect(containerSize: Size, imageSize: Size): Rect {
        if (containerSize.width <= 0f || containerSize.height <= 0f ||
            imageSize.width <= 0f || imageSize.height <= 0f
        ) {
            return Rect.Zero
        }
        val fitScale = minOf(
            containerSize.width / imageSize.width,
            containerSize.height / imageSize.height,
        )
        val fittedW = imageSize.width * fitScale
        val fittedH = imageSize.height * fitScale
        val left = (containerSize.width - fittedW) / 2f
        val top = (containerSize.height - fittedH) / 2f
        return Rect(left, top, left + fittedW, top + fittedH)
    }

    /**
     * Computes the aspect-fit rectangle of [imageSize] inside [slotRect], horizontally aligned
     * according to [alignRight] so two pages in a double-page spread meet cleanly at the spine.
     */
    fun fitImageInSlot(slotRect: Rect, imageSize: Size, alignRight: Boolean): Rect {
        if (slotRect.width <= 0f || slotRect.height <= 0f ||
            imageSize.width <= 0f || imageSize.height <= 0f
        ) {
            return Rect.Zero
        }
        val fitScale = minOf(
            slotRect.width / imageSize.width,
            slotRect.height / imageSize.height,
        )
        val fittedW = imageSize.width * fitScale
        val fittedH = imageSize.height * fitScale
        val left = if (alignRight) slotRect.right - fittedW else slotRect.left
        val top = slotRect.top + (slotRect.height - fittedH) / 2f
        return Rect(left, top, left + fittedW, top + fittedH)
    }

    /** Where the whole page lies when its part [content] fills [contentRect]; [contentRect] itself for a whole page. */
    fun wholePage(contentRect: Rect, content: MangaBox?): Rect {
        if (content == null || contentRect.isEmpty || content.isEmpty) return contentRect
        val width = contentRect.width / content.width
        val height = contentRect.height / content.height
        val left = contentRect.left - content.x * width
        val top = contentRect.top - content.y * height
        return Rect(left, top, left + width, top + height)
    }

    /**
     * Maps a normalized image point (`0f..1f` x `0f..1f`) into viewport coordinates for a single
     * page centered in [containerSize].
     */
    fun imageToViewport(
        normalizedPoint: Offset,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
        imageSize: Size,
    ): Offset {
        val base = fitImageRect(containerSize, imageSize)
        return imageToViewportInRect(
            normalizedPoint = normalizedPoint,
            baseRect = base,
            scale = scale,
            panOffset = panOffset,
            containerSize = containerSize,
        )
    }

    /**
     * Maps a normalized image point (`0f..1f` x `0f..1f`) into viewport coordinates given an
     * arbitrary unzoomed [baseRect] inside [containerSize].
     */
    fun imageToViewportInRect(
        normalizedPoint: Offset,
        baseRect: Rect,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
    ): Offset {
        if (baseRect.isEmpty) return Offset.Zero
        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
        val baseX = baseRect.left + normalizedPoint.x * baseRect.width
        val baseY = baseRect.top + normalizedPoint.y * baseRect.height
        return Offset(
            x = center.x + (baseX - center.x) * scale + panOffset.x,
            y = center.y + (baseY - center.y) * scale + panOffset.y,
        )
    }

    /**
     * Inverse of [imageToViewport]: maps a viewport coordinate back into normalized image
     * coordinates (not clamped, so callers can detect taps outside the fitted image).
     */
    fun viewportToImage(
        viewportPoint: Offset,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
        imageSize: Size,
    ): Offset {
        val base = fitImageRect(containerSize, imageSize)
        return viewportToImageInRect(
            viewportPoint = viewportPoint,
            baseRect = base,
            scale = scale,
            panOffset = panOffset,
            containerSize = containerSize,
        )
    }

    /**
     * Inverse of [imageToViewportInRect]: maps a viewport coordinate back into normalized image
     * coordinates relative to [baseRect].
     */
    fun viewportToImageInRect(
        viewportPoint: Offset,
        baseRect: Rect,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
    ): Offset {
        if (baseRect.isEmpty || scale <= 0f) return Offset.Zero
        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
        val baseX = (viewportPoint.x - panOffset.x - center.x) / scale + center.x
        val baseY = (viewportPoint.y - panOffset.y - center.y) / scale + center.y
        return Offset(
            x = (baseX - baseRect.left) / baseRect.width,
            y = (baseY - baseRect.top) / baseRect.height,
        )
    }

    /** Projects a normalized [MangaBox] relative to [baseRect] into viewport coordinates. */
    fun boxToViewportRectInRect(
        box: MangaBox,
        baseRect: Rect,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
    ): Rect {
        if (baseRect.isEmpty) return Rect.Zero
        val tl = imageToViewportInRect(Offset(box.x, box.y), baseRect, scale, panOffset, containerSize)
        val br = imageToViewportInRect(Offset(box.right, box.bottom), baseRect, scale, panOffset, containerSize)
        return Rect(
            left = minOf(tl.x, br.x),
            top = minOf(tl.y, br.y),
            right = maxOf(tl.x, br.x),
            bottom = maxOf(tl.y, br.y),
        )
    }

    /**
     * How far the page moves up (0 or less) so that a bubble from [top] to [bottom] is above a panel of
     * [panelHeight] at the bottom. Its beginning stays below [topSpace], even if its end is then covered.
     */
    fun shiftAbovePanel(top: Float, bottom: Float, containerHeight: Float, panelHeight: Float, topSpace: Float, gap: Float): Float {
        if (panelHeight <= 0f || containerHeight <= 0f) return 0f
        val covered = bottom - (containerHeight - panelHeight - gap)
        return -covered.coerceAtMost(top - topSpace).coerceAtLeast(0f)
    }

    /**
     * Returns the normalized portion of the page currently visible inside [containerSize], clamped
     * to `0f..1f`. Used by the "Scan visible area" floating action when zoomed in.
     */
    fun visibleImageBox(
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
        imageSize: Size,
    ): MangaBox {
        val base = fitImageRect(containerSize, imageSize)
        return visibleImageBoxInRect(base, scale, panOffset, containerSize)
    }

    /** Variant of [visibleImageBox] for an arbitrary [baseRect]. */
    fun visibleImageBoxInRect(
        baseRect: Rect,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
    ): MangaBox {
        if (baseRect.isEmpty || containerSize.width <= 0f || containerSize.height <= 0f) {
            return MangaBox(0f, 0f, 0f, 0f)
        }
        val tl = viewportToImageInRect(Offset.Zero, baseRect, scale, panOffset, containerSize)
        val br = viewportToImageInRect(
            Offset(containerSize.width, containerSize.height),
            baseRect,
            scale,
            panOffset,
            containerSize,
        )
        val left = minOf(tl.x, br.x).coerceIn(0f, 1f)
        val top = minOf(tl.y, br.y).coerceIn(0f, 1f)
        val right = maxOf(tl.x, br.x).coerceIn(left, 1f)
        val bottom = maxOf(tl.y, br.y).coerceIn(top, 1f)
        return MangaBox(x = left, y = top, width = right - left, height = bottom - top)
    }

    /**
     * Converts two viewport drag points ([start], [end]) into a normalized [MangaBox] clamped to
     * `0f..1f` image bounds.
     */
    fun normalizedRectFromPoints(
        start: Offset,
        end: Offset,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
        imageSize: Size,
    ): MangaBox {
        val base = fitImageRect(containerSize, imageSize)
        return normalizedRectFromPointsInRect(start, end, base, scale, panOffset, containerSize)
    }

    /** Variant of [normalizedRectFromPoints] relative to an arbitrary [baseRect]. */
    fun normalizedRectFromPointsInRect(
        start: Offset,
        end: Offset,
        baseRect: Rect,
        scale: Float,
        panOffset: Offset,
        containerSize: Size,
    ): MangaBox {
        if (baseRect.isEmpty) return MangaBox(0f, 0f, 0f, 0f)
        val p1 = viewportToImageInRect(start, baseRect, scale, panOffset, containerSize)
        val p2 = viewportToImageInRect(end, baseRect, scale, panOffset, containerSize)
        val left = minOf(p1.x, p2.x).coerceIn(0f, 1f)
        val top = minOf(p1.y, p2.y).coerceIn(0f, 1f)
        val right = maxOf(p1.x, p2.x).coerceIn(left, 1f)
        val bottom = maxOf(p1.y, p2.y).coerceIn(top, 1f)
        return MangaBox(x = left, y = top, width = right - left, height = bottom - top)
    }

    /** Maximum absolute pan offset allowed on each axis for a content box of [contentBaseSize]. */
    fun maxPanOffset(
        scale: Float,
        containerSize: Size,
        contentBaseSize: Size,
    ): Offset {
        if (containerSize.width <= 0f || containerSize.height <= 0f ||
            contentBaseSize.width <= 0f || contentBaseSize.height <= 0f
        ) {
            return Offset.Zero
        }
        val safeScale = scale.coerceAtLeast(MIN_SCALE)
        val maxX = ((contentBaseSize.width * safeScale - containerSize.width) / 2f).coerceAtLeast(0f)
        val maxY = ((contentBaseSize.height * safeScale - containerSize.height) / 2f).coerceAtLeast(0f)
        return Offset(maxX, maxY)
    }

    /** Clamps [offset] cleanly so the scaled image never pans past the viewport edges. */
    fun clampOffset(
        offset: Offset,
        scale: Float,
        containerSize: Size,
        imageSize: Size,
    ): Offset {
        val base = fitImageRect(containerSize, imageSize)
        return clampOffsetForContent(offset, scale, containerSize, base.size)
    }

    /** Clamps [offset] for an arbitrary fitted [contentBaseSize] (e.g. a two-page spread). */
    fun clampOffsetForContent(
        offset: Offset,
        scale: Float,
        containerSize: Size,
        contentBaseSize: Size,
    ): Offset {
        val max = maxPanOffset(scale, containerSize, contentBaseSize)
        return Offset(
            x = offset.x.coerceIn(-max.x, max.x),
            y = offset.y.coerceIn(-max.y, max.y),
        )
    }

    /**
     * What is shown one after the other: the [panels], those as wide as the page in two overlapping halves on an upright
     * screen, where they would be no larger than on the whole page. [pageAspect] and [viewAspect] are width by height.
     */
    fun panelSteps(panels: List<MangaBox>, pageAspect: Float, viewAspect: Float, rightToLeft: Boolean): List<MangaBox> {
        if (panels.size < 2 || viewAspect > UPRIGHT) return panels
        return panels.flatMap { panel ->
            if (panel.width < WIDE_PANEL || panel.width * pageAspect / panel.height < WIDE_PANEL_ASPECT) return@flatMap listOf(panel)
            val half = panel.width * HALF_PANEL
            val left = MangaBox(panel.x, panel.y, half, panel.height)
            val right = MangaBox(panel.right - half, panel.y, half, panel.height)
            if (rightToLeft) listOf(right, left) else listOf(left, right)
        }
    }

    /** The whole page before its [steps], where there is more than one. */
    fun wholeFirst(steps: List<MangaBox>): List<MangaBox> = if (steps.size < 2) steps else listOf(WHOLE_PAGE) + steps

    fun isWholePage(box: MangaBox): Boolean = box == WHOLE_PAGE

    private val WHOLE_PAGE = MangaBox(0f, 0f, 1f, 1f)

    fun isWidePage(width: Int, height: Int): Boolean = height > 0 && width >= height * WIDE_PAGE

    fun isUpright(viewAspect: Float): Boolean = viewAspect <= UPRIGHT

    /** The two pages of a double one, in reading order. */
    fun halves(rightToLeft: Boolean): List<MangaBox> {
        val left = MangaBox(0f, 0f, 0.5f, 1f)
        val right = MangaBox(0.5f, 0f, 0.5f, 1f)
        return if (rightToLeft) listOf(right, left) else listOf(left, right)
    }

    /** How a page of [content] size (as it is when shown whole) comes in with [fit]: at its top, on the side it is read from. */
    fun restTarget(fit: MangaPageFit, containerSize: Size, content: Size, startRight: Boolean): ZoomTarget {
        val whole = ZoomTarget(MIN_SCALE, Offset.Zero)
        if (fit == MangaPageFit.WHOLE || containerSize.width <= 0f || content.width <= 0f || content.height <= 0f) return whole
        val filling = if (fit == MangaPageFit.WIDTH) containerSize.width / content.width else containerSize.height / content.height
        val scale = filling.coerceIn(MIN_SCALE, MAX_FIT)
        if (scale <= ZOOMED_THRESHOLD) return whole
        val max = maxPanOffset(scale, containerSize, content)
        return ZoomTarget(scale, Offset(if (startRight) -max.x else max.x, max.y))
    }

    /**
     * Where a tap moves a page larger than the window: on towards its unseen side, with [alsoDown] below that. Null: there
     * is nothing more to see that way, so the page turns.
     */
    fun panStep(
        forward: Boolean,
        rightToLeft: Boolean,
        alsoDown: Boolean,
        scale: Float,
        pan: Offset,
        containerSize: Size,
        content: Size,
    ): Offset? {
        val max = maxPanOffset(scale, containerSize, content)
        val x = (pan.x + (if (forward == rightToLeft) 1 else -1) * PAN_SHARE * containerSize.width).coerceIn(-max.x, max.x)
        if (abs(x - pan.x) > containerSize.width * PAN_LEAST) return Offset(x, pan.y)
        if (!alsoDown) return null
        val y = (pan.y + (if (forward) -1 else 1) * PAN_SHARE * containerSize.height).coerceIn(-max.y, max.y)
        return if (abs(y - pan.y) > containerSize.height * PAN_LEAST) Offset(pan.x, y) else null
    }

    /** The panel, with the speech bubbles in it that reach out of it. */
    fun withItsBubbles(panel: MangaBox, bubbles: List<MangaBox>): MangaBox {
        val its = bubbles.filter { it.x + it.width / 2 in panel.x..panel.right && it.y + it.height / 2 in panel.y..panel.bottom }
        val left = minOf(panel.x, its.minOfOrNull { it.x } ?: 1f)
        val top = minOf(panel.y, its.minOfOrNull { it.y } ?: 1f)
        return MangaBox(
            left, top,
            maxOf(panel.right, its.maxOfOrNull { it.right } ?: 0f) - left,
            maxOf(panel.bottom, its.maxOfOrNull { it.bottom } ?: 0f) - top,
        )
    }

    /** [panel] with a little room around it, as large as the view allows. */
    fun panelTarget(panel: MangaBox, baseRect: Rect, contentRect: Rect, containerSize: Size): ZoomTarget {
        val width = panel.width * baseRect.width * PANEL_ROOM
        val height = panel.height * baseRect.height * PANEL_ROOM
        if (width <= 0f || height <= 0f || containerSize.width <= 0f) return ZoomTarget(MIN_SCALE, Offset.Zero)
        val scale = minOf(containerSize.width / width, containerSize.height / height).coerceIn(MIN_SCALE, MAX_PANEL_ZOOM)
        if (scale <= ZOOMED_THRESHOLD) return ZoomTarget(MIN_SCALE, Offset.Zero)
        val pan = Offset(
            x = -(baseRect.left + (panel.x + panel.width / 2) * baseRect.width - containerSize.width / 2) * scale,
            y = -(baseRect.top + (panel.y + panel.height / 2) * baseRect.height - containerSize.height / 2) * scale,
        )
        return ZoomTarget(scale, clampOffsetForContent(pan, scale, containerSize, contentRect.size))
    }

    /** The panel at a point of the page, or the nearest one; not the whole page. */
    fun panelAt(panels: List<MangaBox>, at: Offset): Int = panels.indices.minBy { index ->
        if (isWholePage(panels[index])) return@minBy Float.MAX_VALUE
        val box = panels[index]
        val dx = maxOf(box.x - at.x, 0f, at.x - box.x - box.width)
        val dy = maxOf(box.y - at.y, 0f, at.y - box.bottom)
        dx * dx + dy * dy
    }

    /**
     * Computes the zoom target for a double-tap gesture:
     * - If already zoomed further than the page comes in ([rest]), goes back to that.
     * - Otherwise zooms to [defaultZoom] (or fits [tappedBubble] nicely up to [maxBubbleZoom]),
     *   centered on the tap point (or bubble center) and clamped cleanly to bounds.
     */
    fun doubleTapTarget(
        tapPoint: Offset,
        currentScale: Float,
        currentPan: Offset,
        containerSize: Size,
        imageSize: Size,
        tappedBubble: MangaBox? = null,
        content: MangaBox? = null,
        defaultZoom: Float = DEFAULT_DOUBLE_TAP_ZOOM,
        maxBubbleZoom: Float = MAX_BUBBLE_ZOOM,
        rest: ZoomTarget = ZoomTarget(MIN_SCALE, Offset.Zero),
    ): ZoomTarget {
        if (currentScale > rest.scale * ZOOMED_THRESHOLD) return rest
        val shown = if (content == null) imageSize else Size(imageSize.width * content.width, imageSize.height * content.height)
        val contentRect = fitImageRect(containerSize, shown)
        val base = wholePage(contentRect, content)
        if (base.isEmpty) {
            return ZoomTarget(scale = MIN_SCALE, panOffset = Offset.Zero)
        }
        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)

        val (targetScale, focusNormalized) = if (tappedBubble != null && !tappedBubble.isEmpty) {
            val bubbleW = (tappedBubble.width * base.width).coerceAtLeast(1f)
            val bubbleH = (tappedBubble.height * base.height).coerceAtLeast(1f)
            val fitBubbleScale = minOf(
                (containerSize.width * 0.7f) / bubbleW,
                (containerSize.height * 0.7f) / bubbleH,
            )
            val clampedScale = fitBubbleScale.coerceIn(defaultZoom, maxOf(defaultZoom, maxBubbleZoom))
            val bubbleCenter = Offset(
                x = (tappedBubble.x + tappedBubble.width / 2f).coerceIn(0f, 1f),
                y = (tappedBubble.y + tappedBubble.height / 2f).coerceIn(0f, 1f),
            )
            clampedScale to bubbleCenter
        } else {
            val rawImg = viewportToImageInRect(tapPoint, base, currentScale, currentPan, containerSize)
            val clampedImg = Offset(rawImg.x.coerceIn(0f, 1f), rawImg.y.coerceIn(0f, 1f))
            defaultZoom.coerceIn(MIN_SCALE, MAX_SCALE) to clampedImg
        }

        val focusBase = Offset(
            x = base.left + focusNormalized.x * base.width,
            y = base.top + focusNormalized.y * base.height,
        )
        val desiredPan = Offset(
            x = -(focusBase.x - center.x) * targetScale,
            y = -(focusBase.y - center.y) * targetScale,
        )
        return ZoomTarget(
            scale = targetScale,
            panOffset = clampOffsetForContent(desiredPan, targetScale, containerSize, contentRect.size),
        )
    }

    /**
     * Decides whether a drag along the primary paging axis should turn the page.
     *
     * Returns `null` if the drag distance is below [thresholdPx] or if the image is zoomed in and
     * not firmly pinned at the relevant edge, both now and where the finger came down ([startOffsetAxis]): moving a
     * zoomed page to its edge only looks at the edge, the next swipe turns. When [invertDirection] is `true` (RTL horizontal
     * manga), dragging positive (left-to-right, pulling the next page from the left) yields
     * [PageTurnDirection.NEXT] and dragging negative yields [PageTurnDirection.PREVIOUS].
     */
    fun shouldTurnPageAtEdge(
        dragDelta: Float,
        scale: Float,
        currentOffsetAxis: Float,
        maxOffsetAxis: Float,
        thresholdPx: Float = 72f,
        edgeTolerancePx: Float = 4f,
        invertDirection: Boolean = false,
        startOffsetAxis: Float = currentOffsetAxis,
    ): PageTurnDirection? {
        if (abs(dragDelta) < thresholdPx) return null

        val isUnzoomed = scale <= ZOOMED_THRESHOLD || maxOffsetAxis <= edgeTolerancePx
        if (!isUnzoomed) {
            val atPositiveEdge = minOf(currentOffsetAxis, startOffsetAxis) >= maxOffsetAxis - edgeTolerancePx
            val atNegativeEdge = maxOf(currentOffsetAxis, startOffsetAxis) <= -maxOffsetAxis + edgeTolerancePx
            if (dragDelta > 0f && !atPositiveEdge) return null
            if (dragDelta < 0f && !atNegativeEdge) return null
        }

        return if (dragDelta > 0f) {
            if (invertDirection) PageTurnDirection.NEXT else PageTurnDirection.PREVIOUS
        } else {
            if (invertDirection) PageTurnDirection.PREVIOUS else PageTurnDirection.NEXT
        }
    }

    /** Whether a tap at this share of the width turns the page. */
    fun isEdge(normalizedX: Float): Boolean = normalizedX < EDGE_SHARE || normalizedX > 1f - EDGE_SHARE

    /**
     * Pairs pages into RTL spreads for `DOUBLE_SPREAD` mode:
     * - When [coverSingle] is `true`, page `0` stands alone on the right and subsequent pages pair
     *   as `(right=1, left=2)`, `(right=3, left=4)`, etc.
     * - A page in [wide] is a double page already and stands alone.
     * - When [coverSingle] is `false`, pages pair from `(right=0, left=1)`, `(right=2, left=3)`.
     */
    fun buildSpreads(pageCount: Int, coverSingle: Boolean = true, wide: Set<Int> = emptySet()): List<MangaSpread> {
        if (pageCount <= 0) return emptyList()
        val spreads = ArrayList<MangaSpread>((pageCount / 2) + 1)
        var index = 0
        if (coverSingle) {
            spreads.add(MangaSpread(rightPageIndex = 0, leftPageIndex = null))
            index = 1
        }
        while (index < pageCount) {
            val left = (index + 1).takeIf { it < pageCount && it !in wide && index !in wide }
            spreads.add(MangaSpread(rightPageIndex = index, leftPageIndex = left))
            index += if (left == null) 1 else 2
        }
        return spreads
    }

    /** Returns the spread index containing [pageIndex], clamped cleanly to `spreads.indices`. */
    fun spreadIndexForPage(spreads: List<MangaSpread>, pageIndex: Int): Int {
        if (spreads.isEmpty()) return 0
        val found = spreads.indexOfFirst { it.rightPageIndex == pageIndex || it.leftPageIndex == pageIndex }
        if (found >= 0) return found
        return if (pageIndex <= 0) 0 else spreads.lastIndex
    }

    /** Returns the primary (lower) page index for [spreadIndex]. */
    fun pageIndexForSpread(spreads: List<MangaSpread>, spreadIndex: Int): Int {
        if (spreads.isEmpty()) return 0
        val clamped = spreadIndex.coerceIn(0, spreads.lastIndex)
        return spreads[clamped].primaryPageIndex
    }
}

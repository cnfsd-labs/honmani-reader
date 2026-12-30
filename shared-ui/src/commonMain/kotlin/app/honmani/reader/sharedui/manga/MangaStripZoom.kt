package app.honmani.reader.sharedui.manga

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.ui.theme.LocalMotionEnabled
import kotlin.math.ceil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where the zoomed strip is: its magnification and how far its left edge is out of the window (0 or less). */
internal data class StripView(val scale: Float = 1f, val left: Float = 0f) {
    /** Magnified to [target] around [anchor], a point of the window; with how far the list has to scroll for it. */
    fun zoomedTo(target: Float, anchor: Offset, width: Float): Pair<StripView, Float> {
        val next = target.coerceIn(MangaGestureMath.MIN_SCALE, MangaGestureMath.MAX_SCALE)
        val onPage = (anchor.x - left) / scale
        return StripView(next, 0f).movedTo(anchor.x - onPage * next, width) to anchor.y / scale - anchor.y / next
    }

    fun movedTo(left: Float, width: Float): StripView = copy(left = left.coerceIn(width - width * scale, 0f))
}

/**
 * Zoom for the pages one below the other. The list itself gets shorter by the same factor it is magnified, so it still
 * fills the window and scrolls to its very start and end; only sideways it is moved here.
 */
internal class MangaStripZoom {
    var view by mutableStateOf(StripView())
        private set
    internal var list: LazyListState? = null
    internal var fling: FlingBehavior? = null

    /** The part of a page that is shown when its empty margins are cut; null: all of it. */
    internal var contentOf: (page: Int) -> MangaBox? = { null }
    internal var size = Size.Zero
        set(value) {
            field = value
            view = view.movedTo(view.left, value.width)
        }
    private var flinging: Job? = null
    private var zooming: Job? = null

    /** Scrolling the list could not do yet, at its end: it still had the height of before. */
    private var owed = 0f

    val isZoomed: Boolean get() = view.scale > MangaGestureMath.ZOOMED_THRESHOLD

    /** A finger is down: ends a fling. Zooming goes on, or it would stop halfway. */
    fun hold() {
        flinging?.cancel()
    }

    private fun magnify(scale: Float, anchor: Offset = Offset(size.width / 2, size.height / 2)) {
        val (next, scroll) = view.zoomedTo(scale, anchor, size.width)
        view = next
        val list = list ?: return
        owed = owed + scroll - list.dispatchRawDelta(owed + scroll)
    }

    /** The list has its new height. */
    fun settle() {
        if (owed != 0f) list?.dispatchRawDelta(owed)
        owed = 0f
    }

    fun zoomTo(scale: Float, anchor: Offset = Offset(size.width / 2, size.height / 2)) {
        zooming?.cancel()
        magnify(scale, anchor)
    }

    fun zoomBy(delta: Float) = zoomTo(view.scale + delta)

    fun reset() = zoomTo(MangaGestureMath.MIN_SCALE)

    /** In and out again around [at]. */
    fun doubleTap(at: Offset, scope: CoroutineScope, motion: Boolean) {
        val from = view.scale
        val to = if (isZoomed) MangaGestureMath.MIN_SCALE else MangaGestureMath.DEFAULT_DOUBLE_TAP_ZOOM
        hold()
        zooming?.cancel()
        zooming = scope.launch {
            list?.scroll { } // Ends a fling.
            if (motion) Animatable(from).animateTo(to, tween(durationMillis = 160)) { magnify(value, at) }
            magnify(to, at)
        }
    }

    fun pan(by: Offset) {
        view = view.movedTo(view.left + by.x, size.width)
        list?.dispatchRawDelta(-by.y / view.scale)
    }

    /** Goes on after the finger left the window, as the list does by itself when it isn't zoomed. */
    fun flingOn(velocityY: Float, scope: CoroutineScope) {
        val list = list ?: return
        val fling = fling ?: return
        flinging = scope.launch { list.scroll { with(fling) { performFling(-velocityY / view.scale) } } }
    }

    /** From where to where the part [top] to [bottom] (0 to 1) of the page [index] reaches in the window; null if it is not on screen. */
    fun bandInWindow(index: Int, top: Float, bottom: Float): Pair<Float, Float>? {
        val page = list?.layoutInfo?.visibleItemsInfo?.firstOrNull { it.index == index } ?: return null
        val content = contentOf(index)
        fun place(share: Float) = (page.offset + (if (content == null) share else (share - content.y) / content.height) * page.size) * view.scale
        return place(top) to place(bottom)
    }

    /** The point of the window where [at] of the page [index] is; narrower pages are in the middle. */
    fun inWindow(index: Int, at: Offset, pageWidth: Float): Offset {
        val top = list?.layoutInfo?.visibleItemsInfo?.firstOrNull { it.index == index }?.offset ?: 0
        return Offset(view.left + (at.x + (size.width - pageWidth) / 2) * view.scale, (top + at.y) * view.scale)
    }
}

/** Shows [content], a list with [list] and the given modifier, magnified by pinching, double tap or Ctrl+wheel. */
@Composable
internal fun ZoomableStrip(
    zoom: MangaStripZoom,
    list: LazyListState,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    /** A tap on an edge while the strip still moves; see [onDoubleTapWhileMoving]. */
    edges: (x: Float, y: Float) -> Boolean = { _, _ -> false },
    onEdgeTap: (x: Float, y: Float) -> Unit = { _, _ -> },
    content: @Composable (Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val motion by rememberUpdatedState(LocalMotionEnabled.current)
    zoom.list = list
    zoom.fling = ScrollableDefaults.flingBehavior()
    LaunchedEffect(zoom, list) { snapshotFlow { list.layoutInfo.viewportSize.height }.collect { zoom.settle() } }
    val gestures = if (!enabled) {
        Modifier
    } else {
        Modifier
            .onDoubleTapWhileMoving(list, moving = { list.isScrollInProgress }, onEdgeTap = onEdgeTap, edges = edges) { at -> zoom.doubleTap(at, scope, motion) }
            .pointerInput(zoom) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Scroll || !event.keyboardModifiers.isCtrlPressed) continue
                        val change = event.changes.firstOrNull() ?: continue
                        if (change.scrollDelta.y != 0f) zoom.zoomTo(zoom.view.scale * if (change.scrollDelta.y < 0f) 1.15f else 1f / 1.15f, change.position)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
            .pointerInput(zoom) {
                // Before the list and its pages: they get what is left over, taps and the scrolling when not zoomed.
                val pass = PointerEventPass.Initial
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = pass)
                    zoom.hold()
                    val velocity = VelocityTracker()
                    velocity.addPointerInputChange(first)
                    var moved = Offset.Zero
                    var moving = false
                    var pinched = false
                    val pressedAt = first.uptimeMillis
                    while (true) {
                        val event = awaitPointerEvent(pass)
                        val fingers = event.changes.count { it.pressed }
                        if (fingers == 0) {
                            // Also tells whether the finger rested before it left.
                            event.changes.firstOrNull()?.let { velocity.addPointerInputChange(it) }
                            break
                        }
                        if (fingers > 1) pinched = true
                        if (!pinched && !zoom.isZoomed) continue
                        val pan = event.calculatePan()
                        if (!moving) {
                            moved += pan
                            // A finger is never quite still; and one that rested first draws a box.
                            if (fingers == 1 && moved.getDistance() < viewConfiguration.touchSlop) continue
                            if (!pinched && event.changes.first().uptimeMillis - pressedAt >= viewConfiguration.longPressTimeoutMillis) break
                            moving = true
                        }
                        if (fingers > 1) {
                            val centre = event.calculateCentroid()
                            if (centre != Offset.Unspecified) zoom.zoomTo(zoom.view.scale * event.calculateZoom(), centre)
                            velocity.resetTracking()
                        } else {
                            event.changes.firstOrNull { it.pressed }?.let { velocity.addPointerInputChange(it) }
                        }
                        zoom.pan(pan)
                        event.changes.forEach { it.consume() }
                    }
                    if (moving) {
                        if (!zoom.isZoomed) zoom.reset()
                        zoom.flingOn(velocity.calculateVelocity().y, scope)
                    }
                }
            }
    }
    Box(modifier = modifier.clipToBounds().onSizeChanged { zoom.size = it.toSize() }.then(gestures)) {
        content(
            Modifier.layout { measurable, constraints ->
                val height = ceil(constraints.maxHeight / zoom.view.scale).toInt()
                val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth, minHeight = height, maxHeight = height))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeWithLayer(0, 0) {
                        scaleX = zoom.view.scale
                        scaleY = zoom.view.scale
                        translationX = zoom.view.left
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            },
        )
    }
}

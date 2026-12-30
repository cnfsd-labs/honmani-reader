/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.bubbleAt
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.manga_page
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** In a wide window a strip as wide as the window would show a face at a time. */
private val CONTINUOUS_PAGE_MAX_WIDTH = 800.dp

/** One page of the continuous (webtoon) mode, with its bubbles, box drawing and Shift hover. */
@Composable
internal fun ContinuousVerticalPageItem(
    pageIndex: Int,
    bitmap: ImageBitmap?,
    failed: Boolean,
    ocr: MangaPageOcr?,
    showBubbleOutlines: Boolean,
    drawBoxMode: Boolean,
    selectedBubbleId: String?,
    shiftHeld: Boolean = false,
    eInk: Boolean,
    motionEnabled: Boolean,
    /** The characters of the word looked up in the selected bubble. */
    selectedCharacters: IntRange? = null,
    onBubbleTap: (pageIndex: Int, bubble: MangaBubble, character: Int?) -> Unit,
    onRegionSelected: (pageIndex: Int, box: MangaBox) -> Unit,
    /** A tap beside the bubbles; [at] is its place on the item as [onDoubleTap]'s. */
    onTap: (at: Offset, pageWidth: Float, spot: PageSpot) -> Unit,
    /** Whether a tap there scrolls, so that it does not wait for a second one. */
    turnsAt: (at: Offset, pageWidth: Float) -> Boolean = { _, _ -> false },
    /** The edges scroll even over a bubble, which a held finger opens there. */
    edgesOverText: Boolean = false,
    /** How much of the window's width stays free at each side. */
    room: Float = 0f,
    /** The part of the page to show, without its empty margins; null: all of it. */
    content: MangaBox? = null,
    onDoubleTap: (at: Offset, pageWidth: Float) -> Unit = { _, _ -> },
    onHoldPage: (spot: PageSpot) -> Unit = {},
) {
    var boxSize by remember { mutableStateOf(Size.Zero) }
    // Where the whole page would lie: all places on it are shares of this, whatever part of it is shown.
    val pageRect = content?.let {
        val width = boxSize.width / it.width
        val height = boxSize.height / it.height
        Rect(Offset(-it.x * width, -it.y * height), Size(width, height))
    } ?: Rect(Offset.Zero, boxSize)
    val latestPageRect by rememberUpdatedState(pageRect)
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    var lastHoverPoint by remember { mutableStateOf<Offset?>(null) }
    var lastShiftHover by remember { mutableStateOf<Pair<String, Int?>?>(null) }
    val latestOcr by rememberUpdatedState(ocr)
    val latestSelectedBubbleId by rememberUpdatedState(selectedBubbleId)
    val latestSelectedCharacters by rememberUpdatedState(selectedCharacters)
    val latestOnBubbleTap by rememberUpdatedState(onBubbleTap)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val haptics = rememberHaptics()
    val latestDrawBoxMode by rememberUpdatedState(drawBoxMode)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnRegionSelected by rememberUpdatedState(onRegionSelected)
    val latestTurnsAt by rememberUpdatedState(turnsAt)
    val latestEdgesOverText by rememberUpdatedState(edgesOverText)
    val latestOnHoldPage by rememberUpdatedState(onHoldPage)
    val pageColors = LocalMangaPageColors.current

    fun triggerShiftHover(point: Offset) {
        if (boxSize.width <= 0f || boxSize.height <= 0f) return
        val nx = (point.x - latestPageRect.left) / latestPageRect.width
        val ny = (point.y - latestPageRect.top) / latestPageRect.height
        val hit = latestOcr?.bubbleAt(nx, ny) ?: return
        val character = hit.characterAt(nx, ny)
        if (isNewHover(hit, character, lastShiftHover, latestSelectedBubbleId, latestSelectedCharacters)) {
            lastShiftHover = hit.id to character
            latestOnBubbleTap(pageIndex, hit, character)
        }
    }

    LaunchedEffect(shiftHeld) {
        if (shiftHeld && !latestDrawBoxMode) {
            lastHoverPoint?.let(::triggerShiftHover)
        } else if (!shiftHeld) {
            lastShiftHover = null
        }
    }

    val aspect = if (bitmap != null && bitmap.height > 0) {
        (bitmap.width * (content?.width ?: 1f) / (bitmap.height * (content?.height ?: 1f))).coerceIn(0.02f, 10f)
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
        val box = MangaGestureMath.normalizedRectFromPointsInRect(
            start = start,
            end = end,
            baseRect = latestPageRect,
            scale = 1f,
            panOffset = Offset.Zero,
            containerSize = boxSize,
        )
        if (box.width >= 0.015f && box.height >= 0.015f) {
            latestOnRegionSelected(pageIndex, box)
        }
    }

    val inputModifier = if (drawBoxMode) {
        Modifier.pointerInput(pageIndex, boxSize) {
            detectBoxDrag(
                onChange = { start, end ->
                    dragStart = start
                    dragEnd = end
                },
                onEnd = { start, end ->
                    dragStart = null
                    dragEnd = null
                    if (end != null) completeBox(start, end)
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
            .pointerInput(pageIndex, ocr, boxSize) {
                fun shareOf(at: Offset) = Offset((at.x - latestPageRect.left) / latestPageRect.width, (at.y - latestPageRect.top) / latestPageRect.height)
                fun bubbleAt(at: Offset) = if (boxSize.width <= 0f || boxSize.height <= 0f) null else shareOf(at).let { ocr?.bubbleAt(it.x, it.y, NEAR_TEXT) }
                // As on single pages: an edge answers as soon as the finger is up, elsewhere a second tap may follow.
                var turned = false
                detectTapGestures(
                    onPress = { at ->
                        val pressed = System.nanoTime()
                        turned = latestTurnsAt(at, boxSize.width) && (latestEdgesOverText || bubbleAt(at) == null)
                        if (turned && tryAwaitRelease() && (System.nanoTime() - pressed) / 1_000_000 < viewConfiguration.longPressTimeoutMillis) {
                            latestOnTap(at, boxSize.width, shareOf(at).let { PageSpot(pageIndex, it.x, it.y) })
                        }
                    },
                    onDoubleTap = { if (!turned) latestOnDoubleTap(it, boxSize.width) },
                    onTap = { tap ->
                        val hit = if (turned) null else bubbleAt(tap)
                        if (hit != null) {
                            val share = shareOf(tap)
                            latestOnBubbleTap(pageIndex, hit, hit.characterAt(share.x, share.y))
                        } else if (!turned) {
                            latestOnTap(tap, boxSize.width, shareOf(tap).let { PageSpot(pageIndex, it.x, it.y) })
                        }
                    },
                )
            }
            .pointerInput(pageIndex, boxSize) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { s ->
                        haptics.perform(Haptic.LongPress)
                        dragStart = s
                        dragEnd = s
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
                            val x = (s.x - latestPageRect.left) / latestPageRect.width
                            val y = (s.y - latestPageRect.top) / latestPageRect.height
                            val covered = if (latestEdgesOverText && latestTurnsAt(s, boxSize.width)) latestOcr?.bubbleAt(x, y, NEAR_TEXT) else null
                            when {
                                (e - s).getDistance() >= viewConfiguration.touchSlop -> completeBox(s, e)
                                covered != null -> latestOnBubbleTap(pageIndex, covered, covered.characterAt(x, y))
                                else -> latestOnHoldPage(PageSpot(pageIndex, x, y))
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

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth()
            .widthIn(max = CONTINUOUS_PAGE_MAX_WIDTH)
            .fillMaxWidth(1f - 2 * room)
            .aspectRatio(aspect)
            .clipToBounds()
            .onSizeChanged { boxSize = it.toSize() }
            .then(inputModifier),
    ) {
        if (bitmap == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (failed) {
                    UnreadablePage()
                } else if (motionEnabled) {
                    MotionSpinner(modifier = Modifier.size(24.dp))
                } else {
                    Text(
                        text = stringResource(Res.string.manga_page, pageIndex + 1),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = bitmap,
                    dstOffset = IntOffset(pageRect.left.roundToInt(), pageRect.top.roundToInt()),
                    dstSize = IntSize(pageRect.width.roundToInt().coerceAtLeast(1), pageRect.height.roundToInt().coerceAtLeast(1)),
                    colorFilter = pageColors,
                )
                val strokePx = 1.5.dp.toPx()
                val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                for (bubble in ocr?.bubbles.orEmpty()) {
                    val isSelected = selectedBubbleId != null && bubble.id == selectedBubbleId
                    if (!showBubbleOutlines && !isSelected) continue
                    val left = pageRect.left + bubble.box.x * pageRect.width
                    val top = pageRect.top + bubble.box.y * pageRect.height
                    val w = bubble.box.width * pageRect.width
                    val h = bubble.box.height * pageRect.height
                    if (w <= 1f || h <= 1f) continue
                    val outline = Rect(Offset(left, top), Size(w, h)).inflate(if (isSelected) SELECTED_ROOM.toPx() else 0f)
                    drawRoundRect(
                        color = if (isSelected) selectedStrokeColor else bubbleStrokeColor,
                        topLeft = outline.topLeft,
                        size = outline.size,
                        cornerRadius = corner,
                        style = Stroke(width = if (isSelected) 2.5.dp.toPx() else strokePx),
                    )
                    if (isSelected && selectedCharacters != null) {
                        for (word in bubble.boxesOf(selectedCharacters)) {
                            val rect = Rect(
                                Offset(pageRect.left + word.x * pageRect.width, pageRect.top + word.y * pageRect.height),
                                Size(word.width * pageRect.width, word.height * pageRect.height),
                            )
                            drawWordMark(rect, selectedStrokeColor)
                        }
                    }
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

/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Job
import app.honmani.reader.ui.theme.motionSpring
import app.honmani.reader.ui.reader.PanelSizing
import app.honmani.reader.sharedui.resources.lookup_panel_collapse
import app.honmani.reader.sharedui.resources.lookup_panel_expand
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.ai.AiVisionException
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.ai.aiErrorText
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.MangaLookupRequest
import app.honmani.reader.sharedui.reader.BubbleReread
import app.honmani.reader.sharedui.reader.BubbleRereadWay
import app.honmani.reader.sharedui.reader.LocalBubbleReread
import app.honmani.reader.sharedui.reader.LocalPanelActions
import app.honmani.reader.sharedui.reader.LookupPaneSizing
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.manga_read_by
import app.honmani.reader.sharedui.resources.manga_reread_empty
import app.honmani.reader.sharedui.resources.manga_reread_failed
import app.honmani.reader.sharedui.resources.manga_reread_running
import app.honmani.reader.sharedui.resources.manga_reread_wider
import app.honmani.reader.sharedui.resources.manga_reread_with
import app.honmani.reader.sharedui.resources.manga_source_ai
import app.honmani.reader.sharedui.resources.manga_source_ndlocr
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Adaptive lookup sheet/side-pane wrapping the host's [lookupSlot] with an OCR engine badge and a
 * ways to read the bubble again (in the word's menu): wider local manga OCR, NDLOCR-Lite, and optional AI Vision.
 */
@Composable
internal fun MangaBubbleSheet(
    request: MangaLookupRequest,
    engine: MangaOcrSource,
    onRequestUpdated: (MangaLookupRequest, MangaOcrSource) -> Unit,
    onClose: () -> Unit,
    lookupSlot: @Composable (request: MangaLookupRequest, onClose: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val layoutMode = LocalLayoutMode.current
    val motionEnabled = LocalMotionEnabled.current
    val eInk = LocalEInk.current
    val scope = rememberCoroutineScope()

    val ndlInstalled by container.ocrModelStore.isInstalled.collectAsState()
    val aiEnabled by container.aiSettings.enabled.collectAsState()
    val aiHasKey by container.aiSettings.hasDedicatedKey.collectAsState()
    val aiReuseKey by container.aiSettings.reuseGoogleCloudKey.collectAsState()
    val aiConfigured = remember(aiEnabled, aiHasKey, aiReuseKey) {
        container.aiSettings.isConfigured
    }

    var rereading by remember(request) { mutableStateOf(false) }
    var errorMessage by remember(request) { mutableStateOf<String?>(null) }

    fun triggerReread(targetEngine: MangaOcrSource) {
        if (rereading) return
        scope.launch {
            rereading = true
            errorMessage = null
            try {
                val rereadText = request.onRereadBubble(targetEngine)?.trim()
                if (!rereadText.isNullOrEmpty()) {
                    onRequestUpdated(
                        request.copy(
                            text = rereadText,
                            sentence = rereadText,
                            // Usually a character or two differ: the word looked up stays the one tapped.
                            wordStart = request.wordStart.coerceAtMost(rereadText.lastIndex),
                        ),
                        targetEngine,
                    )
                } else {
                    errorMessage = getString(Res.string.manga_reread_empty, getString(MangaViewerState.ocrSourceLabel(targetEngine)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w("Honmani.manga.viewer", "Reading a bubble again failed", e)
                errorMessage = if (e is AiVisionException) {
                    aiErrorText(e.error)
                } else {
                    getString(Res.string.manga_reread_failed)
                }
            } finally {
                rereading = false
            }
        }
    }

    val mangaOcrInstalled by container.mangaOcrModelStore.isInstalled.collectAsState()
    // Reading the bubble again is a matter of the word's menu: rarely wanted, and a sign beside the cross said little.
    val reread = BubbleReread(
        readBy = stringResource(Res.string.manga_read_by, stringResource(MangaViewerState.ocrSourceLabel(engine))),
        ways = buildList {
            if (mangaOcrInstalled) add(BubbleRereadWay(stringResource(Res.string.manga_reread_wider)) { triggerReread(MangaOcrSource.LOCAL_MANGA_OCR) })
            if (ndlInstalled) {
                add(
                    BubbleRereadWay(stringResource(Res.string.manga_reread_with, stringResource(Res.string.manga_source_ndlocr))) {
                        triggerReread(MangaOcrSource.LOCAL_NDL_OCR)
                    },
                )
            }
            if (aiConfigured) {
                add(
                    BubbleRereadWay(stringResource(Res.string.manga_reread_with, stringResource(Res.string.manga_source_ai))) {
                        triggerReread(MangaOcrSource.AI_VISION)
                    },
                )
            }
        },
    )
    // Close, in the panel's own first row beside the bubble's sentence.
    val actions: @Composable () -> Unit = {
        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(Res.string.action_close),
            )
        }
    }

    val sheetContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (rereading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
                ) {
                    if (motionEnabled) {
                        MotionSpinner(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    Text(
                        text = stringResource(Res.string.manga_reread_running),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            errorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = layoutMode == LayoutMode.Expanded),
            ) {
                CompositionLocalProvider(LocalPanelActions provides actions, LocalBubbleReread provides reread) { lookupSlot(request, onClose) }
            }
        }
    }

    if (layoutMode == LayoutMode.Expanded) {
        val density = LocalDensity.current
        var widthDp by remember {
            mutableFloatStateOf(LookupPaneSizing.loadWidthDp(container.deviceStore).toFloat())
        }
        Surface(
            modifier = modifier
                .fillMaxHeight()
                .width(widthDp.roundToInt().dp),
            shape = RectangleShape,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (eInk) 0.dp else 3.dp,
            shadowElevation = if (eInk) 0.dp else 6.dp,
        ) {
            Row(modifier = Modifier.fillMaxHeight()) {
                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .fillMaxHeight()
                        .background(
                            MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (eInk) 0.9f else 0.45f,
                            ),
                        )
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    val deltaDp = with(density) { dragAmount.toDp().value }
                                    widthDp = LookupPaneSizing.clampWidthDp(widthDp - deltaDp)
                                },
                                onDragEnd = {
                                    LookupPaneSizing.saveWidthDp(container.deviceStore, widthDp.roundToInt())
                                },
                                onDragCancel = {
                                    LookupPaneSizing.saveWidthDp(container.deviceStore, widthDp.roundToInt())
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(MaterialTheme.colorScheme.outline),
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    sheetContent()
                }
            }
        }
    } else {
        val density = LocalDensity.current
        val low by container.appearanceSettings.lowPanel.collectAsState()
        val heights = PanelSizing.heights(
            available = LocalWindowInfo.current.containerSize.height.toFloat(),
            minCollapsed = with(density) { MIN_HEIGHT.toPx() },
            low = low,
        )
        val opens = with(density) { if (low) heights.collapsed else minOf(MAX_HEIGHT.toPx(), heights.expanded) }
        val least = minOf(with(density) { MIN_HEIGHT.toPx() }, opens)
        val closeDistance = with(density) { CLOSE_DISTANCE.toPx() }
        val closeVelocity = with(density) { CLOSE_VELOCITY.toPx() }
        // The height it has been pulled to; null while it is as high as what is in it, up to where it opens.
        var pulled by remember(request.pageIndex, request.bubbleBox) { mutableStateOf<Float?>(null) }
        val natural = remember { floatArrayOf(0f) }
        // From word to word of a bubble the panel grows, but does not shrink: the next tap finds the page where it was.
        val highestYet = remember(request.pageIndex, request.bubbleBox) { floatArrayOf(0f) }
        val settling = remember { arrayOf<Job?>(null) }
        val settleSpec = motionSpring<Float>(stiffness = Spring.StiffnessMedium)
        val enlarged by remember(heights.expanded, request.pageIndex, request.bubbleBox) { derivedStateOf { (pulled ?: 0f) > (natural[0] + heights.expanded) / 2 } }

        fun settleAt(target: Float, velocity: Float = 0f) {
            val from = pulled ?: natural[0]
            settling[0]?.cancel()
            settling[0] = scope.launch {
                animate(from, target, initialVelocity = -velocity, animationSpec = settleSpec) { value, _ -> pulled = value }
                if (target == natural[0]) pulled = null
            }
        }

        fun release(velocity: Float) {
            val height = pulled ?: return
            val below = natural[0] - height
            when {
                below > 0 && (velocity > closeVelocity || below > PanelSizing.closesAt(natural[0], closeDistance, CLOSE_FRACTION)) -> onClose()
                PanelSizing.settlesExpanded(-below, heights.expanded - natural[0], velocity, closeVelocity) -> settleAt(heights.expanded, velocity)
                else -> settleAt(natural[0], velocity)
            }
        }
        Surface(
            modifier = modifier
                .fillMaxWidth()
                // Read while measuring: pulling it only lays it out again.
                .layout { measurable, constraints ->
                    val height = pulled?.let { maxOf(it, natural[0]).roundToInt().coerceAtMost(constraints.maxHeight) }
                    val placeable = measurable.measure(
                        if (height == null) {
                            val highest = opens.roundToInt().coerceAtMost(constraints.maxHeight)
                            constraints.copy(minHeight = maxOf(least, highestYet[0]).roundToInt().coerceAtMost(highest), maxHeight = highest)
                        } else {
                            constraints.copy(minHeight = height, maxHeight = height)
                        },
                    )
                    if (height == null) {
                        natural[0] = placeable.height.toFloat()
                        highestYet[0] = natural[0]
                    }
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .graphicsLayer { translationY = pulled?.let { maxOf(natural[0] - it, 0f) } ?: 0f }
                .draggable(
                    state = rememberDraggableState { delta ->
                        settling[0]?.cancel()
                        pulled = ((pulled ?: natural[0]) - delta).coerceIn(0f, heights.expanded)
                    },
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity -> release(velocity) },
                ),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            // The same as the panel over a book.
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = if (eInk) 0.dp else 8.dp,
            border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        ) {
            Column {
                val handle = stringResource(if (enlarged) Res.string.lookup_panel_collapse else Res.string.lookup_panel_expand)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HANDLE_HEIGHT)
                        .clickable(onClickLabel = handle, role = Role.Button) { settleAt(if (enlarged) natural[0] else heights.expanded) }
                        .semantics { contentDescription = handle },
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 4.dp)
                            .background(
                                if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                CircleShape,
                            ),
                    )
                }
                Box(Modifier.weight(1f, fill = false)) { sheetContent() }
            }
        }
    }
}

private val MIN_HEIGHT = 240.dp
private val MAX_HEIGHT = 480.dp
private val HANDLE_HEIGHT = 20.dp
private val CLOSE_DISTANCE = 56.dp
private val CLOSE_VELOCITY = 600.dp
private const val CLOSE_FRACTION = 0.25f

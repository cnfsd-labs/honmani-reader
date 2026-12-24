/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.data.ai.AiVisionException
import app.honmani.reader.sharedui.ai.aiErrorText
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.manga_reread
import app.honmani.reader.sharedui.resources.manga_reread_empty
import app.honmani.reader.sharedui.resources.manga_reread_failed
import app.honmani.reader.sharedui.resources.manga_reread_running
import app.honmani.reader.sharedui.resources.manga_reread_wider
import app.honmani.reader.sharedui.resources.manga_reread_with
import app.honmani.reader.sharedui.resources.manga_source_ai
import app.honmani.reader.sharedui.resources.manga_source_ndlocr
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.sharedui.platform.MangaLookupRequest
import app.honmani.reader.sharedui.reader.LookupPaneSizing
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Adaptive lookup sheet/side-pane wrapping the host's [lookupSlot] with an OCR engine badge and a
 * "Re-read bubble" menu supporting wider local manga OCR, NDLOCR-Lite, and optional AI Vision.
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

    var menuExpanded by remember { mutableStateOf(false) }
    var rereading by remember(request) { mutableStateOf(false) }
    var errorMessage by remember(request) { mutableStateOf<String?>(null) }

    fun triggerReread(targetEngine: MangaOcrSource) {
        menuExpanded = false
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
                            wordStart = 0,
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

    val sheetContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact header bar with engine badge, "Re-read bubble" menu, and close button.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = stringResource(MangaViewerState.ocrSourceLabel(engine)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }

                if (rereading) {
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

                Spacer(Modifier.weight(1f))

                Box {
                    TextButton(
                        onClick = { menuExpanded = true },
                        enabled = !rereading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(Res.string.manga_reread))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.manga_reread_wider)) },
                            onClick = { triggerReread(MangaOcrSource.LOCAL_MANGA_OCR) },
                        )
                        if (ndlInstalled) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.manga_reread_with, stringResource(Res.string.manga_source_ndlocr))) },
                                onClick = { triggerReread(MangaOcrSource.LOCAL_NDL_OCR) },
                            )
                        }
                        if (aiConfigured) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.manga_reread_with, stringResource(Res.string.manga_source_ai))) },
                                onClick = { triggerReread(MangaOcrSource.AI_VISION) },
                            )
                        }
                    }
                }

                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(Res.string.action_close),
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

            HorizontalDivider()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = layoutMode == LayoutMode.Expanded),
            ) {
                lookupSlot(request, onClose)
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
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 480.dp),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (eInk) 0.dp else 4.dp,
            shadowElevation = if (eInk) 0.dp else 8.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            sheetContent()
        }
    }
}

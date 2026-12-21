package app.honmani.reader.sharedui.ocr

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaOcrModelCatalog
import app.honmani.reader.data.manga.MangaOcrModelStore
import app.honmani.reader.data.ocr.OcrModelCatalog
import app.honmani.reader.data.ocr.OcrModelStore
import app.honmani.reader.data.ocr.PdfOcrJobState
import app.honmani.reader.data.ocr.PdfOcrPipeline
import app.honmani.reader.data.ocr.PdfOcrStage
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.ocr_models_delete
import app.honmani.reader.sharedui.resources.ocr_models_download
import app.honmani.reader.sharedui.resources.ocr_models_downloading
import app.honmani.reader.sharedui.resources.ocr_models_installed
import app.honmani.reader.sharedui.resources.ocr_models_manga_desc
import app.honmani.reader.sharedui.resources.ocr_models_manga_title
import app.honmani.reader.sharedui.resources.ocr_models_ndlocr_desc
import app.honmani.reader.sharedui.resources.ocr_models_ndlocr_title
import app.honmani.reader.sharedui.resources.ocr_models_not_installed
import app.honmani.reader.sharedui.resources.ocr_models_title
import app.honmani.reader.sharedui.resources.ocr_pdf_cancel
import app.honmani.reader.sharedui.resources.ocr_pdf_confirm_summary
import app.honmani.reader.sharedui.resources.ocr_pdf_confirm_title
import app.honmani.reader.sharedui.resources.ocr_pdf_dismiss
import app.honmani.reader.sharedui.resources.ocr_pdf_download_and_start
import app.honmani.reader.sharedui.resources.ocr_pdf_models_needed
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_assembling
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_cancelled
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_done
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_downloading
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_failed
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_preparing
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_queued
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_recognizing
import app.honmani.reader.sharedui.resources.ocr_pdf_stage_recognizing_eta
import app.honmani.reader.sharedui.resources.ocr_pdf_start
import app.honmani.reader.sharedui.theme.MotionLinearProgress
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Confirmation prompt before converting a scanned PDF into a reflowable EPUB via NDLOCR-Lite.
 * Renders as a bottom sheet on [LayoutMode.Compact] and a dialog on [LayoutMode.Expanded].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfOcrConfirmSheet(
    fileName: String,
    pageCount: Int,
    modelsInstalled: Boolean,
    onDownloadAndStart: () -> Unit,
    onStart: () -> Unit,
    onDismiss: () -> Unit,
) {
    val estimatedMinutes = remember(pageCount) { PdfOcrPipeline.estimateMinutes(pageCount) }
    val summary = stringResource(Res.string.ocr_pdf_confirm_summary, fileName, pageCount, estimatedMinutes)

    if (LocalLayoutMode.current == LayoutMode.Expanded) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(Res.string.ocr_pdf_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summary, style = MaterialTheme.typography.bodyMedium)
                    if (!modelsInstalled) {
                        Text(
                            text = stringResource(Res.string.ocr_pdf_models_needed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = if (modelsInstalled) onStart else onDownloadAndStart) {
                    Text(
                        stringResource(
                            if (modelsInstalled) Res.string.ocr_pdf_start else Res.string.ocr_pdf_download_and_start,
                        ),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.ocr_pdf_cancel))
                }
            },
        )
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(Res.string.ocr_pdf_confirm_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(summary, style = MaterialTheme.typography.bodyMedium)
                if (!modelsInstalled) {
                    Text(
                        text = stringResource(Res.string.ocr_pdf_models_needed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(Res.string.ocr_pdf_cancel))
                    }
                    Button(onClick = if (modelsInstalled) onStart else onDownloadAndStart) {
                        Text(
                            stringResource(
                                if (modelsInstalled) Res.string.ocr_pdf_start else Res.string.ocr_pdf_download_and_start,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * Live status card for an active or recently finished PDF OCR -> EPUB conversion job.
 */
@Composable
fun PdfOcrProgressCard(
    state: PdfOcrJobState,
    onCancel: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state is PdfOcrJobState.Idle) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state) {
                is PdfOcrJobState.Queued -> {
                    Text(state.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(Res.string.ocr_pdf_stage_queued, state.pageCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MotionLinearProgress(modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onCancel(state.jobId) }) {
                            Text(stringResource(Res.string.ocr_pdf_cancel))
                        }
                    }
                }

                is PdfOcrJobState.DownloadingModels -> {
                    val pct = (state.progress.fraction * 100f).roundToInt().coerceIn(0, 100)
                    Text(state.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(Res.string.ocr_pdf_stage_downloading, pct),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LinearProgressIndicator(
                        progress = { state.progress.fraction },
                        modifier = Modifier.fillMaxWidth(),
                        drawStopIndicator = {},
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onCancel(state.jobId) }) {
                            Text(stringResource(Res.string.ocr_pdf_cancel))
                        }
                    }
                }

                is PdfOcrJobState.Running -> {
                    val progress = state.progress
                    val statusText = when (progress.stage) {
                        PdfOcrStage.PREPARING -> stringResource(Res.string.ocr_pdf_stage_preparing)
                        PdfOcrStage.RECOGNIZING_PAGES -> {
                            val eta = progress.estimatedSecondsRemaining
                            if (eta != null && eta > 0) {
                                stringResource(
                                    Res.string.ocr_pdf_stage_recognizing_eta,
                                    progress.completedPages,
                                    progress.totalPages,
                                    formatEta(eta),
                                )
                            } else {
                                stringResource(
                                    Res.string.ocr_pdf_stage_recognizing,
                                    progress.completedPages,
                                    progress.totalPages,
                                )
                            }
                        }
                        PdfOcrStage.ASSEMBLING_EPUB -> stringResource(Res.string.ocr_pdf_stage_assembling)
                        PdfOcrStage.DONE -> stringResource(Res.string.ocr_pdf_stage_done, state.title)
                    }
                    Text(state.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (progress.totalPages > 0 && progress.stage == PdfOcrStage.RECOGNIZING_PAGES) {
                        LinearProgressIndicator(
                            progress = { progress.fraction },
                            modifier = Modifier.fillMaxWidth(),
                            drawStopIndicator = {},
                        )
                    } else {
                        MotionLinearProgress(modifier = Modifier.fillMaxWidth())
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onCancel(state.jobId) }) {
                            Text(stringResource(Res.string.ocr_pdf_cancel))
                        }
                    }
                }

                is PdfOcrJobState.Completed -> {
                    Text(
                        text = stringResource(Res.string.ocr_pdf_stage_done, state.title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(Res.string.ocr_pdf_dismiss))
                        }
                    }
                }

                is PdfOcrJobState.Failed -> {
                    Text(state.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (state.cancelled) {
                            stringResource(Res.string.ocr_pdf_stage_cancelled)
                        } else {
                            stringResource(Res.string.ocr_pdf_stage_failed, state.message)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.cancelled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) {
                            Text(stringResource(Res.string.ocr_pdf_dismiss))
                        }
                    }
                }

                PdfOcrJobState.Idle -> Unit
            }
        }
    }
}

/**
 * Settings card displaying installed status, disk usage, resumable downloads, and deletion controls
 * for both NDLOCR-Lite (~157 MB) and Manga OCR (~211 MB) model bundles.
 */
@Composable
fun OcrModelsCard(
    ocrModelStore: OcrModelStore,
    mangaOcrModelStore: MangaOcrModelStore,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val ndlInstalled by ocrModelStore.isInstalled.collectAsState()
    val mangaInstalled by mangaOcrModelStore.isInstalled.collectAsState()

    var ndlDownloading by remember { mutableStateOf(false) }
    var ndlFraction by remember { mutableFloatStateOf(0f) }
    var ndlError by remember { mutableStateOf<String?>(null) }

    var mangaDownloading by remember { mutableStateOf(false) }
    var mangaFraction by remember { mutableFloatStateOf(0f) }
    var mangaError by remember { mutableStateOf<String?>(null) }

    val ndlBytes = remember(ndlInstalled, ndlDownloading) { ocrModelStore.installedBytes() }
    val mangaBytes = remember(mangaInstalled, mangaDownloading) { mangaOcrModelStore.installedBytes() }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(Res.string.ocr_models_title),
                style = MaterialTheme.typography.titleMedium,
            )

            OcrBundleRow(
                title = stringResource(Res.string.ocr_models_ndlocr_title),
                description = stringResource(Res.string.ocr_models_ndlocr_desc),
                installed = ndlInstalled,
                installedBytes = ndlBytes,
                catalogSizeMb = bytesToMbInt(OcrModelCatalog.totalSizeBytes),
                downloading = ndlDownloading,
                fraction = ndlFraction,
                error = ndlError,
                onDownload = {
                    if (ndlDownloading) return@OcrBundleRow
                    ndlError = null
                    ndlDownloading = true
                    ndlFraction = 0f
                    scope.launch {
                        try {
                            ocrModelStore.downloadAll { p ->
                                ndlFraction = p.fraction
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            ndlError = e.message ?: "Download failed"
                        } finally {
                            ndlDownloading = false
                        }
                    }
                },
                onDelete = {
                    if (ndlDownloading) return@OcrBundleRow
                    ndlError = null
                    scope.launch {
                        withContext(Dispatchers.IO) { ocrModelStore.deleteAll() }
                    }
                },
            )

            HorizontalDivider()

            OcrBundleRow(
                title = stringResource(Res.string.ocr_models_manga_title),
                description = stringResource(Res.string.ocr_models_manga_desc),
                installed = mangaInstalled,
                installedBytes = mangaBytes,
                catalogSizeMb = bytesToMbInt(MangaOcrModelCatalog.TOTAL_SIZE_BYTES),
                downloading = mangaDownloading,
                fraction = mangaFraction,
                error = mangaError,
                onDownload = {
                    if (mangaDownloading) return@OcrBundleRow
                    mangaError = null
                    mangaDownloading = true
                    mangaFraction = 0f
                    scope.launch {
                        try {
                            mangaOcrModelStore.downloadAll { p ->
                                mangaFraction = if (p.totalBytes > 0L) {
                                    (p.totalBytesDone.toFloat() / p.totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            mangaError = e.message ?: "Download failed"
                        } finally {
                            mangaDownloading = false
                        }
                    }
                },
                onDelete = {
                    if (mangaDownloading) return@OcrBundleRow
                    mangaError = null
                    scope.launch {
                        withContext(Dispatchers.IO) { mangaOcrModelStore.deleteAll() }
                    }
                },
            )
        }
    }
}

@Composable
private fun OcrBundleRow(
    title: String,
    description: String,
    installed: Boolean,
    installedBytes: Long,
    catalogSizeMb: Int,
    downloading: Boolean,
    fraction: Float,
    error: String?,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                val statusLabel = when {
                    downloading -> stringResource(
                        Res.string.ocr_models_downloading,
                        (fraction * 100f).roundToInt().coerceIn(0, 100),
                    )
                    installed -> stringResource(
                        Res.string.ocr_models_installed,
                        formatMb(installedBytes),
                    )
                    else -> stringResource(Res.string.ocr_models_not_installed, catalogSizeMb)
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (installed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (installed) {
                OutlinedButton(onClick = onDelete, enabled = !downloading) {
                    Text(stringResource(Res.string.ocr_models_delete))
                }
            } else {
                Button(onClick = onDownload, enabled = !downloading) {
                    Text(stringResource(Res.string.ocr_models_download))
                }
            }
        }
        if (downloading) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
        }
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private fun formatEta(seconds: Int): String {
    val safe = seconds.coerceAtLeast(1)
    return if (safe < 60) {
        "${safe}s"
    } else {
        val mins = (safe + 59) / 60
        "${mins}m"
    }
}

private fun formatMb(bytes: Long): String =
    String.format(Locale.ROOT, "%.1f", bytes.toDouble() / 1_000_000.0)

private fun bytesToMbInt(bytes: Long): Int =
    (bytes.toDouble() / 1_000_000.0).roundToInt().coerceAtLeast(1)

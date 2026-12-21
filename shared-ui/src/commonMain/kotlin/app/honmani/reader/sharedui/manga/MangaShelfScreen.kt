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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaSeries
import app.honmani.reader.data.manga.MangaSeriesId
import app.honmani.reader.data.manga.MangaSeriesSummary
import app.honmani.reader.data.manga.MangaWatchedFolder
import app.honmani.reader.data.manga.TachibkPromptCandidate
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.LocalSharedEInk
import app.honmani.reader.sharedui.platform.LocalSharedMotionEnabled
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SHELF_TAG = "Honmani.manga.shelf"

private enum class MangaShelfFilter {
    ON_DEVICE,
    NOT_ON_DEVICE,
}

/**
 * Manga library shelf showing series currently on device vs reading history for series no longer
 * on disk, with watched Mihon/local folder scanning, standalone `.cbz` import, and ahead-only
 * `.tachibk` progress prompts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaShelfScreen(
    onOpenSeries: (String) -> Unit,
    onOpenChapter: (seriesId: String, chapterKey: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val layoutMode = LocalLayoutMode.current
    val motionEnabled = LocalSharedMotionEnabled.current
    val eInk = LocalSharedEInk.current
    val scope = rememberCoroutineScope()

    val store = container.mangaLibraryStore
    val tachibkSync = container.tachibkSync
    val snapshot by store.state.collectAsState()
    val dataDir = remember(store) { store.storeFile.parentFile }

    var filter by rememberSaveable { mutableStateOf(MangaShelfFilter.ON_DEVICE) }
    var busyMessage by remember { mutableStateOf<String?>(null) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showFoldersDialog by remember { mutableStateOf(false) }
    var tachibkCandidate by remember { mutableStateOf<TachibkPromptCandidate?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val activeSeries = remember(snapshot) { store.activeSeries() }
    val notOnDeviceSeries = remember(snapshot) { store.notOnDeviceSeries() }
    val displayedSeries = when (filter) {
        MangaShelfFilter.ON_DEVICE -> activeSeries
        MangaShelfFilter.NOT_ON_DEVICE -> notOnDeviceSeries
    }

    /** Without waiting for the message to go away: the buttons work again right after the scan. */
    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun runFolderScan(folders: List<MangaWatchedFolder>) {
        if (busyMessage != null) return
        if (folders.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar("Add a Mihon or manga folder first.") }
            return
        }
        scope.launch {
            busyMessage = "Scanning folders…"
            try {
                val outcome = scanWatchedFolders(
                    folders = folders,
                    store = store,
                    tachibkSync = tachibkSync,
                    actions = actions,
                )
                if (outcome.tachibkCandidate != null) {
                    tachibkCandidate = outcome.tachibkCandidate
                }
                val note = buildString {
                    append("Scanned ${outcome.foldersScanned} folder")
                    if (outcome.foldersScanned != 1) append("s")
                    append(" · ${outcome.seriesDiscovered} series")
                    if (outcome.unreadableFolders > 0) {
                        append(" (${outcome.unreadableFolders} unreadable)")
                    }
                }
                notify(note)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w(SHELF_TAG, "Manga folder scan failed", e)
                notify("Folder scan failed: ${e.message ?: "unknown error"}")
            } finally {
                busyMessage = null
            }
        }
    }

    fun addMangaFolder() {
        if (busyMessage != null) return
        scope.launch {
            val picked = actions.pickFolder("Select Mihon or manga folder") ?: return@launch
            val folder = withContext(Dispatchers.IO) {
                store.addWatchedFolder(picked.handle, picked.displayName)
            }
            runFolderScan(listOf(folder))
        }
    }

    fun importStandaloneCbz() {
        if (busyMessage != null) return
        scope.launch {
            val picked = actions.pickBookFile(listOf("cbz", "zip")) ?: return@launch
            busyMessage = "Importing ${picked.name}…"
            try {
                val imported = withContext(Dispatchers.IO) {
                    val destDir = dataDir ?: File(".")
                    val cbzFile = (picked.openStream() ?: picked.localFile?.inputStream())?.use { stream ->
                        MangaArchive.importStandaloneCbz(stream, picked.name, destDir)
                    } ?: error("Could not read selected file")
                    val stem = picked.name.substringAfterLast('/').substringAfterLast('\\')
                        .substringBeforeLast('.')
                        .ifBlank { "Manga" }
                    var comicInfo: app.honmani.reader.data.manga.ComicInfo? = null
                    var pageCount = 0
                    val seriesIdHint: String
                    MangaArchive.openArchive(cbzFile).use { src ->
                        comicInfo = src.readComicInfo()
                        pageCount = src.pageCount
                        val effectiveTitle = comicInfo?.series?.takeIf { it.isNotBlank() } ?: stem
                        val matched = store.findSeriesByTitleOrAlt(effectiveTitle, listOf(stem))
                        seriesIdHint = matched?.seriesId ?: MangaSeriesId.of(effectiveTitle)
                        writeStandaloneCoverThumbnail(destDir, seriesIdHint, src)
                    }
                    store.registerStandaloneImport(
                        seriesTitle = stem,
                        chapterTitle = stem,
                        cbzFile = cbzFile,
                        comicInfo = comicInfo,
                        pageCount = pageCount,
                    )
                }
                filter = MangaShelfFilter.ON_DEVICE
                notify("Imported ${imported.title}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w(SHELF_TAG, "Standalone CBZ import failed", e)
                notify("Import failed: ${e.message ?: "could not open archive"}")
            } finally {
                busyMessage = null
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Manga", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (busyMessage != null) {
                            Text(
                                text = busyMessage.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                actions = {
                    // On a phone these two would leave no room for the title.
                    val compact = layoutMode == LayoutMode.Compact
                    if (!compact && snapshot.watchedFolders.isNotEmpty()) {
                        TextButton(
                            onClick = { showFoldersDialog = true },
                            enabled = busyMessage == null,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.List,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Folders (${snapshot.watchedFolders.size})")
                        }
                    }
                    IconButton(
                        onClick = { runFolderScan(snapshot.watchedFolders) },
                        enabled = busyMessage == null && snapshot.watchedFolders.isNotEmpty(),
                    ) {
                        if (busyMessage != null && motionEnabled) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Scan folders",
                            )
                        }
                    }
                    if (!compact) {
                        TextButton(
                            onClick = ::importStandaloneCbz,
                            enabled = busyMessage == null,
                        ) {
                            Text("Import .cbz")
                        }
                    }
                    FilledTonalButton(
                        onClick = ::addMangaFolder,
                        enabled = busyMessage == null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Add folder")
                    }
                    if (compact) {
                        Box {
                            IconButton(onClick = { showMoreMenu = true }, enabled = busyMessage == null) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More")
                            }
                            DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Import .cbz") },
                                    onClick = {
                                        showMoreMenu = false
                                        importStandaloneCbz()
                                    },
                                )
                                if (snapshot.watchedFolders.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Folders (${snapshot.watchedFolders.size})") },
                                        onClick = {
                                            showMoreMenu = false
                                            showFoldersDialog = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            // One-time ahead-only .tachibk progress update banner.
            tachibkCandidate?.let { candidate ->
                TachibkAheadBanner(
                    candidate = candidate,
                    eInk = eInk,
                    onUpdate = {
                        scope.launch {
                            val applied = withContext(Dispatchers.IO) {
                                val count = tachibkSync.applyDiff(candidate.diff)
                                tachibkSync.markPrompted(candidate.fingerprint)
                                count
                            }
                            tachibkCandidate = null
                            snackbarHostState.showSnackbar("Updated $applied chapters from Mihon backup")
                        }
                    },
                    onSkip = {
                        tachibkSync.markPrompted(candidate.fingerprint)
                        tachibkCandidate = null
                    },
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }

            // Segmented filter toggle: On device vs Not on device.
            MangaShelfFilterToggle(
                selected = filter,
                onDeviceCount = activeSeries.size,
                notOnDeviceCount = notOnDeviceSeries.size,
                eInk = eInk,
                onSelect = { filter = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            )

            if (displayedSeries.isEmpty()) {
                MangaShelfEmptyState(
                    filter = filter,
                    hasFolders = snapshot.watchedFolders.isNotEmpty(),
                    onAddFolder = ::addMangaFolder,
                    onImportCbz = ::importStandaloneCbz,
                    onScan = { runFolderScan(snapshot.watchedFolders) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            } else {
                val minCardWidth = if (layoutMode == LayoutMode.Expanded) 180.dp else 156.dp
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = minCardWidth),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    items(displayedSeries, key = { it.seriesId }) { series ->
                        val summary = remember(snapshot, series.seriesId) {
                            store.summary(series.seriesId)
                        }
                        val continueChapter = remember(snapshot, series.seriesId) {
                            store.nextChapterToContinue(series.seriesId)
                        }
                        MangaSeriesShelfCard(
                            series = series,
                            summary = summary,
                            continueChapter = continueChapter,
                            dataDir = dataDir,
                            eInk = eInk,
                            onOpenSeries = { onOpenSeries(series.seriesId) },
                            onContinue = { ch -> onOpenChapter(series.seriesId, ch.canonicalChapterKey) },
                        )
                    }
                }
            }
        }
    }

    if (showFoldersDialog) {
        WatchedFoldersDialog(
            folders = snapshot.watchedFolders,
            onDismiss = { showFoldersDialog = false },
            onAddFolder = {
                showFoldersDialog = false
                addMangaFolder()
            },
            onRemoveFolder = { folder ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        store.removeWatchedFolder(folder.id)
                    }
                    snackbarHostState.showSnackbar(
                        "Removed ${folder.displayName} (reading history kept)",
                    )
                }
            },
        )
    }
}

@Composable
private fun TachibkAheadBanner(
    candidate: TachibkPromptCandidate,
    eInk: Boolean,
    onUpdate: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mangaCount = candidate.diff.matchedSeriesCount
    val chapterCount = candidate.diff.chapterCount
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mihon is further ahead on $mangaCount manga — update progress?",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$chapterCount chapter update${if (chapterCount == 1) "" else "s"} from ${candidate.file.name}. Honmani progress is never rewound.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    )
                }
                IconButton(onClick = onSkip) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Skip",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = onUpdate) {
                    Text("Update")
                }
                OutlinedButton(onClick = onSkip) {
                    Text("Skip")
                }
            }
        }
    }
}

@Composable
private fun MangaShelfFilterToggle(
    selected: MangaShelfFilter,
    onDeviceCount: Int,
    notOnDeviceCount: Int,
    eInk: Boolean,
    onSelect: (MangaShelfFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.padding(4.dp)) {
            FilterSegmentButton(
                label = "On device ($onDeviceCount)",
                selected = selected == MangaShelfFilter.ON_DEVICE,
                eInk = eInk,
                onClick = { onSelect(MangaShelfFilter.ON_DEVICE) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(4.dp))
            FilterSegmentButton(
                label = "Not on device ($notOnDeviceCount)",
                selected = selected == MangaShelfFilter.NOT_ON_DEVICE,
                eInk = eInk,
                onClick = { onSelect(MangaShelfFilter.NOT_ON_DEVICE) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FilterSegmentButton(
    label: String,
    selected: Boolean,
    eInk: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = if (selected && eInk) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimaryContainer)
        } else {
            null
        },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MangaSeriesShelfCard(
    series: MangaSeries,
    summary: MangaSeriesSummary,
    continueChapter: MangaChapter?,
    dataDir: File?,
    eInk: Boolean,
    onOpenSeries: () -> Unit,
    onContinue: (MangaChapter) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSeries),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (eInk) 0.dp else 1.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f),
            ) {
                MangaCoverThumbnail(
                    series = series,
                    dataDir = dataDir,
                    modifier = Modifier.fillMaxSize(),
                )
                series.sourceName?.takeIf { it.isNotBlank() }?.let { source ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = source,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
            ) {
                Text(
                    text = series.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${summary.readCount} read · ${summary.downloadedCount} downloaded",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (continueChapter != null) {
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = { onContinue(continueChapter) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = MangaViewerState.continueLabel(summary, continueChapter),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MangaCoverThumbnail(
    series: MangaSeries,
    dataDir: File?,
    modifier: Modifier = Modifier,
) {
    val coverPath = remember(series.coverThumbPath, series.seriesId, dataDir) {
        val explicit = series.coverThumbPath?.takeIf { File(it).isFile }
        explicit ?: dataDir?.let { mangaCoverFile(it, series.seriesId) }?.takeIf { it.isFile }?.absolutePath
    }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = coverPath) {
        value = if (coverPath == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { decodeImageBitmap(File(coverPath).readBytes()) }.getOrNull()
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = series.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(12.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = series.title.trim().take(2).ifEmpty { "漫" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = series.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MangaShelfEmptyState(
    filter: MangaShelfFilter,
    hasFolders: Boolean,
    onAddFolder: () -> Unit,
    onImportCbz: () -> Unit,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.padding(24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (filter == MangaShelfFilter.ON_DEVICE) {
                Text(
                    text = if (hasFolders) "No downloaded manga found" else "Add your manga folder",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (hasFolders) {
                        "Download chapters in Mihon or place .cbz files in a watched folder, then scan again."
                    } else {
                        "Select your Mihon downloads folder or any local manga folder to read in place without copying files, or import a standalone .cbz."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = onAddFolder) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add manga folder")
                    }
                    if (hasFolders) {
                        OutlinedButton(onClick = onScan) {
                            Text("Scan folders")
                        }
                    } else {
                        OutlinedButton(onClick = onImportCbz) {
                            Text("Import .cbz")
                        }
                    }
                }
            } else {
                Text(
                    text = "No archived reading history yet",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Series whose chapters were removed from disk appear here with full reading history, and return to On device whenever new chapters download.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WatchedFoldersDialog(
    folders: List<MangaWatchedFolder>,
    onDismiss: () -> Unit,
    onAddFolder: () -> Unit,
    onRemoveFolder: (MangaWatchedFolder) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Watched manga folders") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Removing a folder marks its chapters as not on device and clears their OCR cache while permanently keeping your reading history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
                if (folders.isEmpty()) {
                    Text(
                        text = "No folders watched yet.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    for (folder in folders) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                WatchedFolder.pathOf(folder.treeHandle)?.let { path ->
                                    Text(
                                        text = path,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = { onRemoveFolder(folder) }) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Remove folder",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onAddFolder) {
                Text("Add folder")
            }
        },
    )
}

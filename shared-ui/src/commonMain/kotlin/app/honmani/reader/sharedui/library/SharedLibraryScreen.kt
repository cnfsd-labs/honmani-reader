package app.honmani.reader.sharedui.library

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.BoundedInputStream
import app.honmani.reader.data.TooLargeException
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.LibrarySort
import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.data.ocr.computeSha256
import app.honmani.reader.data.ocr.openPdfPageSource
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.ocr.PdfOcrConfirmSheet
import app.honmani.reader.sharedui.ocr.PdfOcrProgressCard
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PickedPlatformFile
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add_book
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_sort
import app.honmani.reader.sharedui.resources.ic_book_file
import app.honmani.reader.sharedui.resources.ic_sort
import app.honmani.reader.sharedui.resources.library_empty_message_files
import app.honmani.reader.sharedui.resources.library_empty_title
import app.honmani.reader.sharedui.resources.library_remove
import app.honmani.reader.sharedui.resources.library_remove_message
import app.honmani.reader.sharedui.resources.library_tab_books
import app.honmani.reader.sharedui.resources.library_tab_manga
import app.honmani.reader.sharedui.resources.nav_library
import app.honmani.reader.sharedui.resources.remove_book_title
import app.honmani.reader.sharedui.theme.ja
import app.honmani.reader.ui.reader.TtuLibraryException
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Which shelf is active in [SharedLibraryScreen] without adding a 5th bottom-bar tab. */
enum class LibraryShelf {
    BOOKS,
    MANGA,
}

/** Pending scanned PDF waiting for user confirmation before OCR conversion starts. */
data class PendingPdfOcr(
    val file: File,
    val displayName: String,
    val sourceHash: String,
    val pageCount: Int,
    val deleteOnDismiss: Boolean = false,
)

/**
 * Shared Books & Manga Library screen.
 *
 * Keeps the 4-tab navigation bar intact by hosting a Books / Manga segmented switcher in the top
 * bar. Renders [mangaShelfContent] when the Manga shelf is selected.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedLibraryScreen(
    onOpenBook: (BookEntity) -> Unit,
    mangaShelfContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    shelf: LibraryShelf = LibraryShelf.BOOKS,
    onShelfChange: (LibraryShelf) -> Unit = {},
    pendingPdf: PendingPdfOcr? = null,
    onPendingPdfChange: (PendingPdfOcr?) -> Unit = {},
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val layoutMode = LocalLayoutMode.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFolderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var localPendingPdf by remember { mutableStateOf<PendingPdfOcr?>(null) }

    var removing by remember { mutableStateOf<BookEntity?>(null) }

    val effectivePendingPdf = pendingPdf ?: localPendingPdf
    fun setPendingPdf(next: PendingPdfOcr?) {
        localPendingPdf = next
        onPendingPdfChange(next)
    }

    val books by container.bookDao.observeAll().collectAsState(initial = emptyList())
    val folders by container.folders.observeAll().collectAsState(initial = emptyList())
    val storedSort by container.appearanceSettings.librarySort.collectAsState()
    val sort = remember(storedSort) { LibrarySort.fromName(storedSort) }
    val ocrState by container.pdfOcrScheduler.state.collectAsState()
    val ocrModelsInstalled by container.ocrModelStore.isInstalled.collectAsState()

    val visibleBooks = remember(books, searchQuery, selectedFolderId, sort) {
        val query = searchQuery.trim().lowercase()
        val filtered = books.filter { book ->
            !book.hidden &&
                (selectedFolderId == null || book.folderId == selectedFolderId) &&
                (query.isEmpty() || book.title.lowercase().contains(query) ||
                    book.author.orEmpty().lowercase().contains(query))
        }
        when (sort) {
            LibrarySort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            // The difficulty orders, set on a phone and restored here, are not offered on this screen.
            LibrarySort.RECENT, LibrarySort.EASIEST, LibrarySort.HARDEST, LibrarySort.BEST_FIT -> filtered
        }
    }

    suspend fun handlePickedFile(picked: PickedPlatformFile) {
        val ext = picked.name.substringAfterLast('.', "").lowercase()
        when (ext) {
            "pdf" -> {
                val staged = withContext(Dispatchers.IO) {
                    val isStagedCopy = picked.localFile == null
                    val file = picked.localFile ?: run {
                        val dir = File(container.booksDir, "pdf-staging").apply { mkdirs() }
                        val temp = File.createTempFile("pdf-stage-", ".pdf", dir)
                        try {
                            val stream = picked.openStream()
                            if (stream == null) {
                                temp.delete()
                                return@withContext null
                            }
                            stream.use { input ->
                                BoundedInputStream(input, MAX_STAGED_PDF_BYTES).use { bounded ->
                                    temp.outputStream().use { out -> bounded.copyTo(out, bufferSize = 64 * 1024) }
                                }
                            }
                            temp
                        } catch (_: TooLargeException) {
                            temp.delete()
                            return@withContext PdfStageOutcome.TooLarge
                        } catch (_: Exception) {
                            temp.delete()
                            return@withContext PdfStageOutcome.Unreadable
                        }
                    }
                    val hash = try {
                        computeSha256(file)
                    } catch (_: Exception) {
                        if (isStagedCopy) file.delete()
                        return@withContext PdfStageOutcome.Unreadable
                    }
                    val existing = container.bookDao.findByHash(hash)
                    if (existing != null) {
                        if (isStagedCopy) file.delete()
                        return@withContext PdfStageOutcome.Duplicate(existing)
                    }
                    val pageCount = runCatching {
                        openPdfPageSource(file).use { it.metadata.pageCount }
                    }.getOrNull()
                    if (pageCount == null || pageCount <= 0) {
                        if (isStagedCopy) file.delete()
                        return@withContext PdfStageOutcome.Unreadable
                    }
                    PdfStageOutcome.Ready(
                        PendingPdfOcr(
                            file = file,
                            displayName = picked.name,
                            sourceHash = hash,
                            pageCount = pageCount,
                            deleteOnDismiss = isStagedCopy,
                        ),
                    )
                }
                when (staged) {
                    null, PdfStageOutcome.Unreadable -> snackbarHostState.showSnackbar("Could not read ${picked.name}.")
                    PdfStageOutcome.TooLarge -> snackbarHostState.showSnackbar("${picked.name} exceeds the maximum file size.")
                    is PdfStageOutcome.Duplicate -> snackbarHostState.showSnackbar("“${staged.book.title}” is already in your library.")
                    is PdfStageOutcome.Ready -> setPendingPdf(staged.pending)
                }
            }

            "cbz" -> {
                val imported = withContext(Dispatchers.IO) {
                    runCatching {
                        val destParent = container.booksDir.parentFile ?: container.booksDir
                        val cbzFile = picked.openStream()?.use { stream ->
                            MangaArchive.importStandaloneCbz(stream, picked.name, destParent)
                        } ?: return@runCatching null
                        val (comicInfo, pageCount) = MangaArchive.openArchive(cbzFile).use { src ->
                            src.readComicInfo() to src.pageCount
                        }
                        val baseTitle = picked.name.substringBeforeLast('.').ifBlank { picked.name }
                        container.mangaLibraryStore.registerStandaloneImport(
                            seriesTitle = comicInfo?.series?.takeIf { it.isNotBlank() } ?: baseTitle,
                            chapterTitle = comicInfo?.title?.takeIf { it.isNotBlank() } ?: baseTitle,
                            cbzFile = cbzFile,
                            comicInfo = comicInfo,
                            pageCount = pageCount,
                        )
                    }.getOrNull()
                }
                if (imported != null) {
                    onShelfChange(LibraryShelf.MANGA)
                    snackbarHostState.showSnackbar("Added “${imported.title}” to Manga.")
                } else {
                    snackbarHostState.showSnackbar("Could not import ${picked.name}.")
                }
            }

            else -> {
                val result = withContext(Dispatchers.IO) {
                    picked.openStream()?.use { stream ->
                        container.bookImporter.import(stream, picked.name)
                    } ?: BookImporter.Result.Unreadable
                }
                val message = when (result) {
                    is BookImporter.Result.Added -> "Added “${result.book.title}”."
                    is BookImporter.Result.AlreadyInLibrary -> "“${result.book.title}” is already in your library."
                    BookImporter.Result.Unsupported -> "${picked.name} is not a supported format."
                    BookImporter.Result.Unreadable -> "Could not read ${picked.name}."
                    BookImporter.Result.CopyProtected -> "${picked.name} is DRM copy-protected."
                    BookImporter.Result.TooLarge -> "${picked.name} exceeds the maximum file size."
                    BookImporter.Result.NoSpace -> "Not enough free storage space."
                }
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    removing?.let { book ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(Res.string.remove_book_title, book.title)) },
            text = { Text(stringResource(Res.string.library_remove_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        removing = null
                        // Finished even if this screen is left meanwhile.
                        container.applicationScope.launch(Dispatchers.Main) {
                            withContext(Dispatchers.IO) {
                                container.bookDao.delete(book.id)
                                container.bookImporter.deleteFiles(book)
                            }
                            try {
                                book.ttuId?.let { container.ttuLibrary.remove(it) }
                            } catch (e: TtuLibraryException) {
                                HonmaniLog.w("Honmani.library", "Removing a book from the reader failed", e)
                            }
                        }
                    },
                ) { Text(stringResource(Res.string.library_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text(stringResource(Res.string.action_cancel)) }
            },
        )
    }

    effectivePendingPdf?.let { pending ->
        PdfOcrConfirmSheet(
            fileName = pending.displayName,
            pageCount = pending.pageCount,
            modelsInstalled = ocrModelsInstalled,
            onDownloadAndStart = {
                container.pdfOcrScheduler.enqueue(
                    pdfFile = pending.file,
                    title = pending.displayName.substringBeforeLast('.'),
                    sourceHash = pending.sourceHash,
                    pageCount = pending.pageCount,
                )
                setPendingPdf(null)
            },
            onStart = {
                container.pdfOcrScheduler.enqueue(
                    pdfFile = pending.file,
                    title = pending.displayName.substringBeforeLast('.'),
                    sourceHash = pending.sourceHash,
                    pageCount = pending.pageCount,
                )
                setPendingPdf(null)
            },
            onDismiss = {
                if (pending.deleteOnDismiss) {
                    scope.launch(Dispatchers.IO) { pending.file.delete() }
                }
                setPendingPdf(null)
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (layoutMode == LayoutMode.Expanded) {
                            Text(stringResource(Res.string.nav_library))
                        }
                        SingleChoiceSegmentedButtonRow {
                            SegmentedButton(
                                selected = shelf == LibraryShelf.BOOKS,
                                onClick = { onShelfChange(LibraryShelf.BOOKS) },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            ) {
                                Text(stringResource(Res.string.library_tab_books))
                            }
                            SegmentedButton(
                                selected = shelf == LibraryShelf.MANGA,
                                onClick = { onShelfChange(LibraryShelf.MANGA) },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            ) {
                                Text(stringResource(Res.string.library_tab_manga))
                            }
                        }
                    }
                },
                actions = {
                    if (shelf == LibraryShelf.BOOKS) {
                        IconButton(onClick = {
                                searchVisible = !searchVisible
                                // A hidden search would still hide books.
                                if (!searchVisible) searchQuery = ""
                            }) {
                            Icon(
                                imageVector = if (searchVisible) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "Search books",
                            )
                        }
                        Box {
                            IconButton(onClick = { sortMenuOpen = true }) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_sort),
                                    contentDescription = stringResource(Res.string.action_sort),
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false },
                            ) {
                                listOf(
                                    LibrarySort.RECENT to "Recently opened",
                                    LibrarySort.TITLE to "Title",
                                ).forEach { (option, label) ->
                                    DropdownMenuItem(
                                        text = { Text(label) },
                                        onClick = {
                                            container.appearanceSettings.setLibrarySort(option.name)
                                            sortMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (shelf == LibraryShelf.BOOKS) {
                FloatingActionButton(
                    onClick = {
                        scope.launch {
                            val picked = actions.pickBookFile(listOf("epub", "txt", "pdf", "cbz"))
                            if (picked != null) handlePickedFile(picked)
                        }
                    },
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(Res.string.action_add_book))
                }
            }
        },
    ) { padding ->
        if (shelf == LibraryShelf.MANGA) {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                mangaShelfContent()
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                if (searchVisible) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        singleLine = true,
                        placeholder = { Text("Search title or author…") },
                    )
                }

                if (folders.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "all") {
                            FilterChip(
                                selected = selectedFolderId == null,
                                onClick = { selectedFolderId = null },
                                label = { Text("All") },
                            )
                        }
                        items(folders, key = { it.id }) { folder ->
                            FilterChip(
                                selected = selectedFolderId == folder.id,
                                onClick = { selectedFolderId = if (selectedFolderId == folder.id) null else folder.id },
                                label = { Text(folder.name) },
                            )
                        }
                    }
                }

                PdfOcrProgressCard(
                    state = ocrState,
                    onCancel = container.pdfOcrScheduler::cancel,
                    onDismiss = container.pdfOcrScheduler::dismissFinished,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                if (visibleBooks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(Res.string.library_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = stringResource(Res.string.library_empty_message_files),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    val columns = if (layoutMode == LayoutMode.Expanded) {
                        GridCells.Adaptive(minSize = 156.dp)
                    } else {
                        GridCells.Fixed(2)
                    }
                    LazyVerticalGrid(
                        columns = columns,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(visibleBooks, key = { it.id }) { book ->
                            BookGridCard(
                                book = book,
                                coverFile = container.bookImporter.coverFile(book),
                                onOpen = { onOpenBook(book) },
                                onResetProgress = {
                                    scope.launch {
                                        container.bookDao.clearProgress(book.id)
                                        // The reader page is only for the main thread.
                                        try {
                                            book.ttuId?.let { container.ttuLibrary.resetProgress(it) }
                                        } catch (e: TtuLibraryException) {
                                            HonmaniLog.w("Honmani.library", "Resetting the reader's position failed", e)
                                        }
                                    }
                                },
                                onRemove = { removing = book },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookGridCard(
    book: BookEntity,
    coverFile: File?,
    onOpen: () -> Unit,
    onResetProgress: () -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val coverBitmap by produceState<ImageBitmap?>(initialValue = null, coverFile) {
        value = withContext(Dispatchers.IO) {
            coverFile?.takeIf { it.isFile }?.let { file ->
                runCatching { decodeImageBitmap(file.readBytes()) }.getOrNull()
            }
        }
    }
    val pct = (book.progress * 100f).roundToInt().coerceIn(0, 100)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.70f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (coverBitmap != null) {
                    Image(
                        bitmap = coverBitmap!!,
                        contentDescription = book.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painter = painterResource(Res.drawable.ic_book_file),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp),
                    )
                }
                Box(modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                        modifier = Modifier.size(32.dp),
                    ) {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Book options",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Reset progress") },
                            onClick = {
                                menuOpen = false
                                onResetProgress()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Remove") },
                            onClick = {
                                menuOpen = false
                                onRemove()
                            },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall.ja(),
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = book.author?.takeIf { it.isNotBlank() } ?: " ",
                    style = MaterialTheme.typography.bodySmall.ja(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    minLines = 1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                LinearProgressIndicator(
                    progress = { book.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    drawStopIndicator = {},
                )
                Text(
                    text = if (book.finishedAt != null) "Finished" else "$pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val MAX_STAGED_PDF_BYTES = 512L * 1024L * 1024L

private sealed interface PdfStageOutcome {
    data class Ready(val pending: PendingPdfOcr) : PdfStageOutcome
    data class Duplicate(val book: BookEntity) : PdfStageOutcome
    data object TooLarge : PdfStageOutcome
    data object Unreadable : PdfStageOutcome
}

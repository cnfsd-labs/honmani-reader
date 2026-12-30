package app.honmani.reader.ui.library

import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.ui.reader.OpenTiming
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import app.honmani.reader.data.library.SeriesTitle
import app.honmani.reader.data.settings.ShelfStacks
import app.honmani.reader.data.opds.OpdsCheck
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.BoundedInputStream
import app.honmani.reader.data.backup.WaitingBook
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.library.BookDao
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookSource
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.FolderEntity
import app.honmani.reader.data.library.FolderResult
import app.honmani.reader.data.library.Folders
import app.honmani.reader.data.library.LibraryExporter
import app.honmani.reader.data.library.RemovedBookEntity
import app.honmani.reader.data.library.SampleBook
import app.honmani.reader.data.library.TreeWalker
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.data.library.WatchedFolderScan
import app.honmani.reader.data.library.bookFileName
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.ocr.computeSha256
import app.honmani.reader.data.ocr.openPdfPageSource
import app.honmani.reader.data.opds.AutoImportStatus
import app.honmani.reader.data.settings.LibraryFolderView
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.FinishedBooks
import app.honmani.reader.data.stats.ReadingStats
import app.honmani.reader.data.sync.SyncQuestion
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.lookup.Romaji
import app.honmani.reader.lookup.TextReading
import app.honmani.reader.readaloud.AudiobookExportResult
import app.honmani.reader.readaloud.LibraryAudiobooks
import app.honmani.reader.sharedui.manga.importMangaFile
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.shared_text_title
import app.honmani.reader.sharedui.resources.sync_continued
import app.honmani.reader.ui.reader.TtuBook
import app.honmani.reader.ui.reader.TtuLibrary
import app.honmani.reader.ui.reader.TtuLibraryException
import app.honmani.reader.ui.review.ReadNext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Immutable (the cover [File] included), so a list update recomposes only the cards whose book
 * changed, not every card on screen.
 */
@Immutable
data class LibraryBook(
    val id: Long,
    val title: String,
    val author: String?,
    val cover: File?,
    /** Reading progress, 0 to 1. */
    val progress: Float,
    val status: ReadingStatus = ReadingStatus.of(progress, finishedAt = null),
    val hidden: Boolean = false,
    /** Identifies the book's file, and with it its difficulty grade. */
    val contentHash: String = "",
    val format: BookFormat = BookFormat.EPUB,
    /** The folder the book is in; null for none. */
    val folderId: Long? = null,
    val addedAt: Long = 0,
    val lastOpenedAt: Long? = null,
)

/** A folder with the books in it (not counting hidden ones). */
data class LibraryFolder(val id: Long, val name: String, val count: Int)

data class LibraryUiState(
    /** The books shown (after filter and search); null until the library has loaded. */
    val books: List<LibraryBook>? = null,
    /** [books] as they stand on the shelf: some together as one stacked cover. */
    val items: List<ShelfItem> = books.orEmpty().map(ShelfItem::Single),
    /** The stack whose books are shown instead of the shelf. */
    val openStack: ShelfItem.Stack? = null,
    val stacks: ShelfStacks = ShelfStacks.OFF,
    /** How many series the reader took apart. */
    val seriesApart: Int = 0,
    /** All books in the library, before filter and search. */
    val totalBooks: Int = 0,
    /** The folders, by name; empty until the reader makes one, and then the library shows no folder UI. */
    val folders: List<LibraryFolder> = emptyList(),
    /** Only books in this folder; null for all. */
    val folderId: Long? = null,
    /** The row of folder chips is open (it stays closed, and the chosen folder shows as one chip, otherwise). */
    val foldersOpen: Boolean = false,
    /** How many books (not hidden, in the chosen folder) have each status, for the filter buttons. */
    val counts: Map<ReadingStatus, Int> = emptyMap(),
    /** Only books with this status; null for all. */
    val filter: ReadingStatus? = null,
    /** Showing the hidden books (and only those) instead of the library. */
    val showHidden: Boolean = false,
    val hiddenCount: Int = 0,
    /** Finished books stay off the shelf (a remembered choice); the finished filter and a search still show them. */
    val hideFinished: Boolean = false,
    /** How many are left out of [books] for that reason. */
    val finishedLeftOut: Int = 0,
    /** The book read last, if the reader is still reading it, even with the bubble swiped away: Review offers it. */
    val lastBook: LibraryBook? = null,
    /** [lastBook] unless its bubble was swiped away: offered as "Continue reading". */
    val continueBook: LibraryBook? = null,
    /** The last session of [continueBook] played its audiobook, which is still there: the bubble says "Continue listening". */
    val continueListening: Boolean = false,
    val query: String = "",
    val sort: LibrarySort = LibrarySort.RECENT,
    /** The reader's skill, once there is one: for [LibrarySort.BEST_FIT]. */
    val skill: Int? = null,
    /** Name of the file being added, if any. */
    val adding: String? = null,
    /** The book being opened, if any. */
    val opening: Long? = null,
    /** A folder import or the library export that is running, if any. */
    val batch: BatchProgress? = null,
)

/** A running folder import or library export: [total] is null while the folder is still searched. */
data class BatchProgress(
    val exporting: Boolean,
    val done: Int = 0,
    val total: Int? = null,
    val current: String = "",
)

/** Something to tell the user once, as a snackbar. */
sealed interface LibraryNotice {
    data class AlreadyInLibrary(val title: String) : LibraryNotice

    data class Unsupported(val fileName: String) : LibraryNotice

    data class Unreadable(val fileName: String) : LibraryNotice

    data class CopyProtected(val fileName: String) : LibraryNotice

    data class TooLarge(val fileName: String, val limit: Long = BookImporter.MAX_BOOK_BYTES) : LibraryNotice
    data class NoSpace(val fileName: String) : LibraryNotice

    /** Progress could not be reset; [bookId] lets the snackbar offer a retry. */
    data class ResetFailed(val title: String, val bookId: Long? = null) : LibraryNotice

    /** ッツ Ebook Reader could not import or open the book. */
    data class ReaderFailed(val title: String, val bookId: Long? = null) : LibraryNotice

    data class CopySaved(val title: String) : LibraryNotice

    /**
     * Picked files became books ([count] of them, none that were in the library already). A new book is
     * unread, so it sits behind every opened one: the snackbar offers to show the last added, [lastId].
     */
    data class BooksAdded(val count: Int, val lastTitle: String, val lastId: Long) : LibraryNotice

    /** Due words in review read in the book just closed, which count as reviewed. */
    data class PassedWhileReading(val count: Int) : LibraryNotice

    data class CopyFailed(val title: String) : LibraryNotice

    /** The watched folder had new books ([imported] added, [failed] unreadable); sent only if there were any. */
    data class WatchedFolderAdded(val imported: Int, val failed: Int) : LibraryNotice

    /** The reader asked to look for new books everywhere ([added] found); what could not be looked at. */
    data class Refreshed(
        val added: Int,
        val serverFailed: Boolean = false,
        val waitingForWifi: Boolean = false,
        val folderFailed: Boolean = false,
        val syncFailed: Boolean = false,
        /** Files in the folder that are no readable books. */
        val unreadable: Int = 0,
        /** Books whose title or author was changed on a server. */
        val renamed: Int = 0,
    ) : LibraryNotice

    /** A folder import ended ([stopped]: cancelled; [incomplete]: too many files or too deep). */
    data class FolderImported(
        val imported: Int,
        val duplicates: Int,
        val failed: Int,
        val stopped: Boolean,
        val incomplete: Boolean,
    ) : LibraryNotice

    /** The library export ended. */
    data class LibraryExported(val exported: Int, val failed: Int, val stopped: Boolean) : LibraryNotice

    /** The chosen folder holds no EPUB or text file. */
    data object NoBooksInFolder : LibraryNotice

    /** The library has no book to export. */
    data object NothingToExport : LibraryNotice

    /** Shared or pasted text had nothing to read. */
    data object TextEmpty : LibraryNotice

    /** Shared or pasted text is longer than [SharedText.MAX_BYTES]. */
    data object TextTooLarge : LibraryNotice

    /** The chosen folder cannot be read or written. */
    data object FolderUnusable : LibraryNotice

    /** "Mark as finished" was done (the end card closed); Undo puts back [previousFinishedAt]. */
    data class MarkedFinished(val title: String, val bookId: Long, val previousFinishedAt: Long?) : LibraryNotice

    /**
     * Several books were marked finished at once (no end cards); Undo puts back each one's
     * [previous] finished time (book id to time, null: not finished before).
     */
    data class MarkedFinishedBooks(val previous: Map<Long, Long?>) : LibraryNotice

    /** An audiobook export ended with [result]. */
    data class AudiobookExport(val title: String, val result: AudiobookExportResult) : LibraryNotice

    /** A standalone `.cbz` archive was imported into the Manga shelf. */
    data class MangaImported(val title: String) : LibraryNotice
}

/** A scanned PDF inspected and waiting for user confirmation before starting NDLOCR-Lite. */
data class PendingPdfOcr(
    val file: File,
    val fileName: String,
    val title: String,
    val sourceHash: String,
    val pageCount: Int,
)

/** The reader's skill; not [known] while it is still being worked out. */
private data class SkillNow(val skill: Int?, val known: Boolean)

/** The books, in [sort] order as [books], and what their order depends on. */
private data class Ordering(
    val entities: List<BookEntity>,
    val books: List<LibraryBook>,
    val sort: LibrarySort,
    val skill: Int?,
    val dismissedContinue: String?,
    val series: Map<Long, SeriesTitle.Part>,
)

/** What a finished review offers next, from the library's state; null while it is still loading. */
fun LibraryUiState.readNext(): ReadNext? {
    val last = lastBook
    return when {
        last != null -> ReadNext.Continue(last.id, last.title)
        books == null -> null
        totalBooks == 0 -> ReadNext.Sample
        else -> ReadNext.Library
    }
}

/** The window's reader, for the desktop: the page is a window of its own there, laid out before a book opens in it. */
interface ReaderStage {
    fun show(book: BookEntity)

    /** Opens ttu's book [ttuId] once the page has its size; throws [TtuLibraryException] if it can't. */
    suspend fun open(ttuId: Long)

    /** The book did not open: back to where the reader was. */
    fun failed()
}

/** Which books the library shows: one folder and one reading status (or all), or the hidden ones. */
/** What decides which books are shown, beside the search. */
private data class ShelfView(val shelf: Shelf, val folders: List<FolderEntity>, val open: Boolean, val hideFinished: Boolean, val stacking: Pair<ShelfStacks, Set<String>>)

private data class Shelf(val status: ReadingStatus? = null, val hidden: Boolean = false, val folderId: Long? = null, val stack: String? = null)

class LibraryViewModel(
    private val dao: BookDao,
    private val importer: BookImporter,
    private val ttu: TtuLibrary,
    private val openFile: (String) -> PickedFile?,
    private val now: () -> Long = System::currentTimeMillis,
    /** Due words passed while reading since the last book closed, counting again from 0. */
    private val takePassedWhileReading: () -> Int = { 0 },
    /** What the automatic import from book servers is doing, if it runs. */
    val autoImport: StateFlow<AutoImportStatus?> = MutableStateFlow(null),
    /** Ends the running automatic import. */
    private val cancelAutoImport: () -> Unit = {},
    /** How a title reads in kana (with the dictionary), for romaji search. */
    private val reading: suspend (String) -> String = { it },
    /** A sample book that comes with the app. */
    private val openSample: (SampleBook) -> PickedFile? = { null },
    /**
     * Takes a newer reading position from progress sync before the book (ttu id) opens, asking
     * (true: go to the other device's place) when it is further back.
     */
    private val syncPosition: suspend (BookEntity, Long, suspend (SyncQuestion) -> Boolean) -> Unit = { _, _, _ -> },
    /** Book grades by content hash, for sorting by difficulty. */
    private val grades: Flow<Map<String, StoredDifficulty>> = flowOf(emptyMap()),
    /** The chosen order (a [LibrarySort] name) and where a new choice is kept. */
    private val sortName: Flow<String?> = flowOf(null),
    private val saveSort: (String) -> Unit = {},
    /** Whether finished books stay off the shelf, and where that is kept. */
    private val hideFinished: Flow<Boolean> = flowOf(false),
    private val saveHideFinished: (Boolean) -> Unit = {},
    /** What stands together as one cover, the series the reader took apart, and where both are kept. */
    private val stacks: Flow<ShelfStacks> = flowOf(ShelfStacks.OFF),
    private val saveStacks: (ShelfStacks) -> Unit = {},
    private val seriesApart: Flow<Set<String>> = flowOf(emptySet()),
    private val saveSeriesApart: (Set<String>) -> Unit = {},
    /** The reader's skill (`Skill.estimate`), for [LibrarySort.BEST_FIT]. */
    private val skill: Flow<Int?> = flowOf(null),
    /** The "Continue reading" bubble swiped away ([continueKey]), and where that is kept. */
    private val dismissedContinue: Flow<String?> = flowOf(null),
    private val saveDismissedContinue: (String) -> Unit = {},
    /** Writes a book's file to a document the reader picked (a content URI). */
    private val writeDocument: suspend (File, String) -> Unit = { _, _ -> },
    /**
     * Drops what was worked out for a removed book (grade, words, a restored position waiting for
     * it), by content hash; the statistics, lookups and saved words stay. Off the main thread.
     */
    private val forgetDerivedData: suspend (String) -> Unit = {},
    /** Drops a restored position still waiting for a book (by content hash) that starts over. Off the main thread. */
    private val forgetRestoredPosition: suspend (String) -> Unit = {},
    /** Keeps a finished book that is removed, so the "books finished" counts don't drop. */
    private val recordFinished: suspend (FinishedBookEntity) -> Unit = {},
    /** Deletes a book's reading statistics (its reading days, by book id) and its finished record (by content hash). */
    private val forgetStatistics: suspend (bookId: Long, contentHash: String) -> Unit = { _, _ -> },
    /** The book goes but its statistics stay: they keep its content hash as their name in sync files. */
    private val keepStatistics: (bookId: Long, contentHash: String) -> Unit = { _, _ -> },
    /** Deletes the reader's named bookmarks in a removed book (by content hash). */
    private val forgetBookmarks: suspend (contentHash: String) -> Unit = {},
    /** Deletes the highlights in a removed book (by content hash). */
    private val forgetHighlights: suspend (contentHash: String) -> Unit = {},
    /** Deletes the Read aloud pronunciations of a removed book (by content hash). */
    private val forgetPronunciations: suspend (contentHash: String) -> Unit = {},
    /** The reader's folders; null: no folders. */
    private val folders: Folders? = null,
    /** Opens a folder the user picked (a tree address) for the folder import. */
    private val openTree: (String) -> DocumentTree? = { null },
    /** Keeps the chosen folder and the open folder row over a restart; null: kept in memory only. */
    private val folderView: LibraryFolderView? = null,
    /** The folder looked at for new books when the library opens; null: none. */
    private val watchedFolder: WatchedFolder? = null,
    /** Looks for new books on the book servers now; null: the reader stopped it. */
    private val checkServers: suspend () -> OpdsCheck? = { OpdsCheck() },
    /** Sends reading positions still waiting for progress sync; false if the server can't be reached. */
    private val sendProgress: suspend () -> Boolean = { true },
    /** Whether a server or a sync account is set up, so [refresh] has something to do. */
    private val hasServers: Flow<Boolean> = flowOf(false),
    /** The title of a shared or pasted text that has none of its own, by default with today's date. */
    private val textTitle: () -> String = { "Shared text" },
    /** Exports and continues audiobooks; null: the app has none. */
    private val audiobooks: LibraryAudiobooks? = null,
    /** What the end card tells about a book (by id): time read, lookups, words saved. */
    private val finishFacts: (bookId: Long) -> Flow<FinishFacts> = { flowOf(FinishFacts()) },
    /** "Export library", shared with Settings; null: no export. */
    private val exporter: LibraryExporter? = null,
    /** Keeps a waiting or shown end card through Android killing the app in the background. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
    /** Staging directory for picked/opened PDFs awaiting OCR confirmation; null disables PDF OCR import. */
    private val pdfPendingDir: File? = null,
    /** Decoupled manga store for standalone `.cbz` imports; null disables CBZ routing. */
    private val mangaLibraryStore: MangaLibraryStore? = null,
    /** App files directory for standalone `.cbz` imports and manga cover thumbnails. */
    private val mangaImportsDir: File? = null,
    /** False: the reader page gets a new book when it is first opened ([BookAdder]). */
    readerTakesNewBooks: Boolean = true,
) : ViewModel() {
    private val adding = MutableStateFlow<String?>(null)
    private val opening = MutableStateFlow<Long?>(null)
    private val batch = MutableStateFlow<BatchProgress?>(null)
    private var batchJob: Job? = null

    /** The folder import, or else an export (perhaps started in Settings). */
    private val shownBatch = combine(batch, exporter?.progress ?: flowOf(null)) { batch, export ->
        batch ?: export?.let { BatchProgress(exporting = true, done = it.done, total = it.total, current = it.current) }
    }
    private var watchJob: Job? = null
    private val shelf = MutableStateFlow(Shelf(folderId = folderView?.chosen))
    private val foldersOpen = MutableStateFlow(folderView?.open ?: false)
    private val folderList = folders?.observeAll() ?: flowOf(emptyList())

    private val query = MutableStateFlow("")

    /** Readings of title and author by book id, worked out when a romaji search starts. */
    private val readings = MutableStateFlow<Map<Long, String>>(emptyMap())
    private val searchTerms = combine(query, readings) { query, readings -> query to readings }
    private val addMutex = Mutex()
    private val adder = BookAdder(dao, importer, ttu, readerTakesNewBooks)

    /** Latest books by id from [BookDao.observeAll], so [open] avoids an extra SQLite round-trip. */
    @Volatile
    private var entitiesById: Map<Long, BookEntity> = emptyMap()
    private val _syncQuestion = MutableStateFlow<Pair<SyncQuestion, CompletableDeferred<Boolean>>?>(null)

    /** Progress sync asks where to continue the book being opened; answered with [answerSync]. */
    val syncQuestion: StateFlow<SyncQuestion?> =
        _syncQuestion.map { it?.first }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val _notices = Channel<LibraryNotice>(Channel.BUFFERED)

    private val _finishCard = MutableStateFlow<FinishCard?>(null)

    /** The end card of a book that just became finished; null: none. */
    val finishCard: StateFlow<FinishCard?> = _finishCard

    private val _finishCardComing = MutableStateFlow(false)

    /** A book read to its end was closed and its card is being worked out: other celebrations wait for it. */
    val finishCardComing: StateFlow<Boolean> = _finishCardComing

    private val _pendingPdfOcr = MutableStateFlow<PendingPdfOcr?>(null)

    /** A picked/opened PDF waiting for the user to confirm OCR conversion; null: none. */
    val pendingPdfOcr: StateFlow<PendingPdfOcr?> = _pendingPdfOcr

    private val _mangaImported = Channel<Unit>(Channel.BUFFERED)

    /** Emits whenever a standalone `.cbz` is imported so the Library switches to the Manga shelf. */
    val mangaImported: Flow<Unit> = _mangaImported.receiveAsFlow()

    /** Dismisses the pending PDF OCR confirmation prompt, optionally deleting the staged copy. */
    fun dismissPendingPdfOcr(deleteFile: Boolean = true) {
        val pending = _pendingPdfOcr.value ?: return
        _pendingPdfOcr.value = null
        if (deleteFile) {
            viewModelScope.launch(Dispatchers.IO) { runCatching { pending.file.delete() } }
        }
    }

    /** A book read to its end in the reader (by id), whose end card waits until the book is closed. */
    private var reachedEnd: Long?
        get() = savedState[REACHED_END]
        set(value) { savedState[REACHED_END] = value }

    /** A book was closed: how many due words passed while reading it, if any; the end card of a book read to its end. */
    fun bookClosed() {
        val passed = takePassedWhileReading()
        if (passed > 0) _notices.trySend(LibraryNotice.PassedWhileReading(passed))
        reachedEnd?.let { id ->
            reachedEnd = null
            _finishCardComing.value = true
            viewModelScope.launch {
                try {
                    showFinishCard(id, marked = false, previousFinishedAt = null)
                } finally {
                    _finishCardComing.value = false
                }
            }
        }
    }

    fun finishFacts(bookId: Long): Flow<FinishFacts> = finishFacts.invoke(bookId)

    private suspend fun showFinishCard(id: Long, marked: Boolean, previousFinishedAt: Long?) {
        val book = dao.find(id) ?: return
        val graded = grades.first()
        val next = NextBook.choose(dao.observeAll().first().map(::toLibraryBook), id, skill.first()) {
            graded[it.contentHash]?.difficulty?.score?.takeIf { score -> score > 0 }
        }
        _finishCard.value = FinishCard(book.id, book.title, next, marked, previousFinishedAt, toLibraryBook(book))
        savedState[SHOWN_CARD] = longArrayOf(book.id, if (marked) 1 else 0, previousFinishedAt ?: -1)
    }

    /** Closes the end card, opening the suggested book if [openNext]; after a "Mark as finished" without it, Undo is offered. */
    fun closeFinishCard(openNext: Boolean) {
        val card = _finishCard.value ?: return
        _finishCard.value = null
        savedState.remove<LongArray>(SHOWN_CARD)
        val next = card.next
        if (openNext && next != null) {
            open(next.id)
        } else if (card.marked) {
            _notices.trySend(LibraryNotice.MarkedFinished(card.title, card.bookId, card.previousFinishedAt))
        }
    }

    /** Takes back a "Mark as finished": "finished" is as before; the reading position never changed. */
    fun undoFinished(id: Long, previousFinishedAt: Long?) {
        viewModelScope.launch { dao.restoreFinished(id, previousFinishedAt) }
    }

    /**
     * Marks the selected books finished, without end cards; books already finished keep their date.
     * One notice offers Undo for all of them.
     */
    fun markFinished(ids: Collection<Long>) {
        viewModelScope.launch {
            val previous = LinkedHashMap<Long, Long?>()
            for (id in ids) {
                val book = dao.find(id) ?: continue
                if (book.finishedAt != null) continue
                previous[id] = null
                dao.setFinished(id, now())
            }
            if (previous.isNotEmpty()) _notices.trySend(LibraryNotice.MarkedFinishedBooks(previous))
        }
    }

    /** Takes back a batch "Mark as finished" ([LibraryNotice.MarkedFinishedBooks]). */
    fun undoFinished(previous: Map<Long, Long?>) {
        viewModelScope.launch { for ((id, finishedAt) in previous) dao.restoreFinished(id, finishedAt) }
    }
    val notices: Flow<LibraryNotice> = _notices.receiveAsFlow()

    val uiState: StateFlow<LibraryUiState> =
        combine(
            // Each change to any book (progress while reading, a grade) maps and sorts them all:
            // off the main thread. The search below stays on it: the search field shows its query.
            // Working out the skill takes most of a second: the shelf shows without it, unless its
            // order depends on it (the books would jump around).
            combine(
                dao.observeAll(),
                grades,
                sortName,
                skill.map { SkillNow(it, known = true) }.onStart { emit(SkillNow(null, known = false)) },
                dismissedContinue,
            ) { entities, grades, sortName, (skill, known), dismissed ->
                val sort = LibrarySort.fromName(sortName)
                if (sort == LibrarySort.BEST_FIT && !known) return@combine null
                val books = sort.apply(entities.map(::toLibraryBook), skill) { book ->
                    grades[book.contentHash]?.difficulty?.score?.takeIf { it > 0 }
                }
                Ordering(entities, books, sort, skill, dismissed, seriesOf(entities))
            }.filterNotNull().flowOn(Dispatchers.Default),
            combine(adding, shownBatch) { adding, batch -> adding to batch },
            opening,
            combine(shelf, folderList, foldersOpen, hideFinished, combine(stacks, seriesApart, ::Pair), ::ShelfView),
            searchTerms,
        ) { (entities, books, sort, skill, dismissed, series), (adding, batch), opening, (shelf, folders, open, hideFinished, stacking), terms ->
            val (query, readings) = terms
            val (hidden, shown) = books.partition { it.hidden }
            // A folder that is gone (deleted) shows all books again.
            val folderId = shelf.folderId?.takeIf { id -> folders.any { it.id == id } }
            val inFolder = if (folderId == null) shown else shown.filter { it.folderId == folderId }
            // A search looks at every book.
            val leaveOut = hideFinished && !shelf.hidden && shelf.status == null && query.isBlank()
            val onShelf = when {
                shelf.hidden -> hidden
                shelf.status == null -> if (leaveOut) inFolder.filter { it.status != ReadingStatus.FINISHED } else inFolder
                else -> inFolder.filter { it.status == shelf.status }
            }
            // Stacks are for looking around; a filter or a search is after single books.
            val (stacks, apart) = stacking
            val browsing = !shelf.hidden && shelf.status == null && query.isBlank()
            val shelves = if (!browsing) null else BookStacks.of(
                inFolder, if (folderId == null) folders.associate { it.id to it.name } else emptyMap(), series, stacks, apart,
            )
            val openStack = shelf.stack?.let { key -> shelves?.firstNotNullOfOrNull { item -> (item as? ShelfItem.Stack)?.takeIf { it.key == key } } }
            val items = when {
                shelves == null -> onShelf.filter { LibrarySearch.matches(it, query, readings[it.id]) }.map(ShelfItem::Single)
                openStack != null -> openStack.books.map(ShelfItem::Single)
                // A series being read keeps its finished volumes; it goes once all are.
                leaveOut -> shelves.filterNot { item -> item.books.all { it.status == ReadingStatus.FINISHED } }
                else -> shelves
            }
            val inFolders = shown.groupingBy { it.folderId }.eachCount()
            val last = entities.filter { !it.hidden && it.lastOpenedAt != null }.maxByOrNull { it.lastOpenedAt!! }
            val lastBook = last?.let(::toLibraryBook)?.takeIf { it.status != ReadingStatus.FINISHED }
            LibraryUiState(
                books = items.flatMap { it.books },
                items = items,
                openStack = openStack,
                stacks = stacks,
                seriesApart = apart.size,
                totalBooks = books.size,
                folders = folders.map { LibraryFolder(it.id, it.name, inFolders[it.id] ?: 0) },
                folderId = folderId,
                foldersOpen = open,
                counts = inFolder.groupingBy { it.status }.eachCount(),
                filter = shelf.status,
                showHidden = shelf.hidden,
                hiddenCount = hidden.size,
                hideFinished = hideFinished,
                finishedLeftOut = if (leaveOut && openStack == null) inFolder.size - items.sumOf { it.books.size } else 0,
                lastBook = lastBook,
                continueBook = lastBook?.takeIf { continueKey(last!!) != dismissed },
                query = query,
                sort = sort,
                skill = skill,
                adding = adding,
                opening = opening,
                batch = batch,
            )
        }.let { base ->
            combine(base, audiobooks?.changes ?: flowOf(0)) { state, _ ->
                state.copy(continueListening = state.continueBook?.let { audiobooks?.continueListening(it.contentHash) } == true)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        // An end card that was showing when Android killed the app comes back.
        savedState.get<LongArray>(SHOWN_CARD)?.let { (id, marked, previous) ->
            viewModelScope.launch { showFinishCard(id, marked == 1L, previous.takeIf { it >= 0 }) }
        }
        // How an export started in the Library ended, once, by whichever Library shows it first.
        exporter?.let { exporter ->
            viewModelScope.launch {
                exporter.notice.collect {
                    val notice = when (val result = exporter.takeNotice()) {
                        is LibraryExporter.Result.Exported ->
                            LibraryNotice.LibraryExported(result.exported, result.failed, result.stopped)
                        LibraryExporter.Result.NothingToExport -> LibraryNotice.NothingToExport
                        LibraryExporter.Result.FolderUnusable -> LibraryNotice.FolderUnusable
                        null -> null
                    }
                    notice?.let { _notices.send(it) }
                }
            }
        }
        // The hidden shelf closes when its last book is unhidden or removed.
        viewModelScope.launch {
            dao.observeAll().collect { books ->
                entitiesById = books.associateBy { it.id }
                if (shelf.value.hidden && books.none { it.hidden }) shelf.value = shelf.value.copy(hidden = false)
            }
        }
        viewModelScope.launch {
            folderList.collect { all ->
                // The chosen folder was deleted: back to all books.
                val chosen = shelf.value.folderId
                if (chosen != null && all.none { it.id == chosen }) selectFolder(null)
            }
        }
        viewModelScope.launch {
            ttu.progress.collect { books ->
                dao.setProgressByTtuIds(books.associate { it.id to it.progress })
            }
        }
        viewModelScope.launch {
            ttu.finished.collect { ttuId ->
                val before = dao.findByTtuId(ttuId)
                dao.setFinishedByTtuId(ttuId, now())
                // Only the moment a book becomes finished gets an end card, once it is closed.
                if (before != null && before.finishedAt == null) reachedEnd = before.id
            }
        }
    }

    /** Adds the picked files one after another, and hands each new book to the reader. */
    fun add(uris: List<String>) {
        viewModelScope.launch {
            val added = ArrayList<BookEntity>()
            for (uri in uris) addMutex.withLock { addOne(uri, added) }
            added.lastOrNull()?.let { _notices.send(LibraryNotice.BooksAdded(added.size, it.title, it.id)) }
        }
    }

    /**
     * Brings book [id] (just added: unread, in no folder) into view: a status filter, a folder or a
     * search that would hide it is left; nothing changes while it is shown already.
     */
    fun showBook(id: Long) {
        if (uiState.value.books?.any { it.id == id } == true) return
        shelf.value = Shelf()
        folderView?.chosen = null
        query.value = ""
    }

    /**
     * Adds books another app opened or shared with Honmani; a single one is opened as well (also
     * if it is in the library already), as "Open with" asks for.
     */
    fun addOpened(uris: List<String>) {
        viewModelScope.launch {
            val books = uris.map { uri -> addMutex.withLock { addOne(uri) } }
            books.singleOrNull()?.let { openWhenFree(it.id) }
        }
    }

    /**
     * Adds [text] (shared or pasted) as a text book titled [title], or after its first line if
     * that is null, and opens it (also if it is in the library already).
     */
    fun addText(text: String?, title: String?) {
        viewModelScope.launch {
            when (val prepared = SharedText.prepare(text, title, textTitle())) {
                SharedText.Prepared.Empty -> _notices.send(LibraryNotice.TextEmpty)
                SharedText.Prepared.TooLarge -> _notices.send(LibraryNotice.TextTooLarge)
                is SharedText.Prepared.Ready -> addAndOpen(prepared.fileName, prepared.bytes)
            }
        }
    }

    /**
     * Adds a file the app downloaded (a free book from the catalogue) as if it had been picked,
     * named [fileName], and opens the book (also if it is in the library already, which is told).
     */
    fun addDownloaded(fileName: String, bytes: ByteArray) {
        viewModelScope.launch { addAndOpen(fileName, bytes) }
    }

    private suspend fun addAndOpen(fileName: String, bytes: ByteArray) {
        val book = addMutex.withLock { add(PickedFile(fileName, ByteArrayInputStream(bytes))) }
        book?.let { openWhenFree(it.id) }
    }

    /** Adds a sample book and opens it (also if it is in the library already). */
    fun addSample(sample: SampleBook = SampleBook.FIRST) {
        viewModelScope.launch {
            val book = addMutex.withLock {
                val picked = withContext(Dispatchers.IO) { openSample(sample) } ?: return@launch
                add(picked)
            }
            book?.let { openWhenFree(it.id) }
        }
    }

    /** Adds the file at [uri]; returns the book if it is in the library now. */
    private suspend fun addOne(uri: String, added: MutableList<BookEntity>? = null): BookEntity? {
        val fallbackName = uri.substringAfterLast('/').substringAfterLast('\\')
        val picked = withContext(Dispatchers.IO) { openFile(uri) }
        if (picked == null) {
            _notices.send(LibraryNotice.Unreadable(fallbackName))
            return null
        }
        return add(picked, added)
    }

    /** Adds [picked]; returns the book if it is in the library now, and lists it in [added] if it is new. */
    private suspend fun add(picked: PickedFile, added: MutableList<BookEntity>? = null): BookEntity? {
        adding.value = picked.name
        try {
            if (isPdfFileName(picked.name) && pdfPendingDir != null) {
                return preparePendingPdf(picked, pdfPendingDir)
            }
            if (isCbzFileName(picked.name) && mangaLibraryStore != null && mangaImportsDir != null) {
                importStandaloneCbz(picked, mangaLibraryStore, mangaImportsDir)
                return null
            }
            val result = addQuietly(picked)
            val notice = when (result) {
                is BookAdder.Result.Added -> null
                is BookAdder.Result.AlreadyInLibrary -> LibraryNotice.AlreadyInLibrary(result.book.title)
                BookAdder.Result.Unsupported -> LibraryNotice.Unsupported(picked.name)
                BookAdder.Result.Unreadable -> LibraryNotice.Unreadable(picked.name)
                BookAdder.Result.CopyProtected -> LibraryNotice.CopyProtected(picked.name)
                BookAdder.Result.TooLarge -> LibraryNotice.TooLarge(picked.name)
                BookAdder.Result.NoSpace -> LibraryNotice.NoSpace(picked.name)
                is BookAdder.Result.ReaderFailed -> LibraryNotice.ReaderFailed(result.title)
            }
            notice?.let { _notices.send(it) }
            return when (result) {
                is BookAdder.Result.Added -> result.book.also { added?.add(it) }
                is BookAdder.Result.AlreadyInLibrary -> result.book
                else -> null
            }
        } finally {
            adding.value = null
        }
    }

    private suspend fun preparePendingPdf(picked: PickedFile, pendingDir: File): BookEntity? {
        val staged: File = try {
            withContext(Dispatchers.IO) {
                pendingDir.mkdirs()
                val tmp = File.createTempFile("pdf-stage-", ".pdf", pendingDir)
                try {
                    picked.input.use { input ->
                        BoundedInputStream(input, MAX_PDF_BYTES).use { bounded ->
                            tmp.outputStream().use { out -> bounded.copyTo(out, bufferSize = 64 * 1024) }
                        }
                    }
                    tmp
                } catch (t: Throwable) {
                    tmp.delete()
                    throw t
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: app.honmani.reader.data.TooLargeException) {
            _notices.send(LibraryNotice.TooLarge(picked.name, MAX_PDF_BYTES))
            return null
        } catch (e: Exception) {
            logWarning("Honmani.ocr", "Failed to copy picked PDF", e)
            _notices.send(LibraryNotice.Unreadable(picked.name))
            return null
        }

        val hash = try {
            withContext(Dispatchers.IO) { computeSha256(staged) }
        } catch (e: Exception) {
            staged.delete()
            _notices.send(LibraryNotice.Unreadable(picked.name))
            return null
        }

        val existing = dao.findByHash(hash)
        if (existing != null) {
            withContext(Dispatchers.IO) { staged.delete() }
            _notices.send(LibraryNotice.AlreadyInLibrary(existing.title))
            return existing
        }

        val target = File(pendingDir, "$hash.pdf")
        val metadata = try {
            withContext(Dispatchers.IO) {
                if (target.exists() && target != staged) target.delete()
                if (!staged.renameTo(target)) {
                    staged.copyTo(target, overwrite = true)
                    staged.delete()
                }
                openPdfPageSource(target).use { it.metadata }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Honmani.ocr", "Could not inspect picked PDF", e)
            withContext(Dispatchers.IO) {
                staged.delete()
                target.delete()
            }
            _notices.send(LibraryNotice.Unreadable(picked.name))
            return null
        }

        if (metadata.pageCount <= 0) {
            withContext(Dispatchers.IO) { target.delete() }
            _notices.send(LibraryNotice.Unreadable(picked.name))
            return null
        }

        val title = metadata.title?.takeIf { it.isNotBlank() } ?: titleStem(picked.name)
        // One question at a time: the next PDF waits for the answer.
        _pendingPdfOcr.first { it == null }
        _pendingPdfOcr.value = PendingPdfOcr(
            file = target,
            fileName = picked.name,
            title = title,
            sourceHash = hash,
            pageCount = metadata.pageCount,
        )
        return null
    }

    private suspend fun importStandaloneCbz(
        picked: PickedFile,
        store: MangaLibraryStore,
        dataDir: File,
    ) {
        try {
            val importedTitle = withContext(Dispatchers.IO) {
                val chapter = picked.input.use { importMangaFile(store, dataDir, it, picked.name) }
                store.seriesById(chapter.seriesId)?.title ?: chapter.title
            }
            _mangaImported.trySend(Unit)
            _notices.send(LibraryNotice.MangaImported(importedTitle))
        } catch (e: CancellationException) {
            throw e
        } catch (e: app.honmani.reader.data.TooLargeException) {
            _notices.send(LibraryNotice.TooLarge(picked.name, MangaArchive.MAX_IMPORT_CBZ_BYTES))
        } catch (e: Exception) {
            logWarning("Honmani.manga", "Standalone CBZ import failed", e)
            _notices.send(LibraryNotice.Unreadable(picked.name))
        }
    }

    private suspend fun addQuietly(picked: PickedFile, source: BookSource = BookSource.FILE): BookAdder.Result =
        picked.input.use { adder.add(it, picked.name, source) }

    /**
     * Adds the books that are new in the watched folder since the last look (called when the
     * library opens). Quiet unless something was added; an unreadable folder only sets the state
     * the settings row shows.
     */
    fun scanWatchedFolder() {
        if (watchedFolder?.folder == null || watchJob?.isActive == true) return
        watchJob = viewModelScope.launch {
            val look = orElse(FolderLook()) { lookIntoFolder() }
            if (look.imported > 0 || look.failed > 0) _notices.trySend(LibraryNotice.WatchedFolderAdded(look.imported, look.failed))
        }
    }

    /** [refresh] has a server, a folder or a sync account to ask. */
    val canRefresh: Flow<Boolean> = combine(hasServers, folderWatched()) { servers, folder -> servers || folder }

    private fun folderWatched(): Flow<Boolean> {
        val watched = watchedFolder ?: return flowOf(false)
        return callbackFlow {
            trySend(watched.folder != null)
            val stop = watched.observe { trySend(watched.folder != null) }
            awaitClose { stop() }
        }
    }

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Looks for new books in the watched folder and on the servers, and sends waiting reading positions. */
    fun refresh() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                coroutineScope {
                    val folder = async { orElse(FolderLook(unreadable = true)) { lookIntoFolder() } }
                    val servers = async { orElse(OpdsCheck(failed = true)) { checkServers() } }
                    val sent = async { orElse(false) { sendProgress() } }
                    val look = folder.await()
                    val check = servers.await()
                    val result = LibraryNotice.Refreshed(
                        added = (check?.added ?: 0) + look.imported,
                        serverFailed = check?.failed == true,
                        waitingForWifi = check?.waiting == true,
                        folderFailed = look.unreadable,
                        syncFailed = !sent.await(),
                        unreadable = look.failed,
                        renamed = check?.renamed ?: 0,
                    )
                    // Stopped by the reader: only worth a word if something came of the rest.
                    if (check != null || result != LibraryNotice.Refreshed(added = 0)) _notices.trySend(result)
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    /** One part of [refresh] that breaks counts as failed; the others go on. */
    private suspend fun <T> orElse(broken: T, part: suspend () -> T): T = try {
        part()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        HonmaniLog.w("Honmani.library", "Refresh failed", e)
        broken
    }

    private class FolderLook(val imported: Int = 0, val failed: Int = 0, val unreadable: Boolean = false)

    private val folderLookMutex = Mutex()

    private suspend fun lookIntoFolder(): FolderLook = folderLookMutex.withLock {
        val watched = watchedFolder ?: return FolderLook()
        val folder = watched.folder ?: return FolderLook()
        val documents = if (watched.isPermitted()) {
            try {
                withContext(Dispatchers.IO) { openTree(folder) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        if (documents == null) {
            watched.setProblem(true)
            return FolderLook(unreadable = true)
        }
        val removedHashes = dao.removedSourceIds(BookSource.FOLDER).toSet()
        val scan = withContext(Dispatchers.IO) {
            val settledBefore = System.currentTimeMillis() - WatchedFolderScan.SETTLE_MILLIS
            WatchedFolderScan.find(documents, watched.seen, removedHashes, settledBefore) { entry ->
                try {
                    openFile(documents.handleOf(entry.id))?.input?.use(WatchedFolderScan::sha256)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }
        // Another folder was chosen meanwhile: what this scan knows is not about that one.
        if (watched.folder != folder) return FolderLook()
        if (scan.files.isEmpty() && scan.unreadableFolders > 0) {
            // Keep what the scan marked (removed or oversized files), or it reads them again.
            withContext(Dispatchers.IO) { watched.seen.save() }
            watched.setProblem(true)
            return FolderLook(unreadable = true)
        }
        watched.setProblem(false)
        var imported = 0
        // A file too large for a book is marked seen, so it is reported this once.
        var failed = scan.tooLarge
        try {
            for (file in scan.files) {
                if (watched.folder != folder) break
                var removedMeanwhile = false
                val result = addMutex.withLock {
                    // Removed while this scan was hashing: it stays away.
                    removedMeanwhile = scan.hashes[file.id] in dao.removedSourceIds(BookSource.FOLDER)
                    if (removedMeanwhile) return@withLock null
                    val picked = withContext(Dispatchers.IO) { openFile(documents.handleOf(file.id)) }
                    picked?.let { addQuietly(it, BookSource.FOLDER) }
                }
                if (removedMeanwhile) {
                    watched.seen.mark(file)
                    continue
                }
                when (result) {
                    is BookAdder.Result.Added -> imported++
                    is BookAdder.Result.AlreadyInLibrary -> Unit
                    else -> failed++
                }
                // A file that could not be opened, handed to the reader or stored (storage full)
                // is tried again next time.
                if (result != null && result !is BookAdder.Result.ReaderFailed && result !is BookAdder.Result.NoSpace) {
                    watched.seen.mark(file)
                }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { watched.seen.save() }
        }
        FolderLook(imported, failed)
    }

    /**
     * Adds every EPUB and text file in the folder [tree] and its subfolders, one after another,
     * with a progress row and one summary at the end. Does nothing while another batch runs.
     */
    fun importFolder(tree: String) {
        if (batchJob?.isActive == true || exporter?.running == true) return
        // Started only once it is in batchJob, so a Cancel arriving at once (another thread) finds it.
        batchJob = viewModelScope.launch(start = CoroutineStart.LAZY) {
            batch.value = BatchProgress(exporting = false)
            var imported = 0
            var duplicates = 0
            var failed = 0
            var incomplete = false
            var stopped = false
            var report = false
            try {
                val documents = withContext(Dispatchers.IO) { openTree(tree) }
                if (documents == null) {
                    _notices.send(LibraryNotice.FolderUnusable)
                    return@launch
                }
                val scan = withContext(Dispatchers.IO) { TreeWalker.findBooks(documents) }
                incomplete = scan.incomplete
                failed += scan.unreadableFolders
                if (scan.files.isEmpty()) {
                    _notices.send(if (failed > 0) LibraryNotice.FolderUnusable else LibraryNotice.NoBooksInFolder)
                    return@launch
                }
                report = true
                for ((index, file) in scan.files.withIndex()) {
                    batch.value = BatchProgress(exporting = false, done = index, total = scan.files.size, current = file.name)
                    val result = addMutex.withLock {
                        val picked = withContext(Dispatchers.IO) { openFile(documents.handleOf(file.id)) }
                        picked?.let { addQuietly(it) }
                    }
                    when (result) {
                        is BookAdder.Result.Added -> imported++
                        is BookAdder.Result.AlreadyInLibrary -> duplicates++
                        else -> failed++
                    }
                }
            } catch (e: CancellationException) {
                stopped = true
                throw e
            } finally {
                batch.value = null
                if (report) {
                    _notices.trySend(LibraryNotice.FolderImported(imported, duplicates, failed, stopped, incomplete))
                }
            }
        }
        batchJob?.start()
    }

    /** Writes every library book's own file into the folder [tree], named by title (see [LibraryExporter]). */
    fun exportLibrary(tree: String) {
        if (batchJob?.isActive == true) return
        // Its result waits in the exporter (see init), so it is shown even if this screen is gone by then.
        exporter?.start(tree, announce = true)
    }

    /**
     * Stops what the progress bar shows: the folder import, or else the export. An export started
     * in Settings while the folder import runs keeps running (Settings has its own Cancel).
     */
    fun cancelAutoImport() = cancelAutoImport.invoke()

    fun cancelBatch() {
        val import = batchJob
        if (import?.isActive == true) import.cancel() else exporter?.cancel()
    }

    /** Opens the book once the book being opened (perhaps asking "Where to continue?") is open. */
    private suspend fun openWhenFree(id: Long) {
        opening.first { it == null }
        open(id)
    }

    /** Where a book opens if the window shows the reader itself (the desktop); null: the reader page alone does it. */
    var stage: ReaderStage? = null

    private var openJob: Job? = null

    /** The reader left before the book was open. */
    fun cancelOpening() {
        openJob?.cancel()
    }

    /** Opens the book; [listen]: its audiobook starts playing (only after the reader chose "Continue listening"). */
    fun open(id: Long, listen: Boolean = false) {
        if (opening.value != null) return
        opening.value = id
        OpenTiming.tapped()
        openJob = viewModelScope.launch {
            var opened = false
            try {
                val book = entitiesById[id] ?: dao.find(id) ?: return@launch
                stage?.show(book)
                val known = book.ttuId?.let { ttuId -> book.ttuTitle?.let { TtuBook(ttuId, it) } }
                val ttuBook = if (known != null && ttu.isKnown(known)) {
                    known
                } else {
                    try {
                        adder.ensureInReader(book, known)
                    } catch (_: TtuLibraryException) {
                        _notices.send(LibraryNotice.ReaderFailed(book.title, book.id))
                        return@launch
                    }
                }
                if (ttuBook != known) adder.link(book, ttuBook)
                syncPosition(book, ttuBook.id, ::askSync)
                if (listen) audiobooks?.armAutoplay(book.contentHash)
                OpenTiming.step("page asked")
                stage?.open(ttuBook.id) ?: ttu.open(ttuBook.id)
                opened = true
                dao.setLastOpened(book.id, now())
            } catch (_: TtuLibraryException) {
                _notices.send(LibraryNotice.ReaderFailed(dao.find(id)?.title.orEmpty(), id))
            } finally {
                if (!opened) stage?.failed()
                opening.value = null
            }
        }
    }

    /** Asks [question] in the dialog of [syncQuestion]; true: go to the other device's place. */
    suspend fun askSync(question: SyncQuestion): Boolean {
        val answer = CompletableDeferred<Boolean>()
        _syncQuestion.value = question to answer
        return try {
            answer.await()
        } finally {
            _syncQuestion.value = null
        }
    }

    /** True: continue at the other device's place; false: stay at this phone's. */
    fun answerSync(goThere: Boolean) {
        _syncQuestion.value?.second?.complete(goThere)
    }

    /** Shows only books with [status]; null shows all. */
    fun setFilter(status: ReadingStatus?) {
        shelf.value = Shelf(status = status, folderId = shelf.value.folderId)
    }

    /** Shows only the books in folder [id]; null shows all. */
    fun selectFolder(id: Long?) {
        shelf.value = shelf.value.copy(folderId = id, stack = null)
        folderView?.chosen = id
    }

    /** Shows the books of a stack ([ShelfItem.Stack.key]); null: the shelf again. */
    fun openStack(key: String?) {
        shelf.value = shelf.value.copy(stack = key)
    }

    fun setStacks(stacks: ShelfStacks) = saveStacks(stacks)

    /** Shows the volumes of an open series as single books from now on. */
    fun takeApart(stack: ShelfItem.Stack) {
        val key = BookStacks.seriesKey(stack.key) ?: return
        viewModelScope.launch { saveSeriesApart(seriesApart.first() + key) }
        openStack(null)
    }

    /** Puts every series together again. */
    fun stackAllSeries() = saveSeriesApart(emptySet())

    /** Opens or closes the row of folder chips. */
    fun setFoldersOpen(open: Boolean) {
        foldersOpen.value = open
        folderView?.open = open
    }

    /** Makes a folder, and puts book [bookId] in it if there is one; [done] gets the outcome (a refused name, say). */
    fun createFolder(name: String, bookId: Long? = null, done: (FolderResult) -> Unit = {}) {
        val folders = folders ?: return
        viewModelScope.launch {
            done(if (bookId == null) folders.create(name) else folders.createFor(bookId, name))
        }
    }

    fun renameFolder(id: Long, name: String, done: (FolderResult) -> Unit = {}) {
        val folders = folders ?: return
        viewModelScope.launch { done(folders.rename(id, name)) }
    }

    /** Deletes the folder; its books stay in the library, in no folder. */
    fun deleteFolder(id: Long) {
        val folders = folders ?: return
        viewModelScope.launch { folders.delete(id) }
    }

    /** Puts the book in a folder; null takes it out of any. */
    fun moveToFolder(bookId: Long, folderId: Long?) {
        val folders = folders ?: return
        viewModelScope.launch { folders.move(bookId, folderId) }
    }

    /** Puts the selected books in a folder; null takes them out of any. */
    fun moveToFolder(bookIds: Collection<Long>, folderId: Long?) {
        val folders = folders ?: return
        viewModelScope.launch { for (id in bookIds) folders.move(id, folderId) }
    }

    /** Makes a folder and puts the selected books in it; [done] gets the outcome (a refused name, say). */
    fun createFolderFor(name: String, bookIds: Collection<Long>, done: (FolderResult) -> Unit = {}) {
        val folders = folders ?: return
        viewModelScope.launch {
            val result = folders.create(name)
            if (result is FolderResult.Done) for (id in bookIds) folders.move(id, result.id)
            done(result)
        }
    }

    /** Shows the hidden books instead of the library, or goes back to all books. */
    fun showHidden(show: Boolean) {
        shelf.value = Shelf(hidden = show, folderId = shelf.value.folderId)
    }

    fun setHidden(id: Long, hidden: Boolean) {
        viewModelScope.launch { dao.setHidden(id, hidden) }
    }

    /** Hides or unhides the selected books. */
    fun setHidden(ids: Collection<Long>, hidden: Boolean) {
        viewModelScope.launch { for (id in ids) dao.setHidden(id, hidden) }
    }

    private var seriesRead: Pair<List<SeriesTitle.Title>, Map<Long, SeriesTitle.Part>> = emptyList<SeriesTitle.Title>() to emptyMap()

    /** Worked out again only when a title came or went, not at every page read. */
    private fun seriesOf(books: List<BookEntity>): Map<Long, SeriesTitle.Part> {
        val titles = books.filter { !it.hidden }.map { SeriesTitle.Title(it.id, it.title, it.author) }.sortedBy { it.id }
        if (titles != seriesRead.first) seriesRead = titles to SeriesTitle.seriesOf(titles)
        return seriesRead.second
    }

    fun setSort(sort: LibrarySort) = saveSort(sort.name)

    fun setHideFinished(hide: Boolean) = saveHideFinished(hide)

    /** Hides the "Continue reading" bubble until a book is opened again. */
    fun dismissContinue() {
        val id = uiState.value.continueBook?.id ?: return
        viewModelScope.launch {
            dao.observeAll().first().firstOrNull { it.id == id }?.let { saveDismissedContinue(continueKey(it)) }
        }
    }

    fun search(text: String) {
        query.value = text
        if (Romaji.isRomaji(text)) readTitles()
    }

    private var readingJob: Job? = null

    /** Works out the readings of titles that don't have one yet (once per book). */
    private fun readTitles() {
        if (readingJob?.isActive == true) return
        readingJob = viewModelScope.launch {
            val books = dao.observeAll().first().filter { it.id !in readings.value }
            for (book in books) {
                val text = listOfNotNull(book.title, book.author).joinToString(" ")
                val kana = try {
                    reading(text)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logWarning("Honmani.library", "Reading of a book title failed", e)
                    text
                }
                readings.update { it + (book.id to kana) }
            }
        }
    }

    /** Marks the book finished and shows its end card; closing the card offers Undo. */
    fun markFinished(id: Long) {
        viewModelScope.launch {
            val previous = dao.find(id)?.finishedAt
            dao.setFinished(id, now())
            if (previous == null) showFinishCard(id, marked = true, previousFinishedAt = null)
        }
    }

    /** Starts the book over: ttu forgets its reading position (and that it was finished). */
    fun resetProgress(id: Long) {
        viewModelScope.launch {
            val book = dao.find(id) ?: return@launch
            try {
                book.ttuId?.let { ttu.resetProgress(it) }
                dao.clearProgress(book.id)
                withContext(Dispatchers.IO) { forgetRestoredPosition(book.contentHash) }
            } catch (_: TtuLibraryException) {
                _notices.send(LibraryNotice.ResetFailed(book.title, book.id))
            }
        }
    }

    /** Saves a copy of the book's file (as added: EPUB or text) where the reader picked. */
    fun saveCopy(id: Long, uri: String) {
        viewModelScope.launch {
            val book = dao.find(id) ?: return@launch
            val notice = try {
                writeDocument(importer.bookFile(book), uri)
                LibraryNotice.CopySaved(book.title)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.library", "Saving a copy of a book failed", e)
                LibraryNotice.CopyFailed(book.title)
            }
            _notices.send(notice)
        }
    }

    /** Whether the book has an audiobook that can be exported (a finished generated one, or a paired recording). */
    suspend fun audiobookExportable(contentHash: String): Boolean {
        val audiobooks = audiobooks ?: return false
        return contentHash.isNotEmpty() && withContext(Dispatchers.IO) { audiobooks.canExport(contentHash) }
    }

    /** Saves the book's audiobook (audio and subtitles) into the folder [tree] the reader picked. */
    fun exportAudiobook(id: Long, tree: String) {
        val audiobooks = audiobooks ?: return
        viewModelScope.launch {
            val book = dao.find(id) ?: return@launch
            val result = audiobooks.export(book.contentHash, book.title, tree)
            _notices.send(LibraryNotice.AudiobookExport(book.title, result))
        }
    }

    /**
     * Removes a book. Its reading time, characters and the finished count stay in the statistics,
     * unless [deleteStatistics]: then its reading days and finished record go too.
     */
    fun remove(id: Long, deleteStatistics: Boolean = false) {
        // Under addMutex: a watched-folder scan must not add the book again while it is removed.
        // Not cancellable: leaving the library right after must not leave the file or the bookmarks behind.
        viewModelScope.launch { withContext(NonCancellable) { addMutex.withLock { removeNow(id, deleteStatistics) } } }
    }

    /** Removes the selected books, as [remove] does each one, in one go that leaving the library does not stop. */
    fun remove(ids: Collection<Long>, deleteStatistics: Boolean = false) {
        val list = ids.toList()
        viewModelScope.launch {
            withContext(NonCancellable) { for (id in list) addMutex.withLock { removeNow(id, deleteStatistics) } }
        }
    }

    private suspend fun removeNow(id: Long, deleteStatistics: Boolean) {
        val book = dao.find(id) ?: return
        book.ttuId?.let { ttuId ->
            try {
                ttu.remove(ttuId)
            } catch (_: TtuLibraryException) {
                // The reader keeps an orphaned copy; harmless, and gone if it is reset.
            }
        }
        if (deleteStatistics) {
            forgetStatistics(book.id, book.contentHash)
        } else {
            // Writes a file: a full disk must not keep a book from being deleted.
            withContext(Dispatchers.IO) {
                try {
                    keepStatistics(book.id, book.contentHash)
                } catch (e: IOException) {
                    HonmaniLog.w("Honmani.library", "The deleted book's statistics can't be kept", e)
                }
            }
            if (FinishedBooks.isFinished(book)) recordFinished(FinishedBookEntity(book.contentHash, book.title, book.finishedAt))
        }
        dao.delete(book.id)
        forgetBookmarks(book.contentHash)
        forgetHighlights(book.contentHash)
        forgetPronunciations(book.contentHash)
        // A removed book stays away from the watched folder, by its content hash, wherever it
        // was first added from (the folder may hold a copy, or be chosen later). Only the
        // scan reads this: adding it again by hand still works.
        dao.insertRemoved(RemovedBookEntity(BookSource.FOLDER, book.contentHash, now()))
        // A book from a catalogue stays removed: automatic imports skip it from now on.
        book.sourceId?.takeIf { book.source == BookSource.OPDS }?.let {
            dao.insertRemoved(RemovedBookEntity(book.source, it, now()))
        }
        withContext(Dispatchers.IO) {
            importer.deleteFiles(book)
            forgetDerivedData(book.contentHash)
        }
    }

    private fun toLibraryBook(book: BookEntity) = LibraryBook(
        id = book.id,
        title = book.title,
        author = book.author,
        cover = importer.coverFile(book),
        progress = book.progress,
        status = ReadingStatus.of(book.progress, book.finishedAt),
        hidden = book.hidden,
        contentHash = book.contentHash,
        format = book.format,
        folderId = book.folderId,
        addedAt = book.addedAt,
        lastOpenedAt = book.lastOpenedAt,
    )

    companion object {
        fun fileUrl(book: BookEntity) = TtuLibrary.BOOK_FILES_PATH + book.fileName

        /** ttu takes a text file's title from its name, and picks its importer by extension. */
        fun readerFileName(book: BookEntity): String = copyFileName(book.title, book.format)

        /** The book's title as a file name with its format's extension. */
        fun copyFileName(title: String, format: BookFormat): String = bookFileName(title, format)

        /** Identifies one opening of a book: opening it (or another) again brings the bubble back. */
        fun continueKey(book: BookEntity): String = "${book.id}:${book.lastOpenedAt}"

        private const val REACHED_END = "reachedEnd"
        private const val SHOWN_CARD = "shownFinishCard"
        private const val MAX_PDF_BYTES = 512L * 1024 * 1024

        private fun isPdfFileName(name: String): Boolean =
            name.substringAfterLast('.', "").equals("pdf", ignoreCase = true)

        private fun isCbzFileName(name: String): Boolean =
            name.substringAfterLast('.', "").equals("cbz", ignoreCase = true)

        private fun titleStem(displayName: String): String =
            displayName.substringAfterLast('/').substringAfterLast('\\')
                .substringBeforeLast('.')
                .trim()
                .ifEmpty { displayName }

        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                LibraryViewModel(
                    dao = container.bookDao,
                    importer = container.bookImporter,
                    ttu = container.ttuLibrary,
                    openFile = container::openPicked,
                    takePassedWhileReading = container.readingPasses::take,
                    openSample = { sample ->
                        container.openAsset(sample.asset)?.let { PickedFile(sample.fileName, it) }
                    },
                    autoImport = container.opdsAutoImport.status,
                    cancelAutoImport = container.opdsAutoImport::cancel,
                    grades = container.difficultyStore.grades,
                    folders = container.folders,
                    folderView = container.libraryFolderView,
                    watchedFolder = container.watchedFolder,
                    checkServers = container.opdsAutoImport::check,
                    sendProgress = container::sendReadingProgress,
                    hasServers = combine(container.opdsRepository.catalogs, container.koSyncSettings.account) { catalogs, account ->
                        account != null || catalogs.any { it.autoImport }
                    },
                    audiobooks = container.audiobooks,
                    readerTakesNewBooks = container.readerTakesNewBooks,
                    textTitle = {
                        textOf(Res.string.shared_text_title, java.time.LocalDate.now().toString())
                    },
                    openTree = container::openDocumentTree,
                    sortName = container.appearanceSettings.librarySort,
                    saveSort = container.appearanceSettings::setLibrarySort,
                    hideFinished = container.appearanceSettings.hideFinished,
                    saveHideFinished = container.appearanceSettings::setHideFinished,
                    stacks = container.appearanceSettings.shelfStacks,
                    saveStacks = container.appearanceSettings::setShelfStacks,
                    seriesApart = container.appearanceSettings.seriesApart,
                    saveSeriesApart = container.appearanceSettings::setSeriesApart,
                    skill = container.skillTracker.estimate.map { it.current }.distinctUntilChanged(),
                    dismissedContinue = container.dismissedContinue,
                    saveDismissedContinue = container::dismissContinue,
                    writeDocument = { file, uri ->
                        withContext(Dispatchers.IO) {
                            val out = container.openOutput(uri) ?: throw IOException("Cannot write $uri")
                            out.use { output -> file.inputStream().use { it.copyTo(output) } }
                        }
                    },
                    recordFinished = container.finishedBookDao::record,
                    exporter = container.libraryExporter,
                    savedState = createSavedStateHandle(),
                    pdfPendingDir = container.pdfPendingDir,
                    mangaLibraryStore = container.mangaLibraryStore,
                    mangaImportsDir = container.filesDir,
                    finishFacts = { id ->
                        combine(
                            container.readingDao.observeBook(id),
                            container.wordRepository.bookLookupCount(id),
                            container.wordRepository.bookWordCount(id),
                            combine(container.wordRepository.bookWordIds(id), container.wordKnowledge) { ids, knowledge ->
                                WordsThatStuck.of(ids.mapNotNull { container.wordRepository.find(it) }, knowledge.progress)
                            }.onStart { emit(emptyList()) },
                        ) { days, lookups, words, stuck -> FinishFacts(ReadingStats.book(days).seconds, lookups, words, stuck) }
                    },
                    forgetStatistics = { bookId, hash ->
                        container.readingDao.deleteBook(bookId)
                        container.finishedBookDao.forget(hash)
                    },
                    keepStatistics = { bookId, hash -> container.restoredBooks.addWaiting(listOf(WaitingBook(hash, bookId))) },
                    forgetBookmarks = container.bookmarkDao::deleteForBook,
                    forgetHighlights = container.highlightDao::deleteForBook,
                    forgetPronunciations = container.pronunciationDao::deleteForBook,
                    forgetDerivedData = { hash ->
                        container.difficultyStore.forget(hash)
                        container.audiobooks?.forget(hash)
                        container.restoredBooks.forgetPosition(hash)
                    },
                    forgetRestoredPosition = { container.restoredBooks.forgetPosition(it) },
                    syncPosition = { book, ttuId, ask ->
                        val ttu = container.ttuLibrary
                        // A restored backup's position, if ttu's own is behind it (ttu forgot the
                        // book when Honmani was installed again). It keeps the time it was read,
                        // so the sync below still takes the server's position if that is newer.
                        val restored = container.restoredBooks
                        if (restored.hasPositions()) {
                            withContext(Dispatchers.IO) { restored.takePosition(book.contentHash) }?.let { position ->
                                try {
                                    val (characters, _) = ttu.bookmark(ttuId)
                                    if (characters == null || characters < position.characters) {
                                        ttu.setBookmark(ttuId, position.characters, position.progress.toDouble(), position.savedAt)
                                    }
                                } catch (e: Exception) {
                                    // Also when the reader went back before the book was open.
                                    withContext(NonCancellable + Dispatchers.IO) { restored.setPosition(book.contentHash, position) }
                                    if (e !is TtuLibraryException) throw e
                                }
                            }
                        }
                        // Sync is a bonus: the book opens where it was if the reader page can't answer.
                        // A way back offered at an earlier opening the reader never saw is stale now.
                        container.progressSync.takePlaceBefore(ttuId)
                        val pulled = try {
                            container.progressSync.pull(
                                book,
                                ttuId,
                                bookmark = { ttu.bookmark(ttuId) },
                                setBookmark = { characters, progress -> ttu.setBookmark(ttuId, characters, progress) },
                                ask = ask,
                            )
                        } catch (_: TtuLibraryException) {
                            null
                        }
                        // With a place before it, the reader says so itself, with the way back (ReaderScreen).
                        if (pulled != null && container.progressSync.placeBefore(ttuId) == null) {
                            val text = textOf(Res.string.sync_continued, pulled.percent, pulled.device)
                            container.showMessage(text)
                        }
                    },
                    // Lookups off the main thread: a romaji search reads every title in the library.
                    reading = { text -> TextReading.of(text, container::readingAt) },
                )
            }
        }
    }
}

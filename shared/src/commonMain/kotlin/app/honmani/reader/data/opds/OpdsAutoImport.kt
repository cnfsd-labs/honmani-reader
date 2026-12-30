package app.honmani.reader.data.opds

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import app.honmani.reader.data.library.BookDao
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookSource
import app.honmani.reader.data.library.RemovedBookEntity
import java.io.File
import java.net.URI
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the automatic import is doing, for the library screen. */
data class AutoImportStatus(
    val catalogTitle: String,
    /** The book being downloaded. */
    val bookTitle: String,
    /** Books added from this catalogue so far in this run. */
    val added: Int,
    /** How much of [bookTitle] is downloaded (0–1), or null while unknown. */
    val progress: Float? = null,
)

/** What a run the reader asked for came to. */
data class OpdsCheck(
    val added: Int = 0,
    /** A catalogue could not be read. */
    val failed: Boolean = false,
    /** Nothing was downloaded: the network is metered. */
    val waiting: Boolean = false,
    /** Books whose title or author was changed on the server. */
    val renamed: Int = 0,
)

/**
 * Downloads new Japanese books from the catalogues that have automatic import on. A run reads a
 * catalogue's newest books first, page by page, and adds every EPUB or text book marked Japanese
 * that is neither in the library nor was removed from it. A catalogue's first run reads only the
 * newest page ([FIRST_RUN_PAGES]); later runs stop at the first page that brings nothing new. The
 * older books come on the reader's request ([importOlder]), up to [MAX_PAGES] pages.
 *
 * A book's title and author follow the server's, on the pages a run reads; a run the reader asked for ([check]) reads on
 * until it has seen all of the library's books, up to [CHECK_PAGES] pages.
 *
 * Runs on their own skip a metered network (mobile data) unless [networkAllowed] says otherwise
 * (the "Download books over mobile data" setting); they happen on the next start on Wi-Fi.
 *
 * Books go into the library only; the reader imports one when it is first opened. A run that
 * fails (no connection, wrong login) is logged and tried again on a later start. A book the server
 * refuses for good (gone, too large) is skipped and remembered like a removed one.
 *
 * A catalogue that is deleted, switched off or given another address or login during a run is left
 * at once ([stop]); the run checks before every page and book.
 */
class OpdsAutoImport(
    private val repository: OpdsRepository,
    private val client: OpdsClient,
    private val importer: BookImporter,
    private val bookDao: BookDao,
    private val downloadsDir: File,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    /** Whether a run that nobody asked for may download now (false on mobile data, by default). */
    private val networkAllowed: () -> Boolean = { true },
    private val log: (String) -> Unit = {},
    /** Shows a new book's progress from progress sync, once (it never throws for a failed sync). */
    private val syncProgress: suspend (BookEntity) -> Unit = {},
) {
    private val _status = MutableStateFlow<AutoImportStatus?>(null)
    val status: StateFlow<AutoImportStatus?> = _status.asStateFlow()

    private var job: Job? = null
    private var lastStart = 0L

    /** What the last run came to; null while one runs and after one that was stopped. */
    @Volatile private var outcome: OpdsCheck? = null

    /** A forced start came while a run was going: run again once it ends. */
    @Volatile private var rerun = false

    /** The run asked for by [check] also looks for changed titles on the older pages. */
    @Volatile private var thorough = false

    private val renamed = AtomicInteger()

    /** The catalogue being imported from, and the job doing it. */
    @Volatile private var current: Pair<Long, Job>? = null

    /** Catalogues whose older books the reader asked for. */
    private val olderWanted = ConcurrentHashMap.newKeySet<Long>()

    /**
     * Starts a run, unless one is running or (without [force], as on app starts) the last one
     * started less than [MIN_INTERVAL_MS] ago or the network is metered. A catalogue just added or
     * switched on forces one.
     * Synchronized: the app start calls it off the main thread, the screens on it.
     */
    @Synchronized
    fun start(force: Boolean = false) {
        if (job?.isActive == true) {
            // A catalogue just added or edited would otherwise wait for the next app start.
            if (force) rerun = true
            return
        }
        if (!force && lastStart != 0L && now() - lastStart < MIN_INTERVAL_MS) return
        // Not counted as a run: the next start on Wi-Fi imports.
        val allowed = networkAllowed()
        if (!force && !allowed) return
        // A forced run on mobile data imports only older books asked for: the next start on
        // Wi-Fi still runs.
        if (allowed) lastStart = now()
        job = scope.launch {
            var total = OpdsCheck()
            while (true) {
                rerun = false
                val latest = runAll()
                total = latest.copy(added = total.added + latest.added, renamed = total.renamed + latest.renamed)
                synchronized(this@OpdsAutoImport) {
                    if (!rerun) {
                        outcome = total
                        job = null
                        return@launch
                    }
                }
            }
        }
    }

    /** Looks at every catalogue now, whenever the last run was; null if the reader stopped it. */
    suspend fun check(): OpdsCheck? {
        val run = synchronized(this) {
            outcome = null
            thorough = true
            start(force = true)
            job
        }
        run?.join()
        // Another run may have begun since; what it finds, the library shows.
        return outcome
    }

    /** Waits for the run [start] began, if any (tests). */
    suspend fun join() {
        job?.join()
    }

    /**
     * Stops importing from catalogue [catalogId] (deleted, switched off, edited), including a book
     * being downloaded; the run goes on with the other catalogues.
     */
    fun stop(catalogId: Long) {
        current?.takeIf { it.first == catalogId }?.second?.cancel()
    }

    /**
     * Ends the running import (the reader tapped Cancel), including a book being downloaded; the
     * next run comes on a later start as usual. Older books asked for are asked for again.
     */
    fun cancel() {
        rerun = false
        olderWanted.clear()
        job?.cancel()
    }

    /**
     * Imports the books of catalogue [catalogId] older than its newest page (the reader tapped
     * "Import older books"), on any network: the reader asked for it.
     */
    fun importOlder(catalogId: Long) {
        olderWanted += catalogId
        start(force = true)
    }

    /**
     * Imports from every catalogue with automatic import on; returns how many books were added. On
     * a metered network only the catalogues whose older books were asked for.
     */
    suspend fun run(): Int = runAll().added

    private suspend fun runAll(): OpdsCheck {
        // Counts at once: a run that fails later has added these all the same.
        val added = AtomicInteger()
        renamed.set(0)
        val all = thorough.also { thorough = false }
        var failed = false
        var waiting = false
        val allowed = networkAllowed()
        if (!allowed) log("Automatic import: metered network, waiting for another one")
        try {
            for (catalog in repository.autoImportCatalogs()) {
                val older = olderWanted.remove(catalog.id)
                if (!allowed && !older) {
                    waiting = true
                    continue
                }
                try {
                    importStoppable(catalog, older, all, added)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log("Automatic import from ${catalog.title} failed: $e")
                    failed = true
                }
            }
        } finally {
            _status.value = null
        }
        return OpdsCheck(added.get(), failed, waiting, renamed.get())
    }

    /** [importFrom] in a child job that [stop] can cancel without ending the whole run. */
    private suspend fun importStoppable(catalog: OpdsCatalogEntity, older: Boolean, all: Boolean, total: AtomicInteger) = coroutineScope {
        val child = async { importFrom(catalog, older, all, total) }
        current = catalog.id to child
        try {
            child.await()
        } catch (e: CancellationException) {
            if (!isActive) throw e
            log("Automatic import from ${catalog.title} stopped")
        } finally {
            current = null
        }
    }

    /** Whether [catalog] is still there with automatic import on and the same address and login. */
    private suspend fun stillWanted(catalog: OpdsCatalogEntity): Boolean {
        val latest = repository.catalog(catalog.id) ?: return false
        return latest.autoImport && latest.url == catalog.url && latest.username == catalog.username
    }

    /** [older]: read up to [MAX_PAGES] pages, past pages without new books; [all]: compare the library's books on older pages too. */
    private suspend fun importFrom(catalog: OpdsCatalogEntity, older: Boolean, all: Boolean, total: AtomicInteger) {
        val server = repository.server(catalog)
        val root = client.feed(server, catalog.url)
        val newest = newestBooksUrl(root, catalog.url)
        if (newest == null) {
            log("Automatic import: ${catalog.title} has no feed of new books")
            return
        }
        val known = HashSet<String>().apply {
            addAll(bookDao.sourceIds(BookSource.OPDS))
            addAll(bookDao.removedSourceIds(BookSource.OPDS))
        }
        val mine = bookDao.fromSource(BookSource.OPDS).associateByTo(HashMap()) { it.sourceId!! }
        var added = 0
        /** The page after the last one read. */
        var rest: String? = null
        var url: String? = newest
        var pages = 0
        val maxPages = if (older || catalog.autoImportComplete) MAX_PAGES else FIRST_RUN_PAGES
        while (url != null && pages < maxPages) {
            if (!stillWanted(catalog)) return
            val feed = if (url == catalog.url) root else client.feed(server, url)
            pages++
            rest = feed.nextUrl
            followServer(feed, mine)
            val wanted = feed.entries.filter { it.book != null && it.isJapanese && it.id !in known }
            for (entry in wanted) {
                currentCoroutineContext().ensureActive()
                if (!stillWanted(catalog)) return
                val status = AutoImportStatus(catalog.title, entry.title, added)
                _status.value = status
                try {
                    if (add(server, entry, status)) {
                        added++
                        total.incrementAndGet()
                    }
                } catch (e: OpdsException) {
                    // A connection or login problem ends the run (tried again later); a book the
                    // server refuses for good is skipped and not asked for again.
                    if (e.reason != OpdsException.Reason.NOT_A_CATALOGUE && e.reason != OpdsException.Reason.TOO_LARGE) throw e
                    log("Automatic import skipped ${entry.title}: ${e.message}")
                    bookDao.insertRemoved(RemovedBookEntity(BookSource.OPDS, entry.id, now()))
                }
                known += entry.id
            }
            // Newest first: after one complete run, a page without new books means the rest is known.
            url = if (wanted.isEmpty() && catalog.autoImportComplete && !older) null else feed.nextUrl
        }
        // After a first run, later runs stop at the first page without new books instead of
        // reading all pages again on every start. Older books are offered unless the first page
        // was the whole catalogue.
        if (!catalog.autoImportComplete || older) repository.setAutoImportComplete(catalog, olderToo = older || url == null)
        while (all && rest != null && mine.isNotEmpty() && pages < CHECK_PAGES) {
            if (!stillWanted(catalog)) return
            val feed = client.feed(server, rest)
            pages++
            rest = feed.nextUrl
            followServer(feed, mine)
        }
        log("Automatic import from ${catalog.title}: $added added, $pages pages read")
    }

    /** Takes over the titles and authors [feed] has for the library's books among [mine], and strikes those off. */
    private suspend fun followServer(feed: OpdsFeed, mine: MutableMap<String, BookEntity>) {
        for (entry in feed.entries) {
            val book = mine.remove(entry.id) ?: continue
            if (followServer(entry, book)) renamed.incrementAndGet()
        }
    }

    private suspend fun followServer(entry: OpdsEntry, book: BookEntity): Boolean {
        val title = entry.title.trim().ifEmpty { book.title }
        // The library keeps the first author of several: as long as the server names them too, nothing changed.
        val author = if (entry.authors.isEmpty() || book.author in entry.authors) book.author else entry.authors.first()
        if (title == book.title && author == book.author) return false
        bookDao.setDetails(book.id, title, author)
        return true
    }

    /** Downloads and adds one book; true if it is new in the library. */
    private suspend fun add(server: OpdsServer, entry: OpdsEntry, status: AutoImportStatus): Boolean {
        val acquisition = entry.book ?: return false
        withContext(Dispatchers.IO) { downloadsDir.mkdirs() }
        val temp = File(downloadsDir, "${UUID.randomUUID()}.part")
        try {
            var percent = -1
            client.download(server, acquisition.url, temp) { done, total ->
                // Whole percents only: the library redraws for each change.
                val now = if (total > 0) (done * 100 / total).toInt() else -1
                if (now != percent) {
                    percent = now
                    _status.value = status.copy(progress = if (now >= 0) now / 100f else null)
                }
            }
            val name = bookFileName(entry.title, acquisition.type)
            val result = withContext(Dispatchers.IO) {
                temp.inputStream().use { importer.import(it, name, BookSource.OPDS, entry.id) }
            }
            if (result is BookImporter.Result.Added) {
                // Handed to the reader when first opened; nothing here can make the library drop it.
                val book = importer.restoreFor(result.book)
                followServer(entry, book)
                syncProgress(book)
                return true
            }
            if (result is BookImporter.Result.NoSpace) throw IOException("Not enough free space")
            // A copy of a book already in the library, or a file the library can't read: don't
            // download it again on every start.
            bookDao.insertRemoved(RemovedBookEntity(BookSource.OPDS, entry.id, now()))
            return false
        } finally {
            withContext(Dispatchers.IO) { temp.delete() }
        }
    }

    companion object {
        /** At most one run per this interval, however often the app is opened. */
        const val MIN_INTERVAL_MS = 10 * 60 * 1000L

        /**
         * "Import older books" reads at most this many pages (Calibre-Web: 60 books each); still
         * older books are left for browsing.
         */
        const val MAX_PAGES = 100

        /** A [check] compares titles on at most this many pages (Calibre-Web: 60 books each), so that it stays a matter of seconds. */
        const val CHECK_PAGES = 20

        /**
         * A catalogue's first run reads only this many pages (its newest books); "Import older
         * books" reads the rest, up to [MAX_PAGES].
         */
        const val FIRST_RUN_PAGES = 1

        /**
         * Deletes the `.part` files in [downloadsDir] last written before [before] (when this
         * process started): a kill interrupted their download. A download running now is newer.
         */
        fun sweepStaleDownloads(downloadsDir: File, before: Long) {
            downloadsDir.listFiles { file -> file.name.endsWith(".part") && file.lastModified() < before }
                ?.forEach { it.delete() }
        }

        /**
         * The feed of a catalogue's newest books: the one the start feed links as "new", else
         * Calibre-Web's "Recently added" (`…/opds/new`), else the start feed itself if it lists
         * books.
         */
        fun newestBooksUrl(root: OpdsFeed, rootUrl: String): String? {
            root.newestUrl?.let { return it }
            root.entries.firstNotNullOfOrNull { entry ->
                entry.feedUrl?.takeIf { url -> path(url).trimEnd('/').endsWith("/new") }
            }?.let { return it }
            return rootUrl.takeIf { root.entries.any { it.book != null } }
        }

        private fun path(url: String): String = try {
            URI(url).path.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
}

package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.FollowedSeries
import app.honmani.reader.data.manga.MangaPositions
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaServerNotes
import app.honmani.reader.data.manga.ServerChapter
import app.honmani.reader.data.opds.OpdsClient
import app.honmani.reader.data.opds.OpdsEntry
import app.honmani.reader.data.opds.OpdsException
import app.honmani.reader.data.opds.OpdsRepository
import app.honmani.reader.data.opds.OpdsServer
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Manga from the reader's own servers (Komga, Kavita, any OPDS catalogue with `.cbz` files): chapters are downloaded
 * onto the manga shelf, and a series can be followed. What was taken stays noted after its file is deleted, so a
 * followed series does not bring it back.
 */
class MangaServers(
    private val notes: MangaServerNotes,
    private val repository: OpdsRepository,
    private val client: OpdsClient,
    private val positions: MangaPositions,
    private val store: MangaLibraryStore,
    private val dataDir: File,
    private val downloadsDir: File,
    private val scope: CoroutineScope,
    /** Whether a check nobody asked for may download now (not on mobile data, by default). */
    private val networkAllowed: () -> Boolean = { true },
    /** Whether the page read to is exchanged with the server a chapter came from. */
    private val keepsPlaces: () -> Boolean = { true },
    /** A chapter is new on the shelf. */
    private val onAdded: () -> Unit = {},
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** One chapter after the other: a home server and the phone's memory are both small. */
    private val downloading = Mutex()

    /** The app's start, a refresh and the open chapter may want the same one. */
    private val exchanging = Mutex()
    private var job: Job? = null
    private var lastCheck = 0L

    val followed: Flow<List<FollowedSeries>> = notes.state.map { it.followed }

    /** The chapters that are on the shelf now, by [keyOf]. */
    val onShelf: Flow<Map<String, ServerChapter>> = combine(notes.state, store.state) { noted, library ->
        val there = library.chapters.filter { it.isDownloaded }.mapTo(HashSet()) { it.seriesId to it.canonicalChapterKey }
        noted.taken.filterValues { (it.series to it.chapter) in there }
    }

    /** The chapter being fetched for a followed series. */
    private val _fetching = MutableStateFlow<String?>(null)
    val fetching: StateFlow<String?> = _fetching.asStateFlow()

    /** How many chapters of followed series have just come. */
    private val _arrived = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val arrived: SharedFlow<Int> = _arrived.asSharedFlow()

    /** Where [entry]'s chapter is on the shelf; null if it is not. */
    suspend fun find(server: String, entry: OpdsEntry): ServerChapter? = entry.comic?.let { onShelf.first()[keyOf(server, it.url)] }

    /** Downloads [entry]'s chapter onto the shelf, as one of [series] if the list it stands in is a series. */
    suspend fun download(catalog: Long, server: OpdsServer, entry: OpdsEntry, series: String?, onProgress: (Long, Long) -> Unit = { _, _ -> }): MangaChapter {
        val comic = requireNotNull(entry.comic)
        return downloading.withLock {
            withContext(Dispatchers.IO) { downloadsDir.mkdirs() }
            val temp = File(downloadsDir, "${UUID.randomUUID()}.part")
            try {
                val suggested = client.download(server, comic.url, temp, MangaArchive.MAX_IMPORT_CBZ_BYTES, onProgress)
                val name = chapterFileName(comic.url) ?: suggested?.takeIf(MangaArchive::isArchiveFileName) ?: "${entry.title}.cbz"
                val stem = name.substringBeforeLast('.')
                withContext(Dispatchers.IO) {
                    val chapter = temp.inputStream().use { importMangaFile(store, dataDir, it, name, series ?: seriesInTitle(entry.title, stem)) }
                    notes.change { it.copy(taken = it.taken + (keyOf(server.url, comic.url) to ServerChapter(chapter.seriesId, chapter.canonicalChapterKey, catalog, comic.url))) }
                    onAdded()
                    chapter
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { temp.delete() }
            }
        }
    }

    /** All chapters of the series at [url], over all pages of its list. */
    suspend fun chaptersAt(server: OpdsServer, url: String): List<OpdsEntry> {
        val found = LinkedHashMap<String, OpdsEntry>()
        var next: String? = url
        var pages = 0
        while (next != null && pages++ < MAX_PAGES) {
            val feed = client.feed(server, next)
            feed.entries.filter { it.comic != null }.forEach { found.putIfAbsent(it.id, it) }
            next = feed.nextUrl?.takeIf { it != next }
        }
        return found.values.toList()
    }

    /** From now on new chapters come by themselves; those [there] already do not count as new. */
    fun follow(series: FollowedSeries, server: OpdsServer, there: List<OpdsEntry>) = notes.change { saved ->
        saved.copy(
            followed = saved.followed.filterNot { it.url == series.url } + series,
            seen = saved.seen + there.mapNotNull { entry -> entry.comic?.let { keyOf(server.url, it.url) } },
        )
    }

    fun unfollow(url: String) = notes.change { saved -> saved.copy(followed = saved.followed.filterNot { it.url == url }) }

    /** Looks for new chapters of the followed series and for pages read on another device, at most every ten minutes unless [asked]. */
    @Synchronized
    fun check(asked: Boolean = false): Job? {
        job?.takeIf { it.isActive }?.let { return it }
        val news = notes.state.value.followed.isNotEmpty() && networkAllowed()
        if (!news && notes.state.value.taken.isEmpty()) return null
        if (!asked && lastCheck != 0L && now() - lastCheck < MIN_INTERVAL_MS) return null
        lastCheck = now()
        return scope.launch {
            exchangePlaces()
            if (news) fetchNew()
        }.also { job = it }
    }

    /**
     * Before a chapter is read: its page on the server, if it was read on there meanwhile; null: stay. A chapter
     * finished there is marked so, but opens where the reader opened it.
     */
    suspend fun pull(seriesId: String, chapterKey: String): Int? {
        val notes = notesOf(seriesId, chapterKey).ifEmpty { return null }
        val before = store.chapterOf(seriesId, chapterKey) ?: return null
        if (notes.count { (key, taken) -> exchangeQuietly(key, taken) } == 0) return null
        val after = store.chapterOf(seriesId, chapterKey) ?: return null
        return after.lastPage.takeIf { it != before.lastPage && after.status != MangaReadStatus.COMPLETED }
    }

    /** After pages were turned: tells the server; without a connection, on the next [check]. */
    fun send(seriesId: String, chapterKey: String) {
        val here = store.chapterOf(seriesId, chapterKey)?.let(MangaPositions::placeOf)
        for ((key, taken) in notesOf(seriesId, chapterKey)) if (taken.place != here) scope.launch { exchangeQuietly(key, taken) }
    }

    /** The same chapter on every server it was taken from. */
    private fun notesOf(seriesId: String, chapterKey: String): List<Map.Entry<String, ServerChapter>> =
        if (!keepsPlaces()) emptyList() else notes.state.value.taken.entries.filter { (_, it) -> it.series == seriesId && it.chapter == chapterKey && positions.supports(it.url) }

    /** All chapters that can still change, one after the other. */
    internal suspend fun exchangePlaces() {
        if (!keepsPlaces()) return
        val unreachable = HashSet<Long>()
        for ((key, taken) in notes.state.value.taken) {
            if (taken.catalog in unreachable || !positions.supports(taken.url)) continue
            val chapter = store.chapterOf(taken.series, taken.chapter)?.takeIf { it.isDownloaded } ?: continue
            if (chapter.status == MangaReadStatus.COMPLETED && taken.place == MangaPositions.placeOf(chapter)) continue
            if (!exchangeQuietly(key, taken)) unreachable += taken.catalog
        }
    }

    /** False if the server could not be asked. */
    private suspend fun exchangeQuietly(key: String, taken: ServerChapter): Boolean = try {
        exchanging.withLock { exchange(key, taken) }
        true
    } catch (e: OpdsException) {
        HonmaniLog.i(TAG, "The page was not exchanged: ${e.reason}")
        false
    } catch (e: IOException) {
        HonmaniLog.i(TAG, "The page was not exchanged: ${e.message}")
        false
    }

    private suspend fun exchange(key: String, taken: ServerChapter) {
        val server = repository.server(taken.catalog) ?: return
        val chapter = store.chapterOf(taken.series, taken.chapter)?.takeIf { it.isDownloaded && it.pageCount > 0 } ?: return
        val file = chapter.fileHandle?.let(::File)?.takeIf { it.isFile } ?: return
        val last = notes.state.value.taken[key]?.place ?: return
        val there = positions.read(server, taken.url, file, chapter.pageCount) ?: return
        // Read again: pages may have been turned while the server was asked.
        val here = MangaPositions.placeOf(store.chapterOf(taken.series, taken.chapter) ?: return)
        // Being read once more there: here it stays read, and that place there is not to be lost.
        if (here == last && here > chapter.pageCount && there in 1..chapter.pageCount) return
        val place = MangaPositions.merged(here, there, last)
        if (place != here) {
            if (place == 0) {
                store.markChapterStatus(taken.series, taken.chapter, MangaReadStatus.UNREAD)
            } else {
                store.recordProgress(taken.series, taken.chapter, pageIndex = place.coerceAtMost(chapter.pageCount) - 1, completed = place > chapter.pageCount)
            }
        }
        if (place != there) positions.write(server, taken.url, file, place, chapter.pageCount)
        notes.change { noted -> noted.taken[key]?.let { noted.copy(taken = noted.taken + (key to it.copy(place = place))) } ?: noted }
    }

    internal suspend fun fetchNew(): Int {
        var added = 0
        try {
            for (series in notes.state.value.followed) added += fetchNew(series)
        } finally {
            _fetching.value = null
        }
        if (added > 0) _arrived.tryEmit(added)
        return added
    }

    private suspend fun fetchNew(series: FollowedSeries): Int {
        // A server that was removed takes its series with it.
        val server = repository.server(series.catalog) ?: run {
            unfollow(series.url)
            return 0
        }
        var added = 0
        try {
            for (entry in chaptersAt(server, series.url)) {
                val key = keyOf(server.url, entry.comic!!.url)
                val known = notes.state.value
                if (key in known.taken || key in known.seen) continue
                if (known.followed.none { it.url == series.url }) break
                _fetching.value = series.title
                try {
                    download(series.catalog, server, entry, series.title)
                    added++
                } catch (e: Exception) {
                    if (e is CancellationException || !e.isTheFiles()) throw e
                    // Asked for on every start otherwise.
                    HonmaniLog.w(TAG, "Left out a chapter of a followed series", e)
                    notes.change { it.copy(seen = it.seen + key) }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HonmaniLog.w(TAG, "No new chapters of a followed series", e)
        }
        return added
    }

    /** What is wrong is the file, and will be the next time too; not the connection, the login or this device's memory. */
    private fun Exception.isTheFiles(): Boolean = when {
        FailureReason.ofStorage(this) == FailureReason.NO_SPACE -> false
        this is OpdsException -> reason == OpdsException.Reason.TOO_LARGE || reason == OpdsException.Reason.NOT_A_CATALOGUE
        else -> true
    }

    companion object {
        private const val TAG = "Honmani.manga.servers"
        private const val MAX_PAGES = 100
        private const val MIN_INTERVAL_MS = 10 * 60 * 1000L

        /**
         * Names a file on a server without what the server's own address already says: Kavita's holds the reader's key,
         * which may be changed, and http may become https.
         */
        fun keyOf(serverUrl: String, url: String): String {
            val server = serverUrl.substringAfter("://")
            val file = url.substringAfter("://")
            val shared = server.commonPrefixWith(file).substringBeforeLast('/', "")
            val rest = if (file.startsWith("$server/")) file.drop(server.length) else file.drop(shared.length)
            return server.substringBefore('/').lowercase() + rest
        }

        /** The name of the file an address ends in; null if it does not look like one. */
        internal fun chapterFileName(url: String): String? =
            runCatching { URI(url).path }.getOrNull()?.substringAfterLast('/')?.takeIf(MangaArchive::isArchiveFileName)

        /** The series a list of chapters belongs to; null for a list of all kinds ("Latest books"). */
        fun seriesOfFeed(url: String, title: String): String? {
            val path = runCatching { URI(url).path }.getOrNull().orEmpty()
            if (!SERIES_FEED.containsMatchIn(path)) return null
            // Kavita: "Title - Storyline", "Title - Volume 1".
            return title.substringBeforeLast(" - Storyline").trim().ifEmpty { null }
        }

        /** In lists of all kinds Komga writes "Series - Chapter", Kavita "◔ Series - Chapter 1 - File". */
        internal fun seriesInTitle(title: String, stem: String): String? = title.removeSuffix(stem)
            .takeIf { it != title && it.endsWith(" - ") }
            ?.removeSuffix(" - ")?.replace(KAVITA_CHAPTER, "")?.trimStart('⭘', '◔', '◑', '◕', '⬤', ' ')?.trim()?.ifEmpty { null }

        private val KAVITA_CHAPTER = Regex(" - (?:Chapter|Volume|Issue|Book) [^ ]+$")

        private val SERIES_FEED = Regex("/series/(?!latest$)[^/]+/?$")
    }
}

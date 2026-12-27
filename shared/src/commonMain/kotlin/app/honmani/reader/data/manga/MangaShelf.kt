package app.honmani.reader.data.manga

import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How far a series on this device is read. */
enum class MangaSeriesStatus { NOT_STARTED, READING, FINISHED }

enum class MangaSort { RECENT, UNREAD, EASIEST, HARDEST, TITLE }

/** A series as the shelf shows it, worked out once from the whole library. */
data class MangaShelfEntry(
    val series: MangaSeries,
    val status: MangaSeriesStatus,
    /** Chapters read, whether or not they are still on the device. */
    val read: Int,
    /** Chapters on the device, and those of them that are not read. */
    val downloaded: Int,
    val unread: Int,
) {
    val onDevice: Boolean get() = downloaded > 0

    /** Chapters read or waiting to be. */
    val known: Int get() = read + unread
    val progress: Float get() = if (known == 0) 0f else read.toFloat() / known
}

object MangaShelf {
    fun entries(library: MangaLibrarySnapshot): List<MangaShelfEntry> {
        val chapters = library.chapters.groupBy { it.seriesId }
        return library.series.map { series ->
            val own = chapters[series.seriesId].orEmpty()
            val read = own.count { it.status == MangaReadStatus.COMPLETED }
            val halfRead = own.any { it.status == MangaReadStatus.IN_PROGRESS }
            val unread = own.count { it.isDownloaded && it.status != MangaReadStatus.COMPLETED }
            MangaShelfEntry(
                series = series,
                status = when {
                    read == 0 && !halfRead -> MangaSeriesStatus.NOT_STARTED
                    unread == 0 && !halfRead -> MangaSeriesStatus.FINISHED
                    else -> MangaSeriesStatus.READING
                },
                read = read,
                downloaded = own.count { it.isDownloaded },
                unread = unread,
            )
        }
    }

    /** [difficulty]: a series' grade; those without one come last. */
    fun sorted(entries: List<MangaShelfEntry>, sort: MangaSort, difficulty: (String) -> Int? = { null }): List<MangaShelfEntry> {
        val byTitle = compareBy(NaturalOrderComparator) { entry: MangaShelfEntry -> entry.series.title }
        val grade = { entry: MangaShelfEntry -> difficulty(entry.series.seriesId) }
        return entries.sortedWith(
            when (sort) {
                MangaSort.RECENT -> compareByDescending<MangaShelfEntry> { it.series.lastReadAt }
                MangaSort.UNREAD -> compareByDescending { it.unread }
                MangaSort.EASIEST -> compareBy(nullsLast()) { grade(it) }
                MangaSort.HARDEST -> compareBy(nullsLast(reverseOrder())) { grade(it) }
                MangaSort.TITLE -> byTitle
            }.then(byTitle),
        )
    }

    /** By title or another title, whatever the case, the spaces and hiragana or katakana. */
    fun matches(series: MangaSeries, query: String): Boolean {
        val wanted = normalize(query)
        return wanted.isEmpty() || (series.altTitles + series.title).any { wanted in normalize(it) }
    }

    /**
     * The chapters to read the text of in advance: the next [AHEAD] unread ones of each series being read, the last
     * read first, then one of each series not started, which is enough to grade it.
     */
    fun toReadAhead(library: MangaLibrarySnapshot): List<MangaChapter> {
        val chapters = library.chapters.groupBy { it.seriesId }
        return entries(library).filter { it.onDevice }.sortedByDescending { it.series.lastReadAt }.flatMap { entry ->
            val started = entry.status != MangaSeriesStatus.NOT_STARTED
            val unread = chapters[entry.series.seriesId].orEmpty()
                .filter { it.isDownloaded && it.status != MangaReadStatus.COMPLETED }
                .sortedWith(compareBy<MangaChapter> { it.chapterNumber ?: Float.MAX_VALUE }.thenBy(NaturalOrderComparator) { it.title })
            // Chapters skipped long ago don't hold up the ones after the furthest read.
            val furthest = entry.series.highestChapterRead
            val next = unread.filter { it.status == MangaReadStatus.IN_PROGRESS || furthest == null || (it.chapterNumber ?: Float.MAX_VALUE) > furthest }
            next.ifEmpty { unread }.take(if (started) AHEAD else 1).map { started to it }
        }.sortedByDescending { it.first }.map { it.second }
    }

    /**
     * Whether Mihon's backups, the only place it tells what was read, lie next to this folder instead of in it:
     * Honmani may only look into the folder the reader chose.
     */
    fun hidesMihonBackups(folder: MangaWatchedFolder): Boolean =
        folder.treeHandle.startsWith("content://") &&
            (WatchedFolder.pathOf(folder.treeHandle) ?: folder.displayName).trimEnd('/').substringAfterLast('/').equals("downloads", ignoreCase = true)

    /** Whether [folder] lies somewhere in [other]. */
    fun isInside(folder: MangaWatchedFolder, other: MangaWatchedFolder): Boolean {
        val inner = volumeAndPath(folder) ?: return false
        val outer = volumeAndPath(other) ?: return false
        return inner.first == outer.first && inner.second != outer.second &&
            (outer.second.isEmpty() || inner.second.startsWith(outer.second + "/"))
    }

    private fun volumeAndPath(folder: MangaWatchedFolder): Pair<String, String>? {
        val handle = folder.treeHandle
        if (!handle.startsWith("content://")) return "" to handle.replace('\\', '/').trimEnd('/')
        if (!handle.startsWith("content://com.android.externalstorage.documents/")) return null
        val volume = handle.trimEnd('/').substringAfterLast('/').replace("%3a", "%3A").substringBefore("%3A").substringBefore(':')
        return volume to WatchedFolder.pathOf(handle).orEmpty().trimEnd('/')
    }

    private fun normalize(text: String): String =
        JapaneseText.toHiragana(MangaSeriesId.normalizeTitle(text)).filterNot { it.isWhitespace() }

    const val AHEAD = 3
}

/** How the library's manga side was left, and whether text is read in advance; for this device only. */
class MangaShelfSettings(private val store: KeyValueStore) {
    private val _open = MutableStateFlow(store.getBoolean(KEY_OPEN, false))

    /** Whether the library shows manga instead of books. */
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private val _reading = MutableStateFlow<Boolean?>(null)

    /** What is being read, true for manga and false for a book; null at home. Not stored. */
    val reading: StateFlow<Boolean?> = _reading.asStateFlow()

    private val _sort = MutableStateFlow(
        MangaSort.entries.firstOrNull { it.name == store.getString(KEY_SORT, null) } ?: MangaSort.RECENT,
    )
    val sort: StateFlow<MangaSort> = _sort.asStateFlow()

    private val _readAhead = MutableStateFlow(store.getBoolean(KEY_READ_AHEAD, false))

    /** Reads the text of the next chapters before they are opened. */
    val readAhead: StateFlow<Boolean> = _readAhead.asStateFlow()

    private val _cropMargins = MutableStateFlow(store.getBoolean(KEY_CROP, false))

    /** Pages are shown without their empty edges. */
    val cropMargins: StateFlow<Boolean> = _cropMargins.asStateFlow()

    private val _onlineCovers = MutableStateFlow(store.getBoolean(KEY_ONLINE_COVERS, false))

    /** Looks for missing covers on AniList, which is told the titles; the reader agrees to that on each device. */
    val onlineCovers: StateFlow<Boolean> = _onlineCovers.asStateFlow()

    private val _dismissedContinue = MutableStateFlow(store.getString(KEY_DISMISSED, null))

    /** "series/chapter" whose Continue bubble was swiped away. */
    val dismissedContinue: StateFlow<String?> = _dismissedContinue.asStateFlow()

    private val _backupHintDismissed = MutableStateFlow(store.getBoolean(KEY_BACKUP_HINT, false))
    val backupHintDismissed: StateFlow<Boolean> = _backupHintDismissed.asStateFlow()

    fun setOpen(open: Boolean) {
        if (_open.value == open) return
        store.edit { putBoolean(KEY_OPEN, open) }
        _open.value = open
    }

    fun setReading(manga: Boolean?) {
        _reading.value = manga
    }

    fun setSort(sort: MangaSort) {
        store.edit { putString(KEY_SORT, sort.name) }
        _sort.value = sort
    }

    fun setReadAhead(on: Boolean) {
        store.edit { putBoolean(KEY_READ_AHEAD, on) }
        _readAhead.value = on
    }

    fun setCropMargins(on: Boolean) {
        store.edit { putBoolean(KEY_CROP, on) }
        _cropMargins.value = on
    }

    fun setOnlineCovers(on: Boolean) {
        store.edit { putBoolean(KEY_ONLINE_COVERS, on) }
        _onlineCovers.value = on
    }

    fun dismissContinue(key: String) {
        store.edit { putString(KEY_DISMISSED, key) }
        _dismissedContinue.value = key
    }

    fun dismissBackupHint() {
        store.edit { putBoolean(KEY_BACKUP_HINT, true) }
        _backupHintDismissed.value = true
    }

    private companion object {
        const val KEY_OPEN = "manga_shelf_open"
        const val KEY_SORT = "manga_shelf_sort"
        const val KEY_READ_AHEAD = "manga_read_ahead"
        const val KEY_CROP = "manga_crop_margins"
        const val KEY_ONLINE_COVERS = "manga_online_covers"
        const val KEY_DISMISSED = "manga_dismissed_continue"
        const val KEY_BACKUP_HINT = "manga_backup_hint_dismissed"
    }
}

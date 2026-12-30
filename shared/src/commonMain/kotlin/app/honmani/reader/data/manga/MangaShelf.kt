package app.honmani.reader.data.manga

import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.lookup.Romaji
import app.honmani.reader.platform.KeyValueStore
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How far a series on this device is read. */
enum class MangaSeriesStatus { NOT_STARTED, READING, FINISHED }

enum class MangaSort { RECENT, NEW_CHAPTERS, ADDED, UNREAD, EASIEST, HARDEST, TITLE }

/** A series as the shelf shows it, worked out once from the whole library. */
data class MangaShelfEntry(
    val series: MangaSeries,
    val status: MangaSeriesStatus,
    /** Chapters read, whether or not they are still on the device. */
    val read: Int,
    /** Chapters on the device, and those of them that are not read. */
    val downloaded: Int,
    val unread: Int,
    /** When the newest of its chapters came to this device; 0 if not known. */
    val newestChapterAt: Long = 0L,
    /** Its only chapter, begun: how far that is read says more than "0 of 1". */
    val begun: MangaChapter? = null,
) {
    val onDevice: Boolean get() = downloaded > 0

    /** Chapters read or waiting to be. */
    val known: Int get() = read + unread
    val progress: Float get() = when {
        begun != null -> (begun.lastPage + 1f) / begun.pageCount
        known == 0 -> 0f
        else -> read.toFloat() / known
    }.coerceIn(0f, 1f)

    /** Partly read, so that a bar has something to show. */
    val underWay: Boolean get() = progress > 0f && progress < 1f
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
                    // One begun that is no longer here holds nothing up.
                    unread == 0 -> MangaSeriesStatus.FINISHED
                    else -> MangaSeriesStatus.READING
                },
                read = read,
                downloaded = own.count { it.isDownloaded },
                unread = unread,
                begun = own.singleOrNull()?.takeIf { it.status == MangaReadStatus.IN_PROGRESS && it.pageCount > 0 },
                newestChapterAt = own.maxOfOrNull { if (it.isDownloaded) it.addedAt else 0L } ?: 0L,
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
                MangaSort.NEW_CHAPTERS -> compareByDescending { it.newestChapterAt }
                MangaSort.ADDED -> compareByDescending { it.series.addedAt }
                MangaSort.UNREAD -> compareByDescending { it.unread }
                MangaSort.EASIEST -> compareBy(nullsLast()) { grade(it) }
                MangaSort.HARDEST -> compareBy(nullsLast(reverseOrder())) { grade(it) }
                MangaSort.TITLE -> byTitle
            }.then(byTitle),
        )
    }

    /** The reader's own shelves that have something on them. */
    fun categories(entries: List<MangaShelfEntry>): List<String> =
        entries.flatMap { it.series.categories.orEmpty() }.distinct().sortedWith(NaturalOrderComparator)

    /** The chapters read here or in Mihon, the last read first ([MangaChapter.readAt]). */
    fun history(library: MangaLibrarySnapshot): List<MangaRead> {
        val series = library.series.associateBy { it.seriesId }
        return library.chapters
            .filter { it.readAt > 0L }
            .sortedByDescending { it.readAt }
            .take(HISTORY)
            .mapNotNull { chapter -> series[chapter.seriesId]?.let { MangaRead(it, chapter) } }
    }

    /** By title or another title, whatever the case, the spaces and hiragana or katakana; kana also in Latin letters (burakku). */
    fun matches(series: MangaSeries, query: String): Boolean {
        val wanted = normalize(query)
        val titles = series.altTitles + series.title
        if (wanted.isEmpty() || titles.any { wanted in normalize(it) }) return true
        val romaji = if (Romaji.isRomaji(query)) Romaji.loose(query) else ""
        return romaji.isNotEmpty() && titles.any { romaji in Romaji.loose(Romaji.fromKana(it)) }
    }

    /** A chapter to read pages of, from its start until [pages] of it are read. */
    data class Sample(val chapter: MangaChapter, val pages: Int)

    /**
     * The next chapters of each series with too little text to tell how difficult it is: fewer than [SAMPLE_PAGES]
     * pages, of which [kept] says how many a chapter has.
     */
    fun toSample(library: MangaLibrarySnapshot, kept: (MangaChapter) -> Int): List<Sample> {
        val pages = library.chapters.filter { it.isDownloaded }.associateWith(kept)
        val ofSeries = pages.entries.groupBy({ it.key.seriesId }, { it.value }).mapValues { it.value.sum() }
        return unreadNext(library).flatMap { (_, next) ->
            val missing = SAMPLE_PAGES - (next.firstOrNull()?.let { ofSeries[it.seriesId] } ?: 0)
            if (missing <= 0) return@flatMap emptyList()
            next.filter { val has = pages[it] ?: 0; has == 0 || has < it.pageCount }.take(AHEAD).map { Sample(it, (pages[it] ?: 0) + missing) }
        }
    }

    /** So many pages hold the 500 words a level needs, unless a manga says very little. */
    const val SAMPLE_PAGES = 40

    /**
     * The chapters to read the text of in advance: the next [AHEAD] unread ones of each series being read, the last
     * read first, then one of each series not started, which is enough to grade it.
     */
    fun toReadAhead(library: MangaLibrarySnapshot): List<MangaChapter> =
        unreadNext(library).flatMap { (started, next) -> next.take(if (started) AHEAD else 1) }

    /** The unread chapters of each series on the device in reading order, and whether it is begun: those first, the last read before the others. */
    private fun unreadNext(library: MangaLibrarySnapshot): List<Pair<Boolean, List<MangaChapter>>> {
        val chapters = library.chapters.groupBy { it.seriesId }
        return entries(library).filter { it.onDevice && !it.series.hidden }.sortedByDescending { it.series.lastReadAt }.map { entry ->
            val started = entry.status != MangaSeriesStatus.NOT_STARTED
            val unread = chapters[entry.series.seriesId].orEmpty()
                .filter { it.isDownloaded && it.status != MangaReadStatus.COMPLETED }
                .sortedWith(compareBy<MangaChapter> { it.chapterNumber ?: Float.MAX_VALUE }.thenBy(NaturalOrderComparator) { it.title })
            // Chapters skipped long ago don't hold up the ones after the furthest read.
            val furthest = entry.series.highestChapterRead
            val next = unread.filter { it.status == MangaReadStatus.IN_PROGRESS || furthest == null || (it.chapterNumber ?: Float.MAX_VALUE) > furthest }
            started to next.ifEmpty { unread }
        }.sortedByDescending { it.first }
    }

    /**
     * Whether this reader finished enough chapters for a list of them to be worth offering.
     */
    fun readsRegularly(library: MangaLibrarySnapshot): Boolean =
        library.chapters.asSequence().filter { it.status == MangaReadStatus.COMPLETED }.take(OFFER_LIST_AFTER).count() == OFFER_LIST_AFTER

    private const val OFFER_LIST_AFTER = 3

    /**
     * Whether Mihon's backups, the only place it tells what was read, lie next to this folder instead of in it:
     * Honmani may only look into the folder the reader chose.
     */
    fun hidesMihonBackups(folder: MangaWatchedFolder): Boolean =
        folder.treeHandle.startsWith("content://") &&
            (WatchedFolder.pathOf(folder.treeHandle) ?: folder.displayName).trimEnd('/').substringAfterLast('/').equals("downloads", ignoreCase = true)

    /** Whether Mihon downloads into this folder: it has its backups ([newestBackup] is not 0) or the name it gives its own. */
    fun isMihons(folder: MangaWatchedFolder, newestBackup: Long = 0L): Boolean {
        if (newestBackup > 0L) return true
        val names = (WatchedFolder.pathOf(folder.treeHandle) ?: folder.displayName).replace('\\', '/').trimEnd('/').split('/')
        return names.last().equals("downloads", ignoreCase = true) || names.any { name -> MIHONS.any { name.contains(it, ignoreCase = true) } }
    }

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

    /** [chapters], in reading order, as the series' list shows them. */
    fun listed(chapters: List<MangaChapter>, filter: MangaChapterFilter, newestFirst: Boolean): List<MangaChapter> {
        val shown = when (filter) {
            MangaChapterFilter.ALL -> chapters
            MangaChapterFilter.UNREAD -> chapters.filter { it.status != MangaReadStatus.COMPLETED }
            MangaChapterFilter.BOOKMARKED -> chapters.filter { it.bookmarked }
        }
        return if (newestFirst) shown.asReversed() else shown
    }

    /** The keys of all [chapters], in reading order, up to the last one of [selected]. */
    fun upTo(chapters: List<MangaChapter>, selected: Set<String>): List<String> {
        val last = chapters.indexOfLast { it.canonicalChapterKey in selected }
        return chapters.take(last + 1).map { it.canonicalChapterKey }
    }

    private fun normalize(text: String): String =
        JapaneseText.toHiragana(MangaSeriesId.normalizeTitle(text)).filterNot { it.isWhitespace() }

    const val AHEAD = 3

    /** Mihon, what it was before, and an app built on it that keeps its folders the same way. */
    private val MIHONS = listOf("mihon", "tachiyomi", "chimahon")
    private const val HISTORY = 200
}

/** A chapter that was read, for the list of what was read when. */
data class MangaRead(val series: MangaSeries, val chapter: MangaChapter)

/** What is around the pages. */
enum class MangaBackground { DARK, BLACK, WHITE }

/** Which chapters of a series its list shows, and in which order. */
enum class MangaChapterFilter { ALL, UNREAD, BOOKMARKED }

/** How the screen may turn while manga is read. */
enum class MangaRotation { AUTO, PORTRAIT, LANDSCAPE }

/**
 * What a tap on the left or right edge of a page does: turns to that side, always goes on, or nothing of its own.
 * [BANDS]: the whole upper third goes back and the lower one on, between them as [SIDES] (Mihon's "L shaped").
 */
enum class MangaEdgeTaps { SIDES, ONWARD, BANDS, OFF }

/** How much of the window's width a strip of pages leaves free at each side. */
enum class MangaStripRoom(val share: Float) { NONE(0f), SOME(0.08f), MORE(0.16f) }

/** How the pages look on screen: [dim] and [warm] from 0 (as drawn) to 1. */
data class MangaPageLook(val dim: Float = 0f, val warm: Float = 0f, val inverted: Boolean = false, val grey: Boolean = false) {
    val plain: Boolean get() = dim <= 0f && warm <= 0f && !inverted && !grey

    /**
     * The page's colours as a 4x5 matrix: without colour and inverted first, then less blue (and a little less green) for warmth,
     * then darker. [MAX_DIM] keeps the darkest page readable.
     */
    fun matrix(): FloatArray {
        val light = 1f - dim.coerceIn(0f, 1f) * MAX_DIM
        val warmth = warm.coerceIn(0f, 1f)
        val gains = floatArrayOf(light, light * (1f - 0.18f * warmth), light * (1f - 0.55f * warmth))
        return FloatArray(20).also { m ->
            for (channel in 0..2) {
                val gain = if (inverted) -gains[channel] else gains[channel]
                if (grey) LIGHTNESS.forEachIndexed { from, share -> m[channel * 5 + from] = gain * share } else m[channel * 5 + channel] = gain
                m[channel * 5 + 4] = if (inverted) 255f * gains[channel] else 0f
            }
            m[18] = 1f
        }
    }

    private companion object {
        const val MAX_DIM = 0.8f

        /** How bright red, green and blue look (Rec. 709). */
        val LIGHTNESS = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
    }
}

/** How large a page is shown before the reader zooms: all of it, or as wide or as high as the screen. */
enum class MangaPageFit { WHOLE, WIDTH, HEIGHT }

/** What becomes of a page wider than high, usually two pages scanned as one, on an upright screen. */
enum class MangaWidePages { WHOLE, HALVES }

/** How the library's manga side was left, and whether text is read in advance; for this device only. */
class MangaShelfSettings(private val store: KeyValueStore) {
    private val _open = MutableStateFlow(store.getBoolean(KEY_OPEN, false))

    /** Whether the library shows manga instead of books. */
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private val _named = MutableStateFlow(_open.value)

    /** What the library's tab is called: as [open], but from the moment the pages start to slide. Not stored. */
    val named: StateFlow<Boolean> = _named.asStateFlow()

    private val _tinted = MutableStateFlow(_open.value)

    /** Whether the screen has manga's colour: from the tap on, where [open] waits for the end of the slide. */
    val tinted: StateFlow<Boolean> = _tinted.asStateFlow()

    fun setTinted(manga: Boolean) {
        _tinted.value = manga
    }

    fun setNamed(manga: Boolean) {
        _named.value = manga
    }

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

    private val _panels = MutableStateFlow(store.getBoolean(KEY_PANELS, false))

    /** A page is read one panel after the other, each as large as the screen allows. */
    val panelByPanel: StateFlow<Boolean> = _panels.asStateFlow()

    private val _wholeFirst = MutableStateFlow(store.getBoolean(KEY_WHOLE_FIRST, false))

    /** Panel by panel begins every page with the whole of it. */
    val wholePageFirst: StateFlow<Boolean> = _wholeFirst.asStateFlow()

    private val _pageFit = MutableStateFlow(
        MangaPageFit.entries.firstOrNull { it.name == store.getString(KEY_PAGE_FIT, null) } ?: MangaPageFit.WHOLE,
    )
    val pageFit: StateFlow<MangaPageFit> = _pageFit.asStateFlow()

    private val _widePages = MutableStateFlow(
        MangaWidePages.entries.firstOrNull { it.name == store.getString(KEY_WIDE_PAGES, null) } ?: MangaWidePages.WHOLE,
    )
    val widePages: StateFlow<MangaWidePages> = _widePages.asStateFlow()

    // "milliseconds per page/pages counted"
    private val _pace = MutableStateFlow(
        store.getString(KEY_PACE, null)?.split('/')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 }?.let { it[0] to it[1] } ?: (0L to 0L),
    )

    /** How long a page takes the reader, lookups included, in milliseconds; null until a few have been read. */
    val millisPerPage: Long? get() = _pace.value.let { (millis, pages) -> millis.takeIf { pages >= PACE_PAGES } }

    /** [pages] were read in [millis]; the last ones count the most. */
    fun noteRead(pages: Int, millis: Long) {
        if (pages <= 0) return
        val (before, count) = _pace.value
        val weight = 1.0 / (count + 1).coerceAtMost(PACE_MEMORY)
        val next = (before + (millis / pages - before) * weight).toLong() to count + 1
        store.edit { putString(KEY_PACE, "${next.first}/${next.second}") }
        _pace.value = next
    }

    private val _pairSideways = MutableStateFlow(store.getBoolean(KEY_PAIR_SIDEWAYS, true))

    /** A series read page by page from right to left shows two pages next to each other while the screen is wider than high. */
    val pairSideways: StateFlow<Boolean> = _pairSideways.asStateFlow()

    private val _serverPlaces = MutableStateFlow(store.getBoolean(KEY_SERVER_PLACES, true))

    /** The page read to is exchanged with the reader's own server the chapter came from. */
    val serverPlaces: StateFlow<Boolean> = _serverPlaces.asStateFlow()

    private val _onlineCovers = MutableStateFlow(store.getBoolean(KEY_ONLINE_COVERS, false))

    /** Looks for missing covers on AniList, which is told the titles; the reader agrees to that on each device. */
    val onlineCovers: StateFlow<Boolean> = _onlineCovers.asStateFlow()

    private val _dismissedContinue = MutableStateFlow(store.getString(KEY_DISMISSED, null))

    /** "series/chapter" whose Continue bubble was swiped away. */
    val dismissedContinue: StateFlow<String?> = _dismissedContinue.asStateFlow()

    private val _backupHintDismissed = MutableStateFlow(store.getBoolean(KEY_BACKUP_HINT, false))
    val backupHintDismissed: StateFlow<Boolean> = _backupHintDismissed.asStateFlow()

    private val _coversOffered = MutableStateFlow(store.getBoolean(KEY_COVERS_OFFERED, false))

    /** The shelf's offer to look for covers online was answered, there or at the switch: it comes once. */
    val coversOffered: StateFlow<Boolean> = _coversOffered.asStateFlow()

    private val _trackingOffered = MutableStateFlow(store.getBoolean(KEY_TRACKING_OFFERED, false))

    /** The shelf's offer to keep the reader's AniList up to date was answered: it comes once. */
    val trackingOffered: StateFlow<Boolean> = _trackingOffered.asStateFlow()

    /** Whether to say once more that every word can be tapped; counts as said. */
    fun takeWordsHint(): Boolean {
        val said = store.getInt(KEY_WORDS_HINT, 0)
        if (said >= WORDS_HINTS) return false
        store.edit { putInt(KEY_WORDS_HINT, said + 1) }
        return true
    }

    /** The reader did it. */
    fun wordsHintDone() {
        if (store.getInt(KEY_WORDS_HINT, 0) < WORDS_HINTS) store.edit { putInt(KEY_WORDS_HINT, WORDS_HINTS) }
    }

    private val _look = MutableStateFlow(
        MangaPageLook(store.getInt(KEY_DIM, 0) / 100f, store.getInt(KEY_WARM, 0) / 100f, store.getBoolean(KEY_INVERTED, false), store.getBoolean(KEY_GREY, false)),
    )
    val look: StateFlow<MangaPageLook> = _look.asStateFlow()

    private val _background = MutableStateFlow(
        MangaBackground.entries.firstOrNull { it.name == store.getString(KEY_BACKGROUND, null) } ?: MangaBackground.DARK,
    )
    val background: StateFlow<MangaBackground> = _background.asStateFlow()

    private val _rotation = MutableStateFlow(
        MangaRotation.entries.firstOrNull { it.name == store.getString(KEY_ROTATION, null) } ?: MangaRotation.AUTO,
    )
    val rotation: StateFlow<MangaRotation> = _rotation.asStateFlow()

    private val _edgeTaps = MutableStateFlow(
        MangaEdgeTaps.entries.firstOrNull { it.name == store.getString(KEY_EDGE_TAPS, null) } ?: MangaEdgeTaps.SIDES,
    )
    val edgeTaps: StateFlow<MangaEdgeTaps> = _edgeTaps.asStateFlow()

    private val _volumeKeys = MutableStateFlow(store.getString(KEY_VOLUME_KEYS, null)?.toBooleanStrictOrNull())

    /** The volume buttons turn manga pages; null as long as nothing was chosen for manga: as in books. */
    val volumeKeys: StateFlow<Boolean?> = _volumeKeys.asStateFlow()

    private val _pageNumber = MutableStateFlow(store.getBoolean(KEY_PAGE_NUMBER, true))

    /** The page's number stays on screen while the bars are away. */
    val pageNumber: StateFlow<Boolean> = _pageNumber.asStateFlow()

    private val _pairOnlyWide = MutableStateFlow(store.getBoolean(KEY_PAIR_WIDE, true))

    /** Two pages side by side only where the screen is wider than high; one otherwise. */
    val pairOnlyWide: StateFlow<Boolean> = _pairOnlyWide.asStateFlow()

    private val _newestFirst = MutableStateFlow(store.getBoolean(KEY_NEWEST_FIRST, false))
    val newestFirst: StateFlow<Boolean> = _newestFirst.asStateFlow()

    fun setLook(look: MangaPageLook) {
        store.edit {
            putInt(KEY_DIM, (look.dim * 100).roundToInt())
            putInt(KEY_WARM, (look.warm * 100).roundToInt())
            putBoolean(KEY_INVERTED, look.inverted)
            putBoolean(KEY_GREY, look.grey)
        }
        _look.value = look
    }

    fun setBackground(background: MangaBackground) {
        store.edit { putString(KEY_BACKGROUND, background.name) }
        _background.value = background
    }

    fun setRotation(rotation: MangaRotation) {
        store.edit { putString(KEY_ROTATION, rotation.name) }
        _rotation.value = rotation
    }

    fun setEdgeTaps(taps: MangaEdgeTaps) {
        store.edit { putString(KEY_EDGE_TAPS, taps.name) }
        _edgeTaps.value = taps
    }

    private val _straightOn = MutableStateFlow(store.getBoolean(KEY_STRAIGHT_ON, false))

    /** After a chapter's last page the next one opens at once, without the card that announces it. */
    val straightOn: StateFlow<Boolean> = _straightOn.asStateFlow()

    fun setStraightOn(on: Boolean) {
        store.edit { putBoolean(KEY_STRAIGHT_ON, on) }
        _straightOn.value = on
    }

    private val _edgesOverText = MutableStateFlow(store.getBoolean(KEY_EDGES_OVER_TEXT, false))

    /** An edge turns the page even where a speech bubble lies; its words are looked up by holding a finger on them. */
    val edgesOverText: StateFlow<Boolean> = _edgesOverText.asStateFlow()

    fun setEdgesOverText(on: Boolean) {
        store.edit { putBoolean(KEY_EDGES_OVER_TEXT, on) }
        _edgesOverText.value = on
    }

    private val _stripRoom = MutableStateFlow(
        MangaStripRoom.entries.firstOrNull { it.name == store.getString(KEY_STRIP_ROOM, null) } ?: MangaStripRoom.NONE,
    )
    val stripRoom: StateFlow<MangaStripRoom> = _stripRoom.asStateFlow()

    fun setStripRoom(room: MangaStripRoom) {
        store.edit { putString(KEY_STRIP_ROOM, room.name) }
        _stripRoom.value = room
    }

    private val _stripGaps = MutableStateFlow(store.getBoolean(KEY_STRIP_GAPS, false))

    /** The pages of a strip do not touch each other. */
    val stripGaps: StateFlow<Boolean> = _stripGaps.asStateFlow()

    fun setStripGaps(on: Boolean) {
        store.edit { putBoolean(KEY_STRIP_GAPS, on) }
        _stripGaps.value = on
    }

    fun setVolumeKeys(on: Boolean) {
        store.edit { putString(KEY_VOLUME_KEYS, on.toString()) }
        _volumeKeys.value = on
    }

    fun setPageNumber(on: Boolean) {
        store.edit { putBoolean(KEY_PAGE_NUMBER, on) }
        _pageNumber.value = on
    }

    fun setPairOnlyWide(on: Boolean) {
        store.edit { putBoolean(KEY_PAIR_WIDE, on) }
        _pairOnlyWide.value = on
    }

    fun setNewestFirst(on: Boolean) {
        store.edit { putBoolean(KEY_NEWEST_FIRST, on) }
        _newestFirst.value = on
    }

    fun setOpen(open: Boolean) {
        _tinted.value = open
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

    fun setPanelByPanel(on: Boolean) {
        store.edit { putBoolean(KEY_PANELS, on) }
        _panels.value = on
    }

    fun setWholePageFirst(on: Boolean) {
        store.edit { putBoolean(KEY_WHOLE_FIRST, on) }
        _wholeFirst.value = on
    }

    fun setPageFit(fit: MangaPageFit) {
        store.edit { putString(KEY_PAGE_FIT, fit.name) }
        _pageFit.value = fit
    }

    fun setWidePages(pages: MangaWidePages) {
        store.edit { putString(KEY_WIDE_PAGES, pages.name) }
        _widePages.value = pages
    }

    fun setPairSideways(on: Boolean) {
        store.edit { putBoolean(KEY_PAIR_SIDEWAYS, on) }
        _pairSideways.value = on
    }

    fun setServerPlaces(on: Boolean) {
        store.edit { putBoolean(KEY_SERVER_PLACES, on) }
        _serverPlaces.value = on
    }

    fun setOnlineCovers(on: Boolean) {
        store.edit { putBoolean(KEY_ONLINE_COVERS, on) }
        _onlineCovers.value = on
        dismissCoversOffer()
    }

    fun dismissTrackingOffer() {
        store.edit { putBoolean(KEY_TRACKING_OFFERED, true) }
        _trackingOffered.value = true
    }

    fun dismissCoversOffer() {
        store.edit { putBoolean(KEY_COVERS_OFFERED, true) }
        _coversOffered.value = true
    }

    fun dismissContinue(key: String) {
        store.edit { putString(KEY_DISMISSED, key) }
        _dismissedContinue.value = key
    }

    /** The offer to download the text recognition, over a page: once closed it stays away; the bar below still says it. */
    private val _recognitionOffered = MutableStateFlow(store.getBoolean(KEY_RECOGNITION_OFFERED, false))
    val recognitionOffered: StateFlow<Boolean> = _recognitionOffered.asStateFlow()

    fun dismissRecognitionOffer() {
        store.edit { putBoolean(KEY_RECOGNITION_OFFERED, true) }
        _recognitionOffered.value = true
    }

    private val _newSeriesMode = MutableStateFlow(
        MangaReadingMode.entries.firstOrNull { it.name == store.getString(KEY_NEW_SERIES_MODE, null) } ?: MangaReadingMode.RTL_PAGED,
    )

    /** How manga added from now on are read; each can be changed by itself. */
    val newSeriesMode: StateFlow<MangaReadingMode> = _newSeriesMode.asStateFlow()

    fun setNewSeriesMode(mode: MangaReadingMode) {
        store.edit { putString(KEY_NEW_SERIES_MODE, mode.name) }
        _newSeriesMode.value = mode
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
        const val KEY_PANELS = "manga_panel_by_panel"
        const val KEY_WHOLE_FIRST = "manga_panels_whole_first"
        const val KEY_PAGE_FIT = "manga_page_fit"
        const val KEY_WIDE_PAGES = "manga_wide_pages"
        const val KEY_PACE = "manga_page_pace"
        const val PACE_PAGES = 5L
        const val PACE_MEMORY = 30L
        const val KEY_PAIR_SIDEWAYS = "manga_pair_sideways"
        const val KEY_SERVER_PLACES = "manga_server_places"
        const val KEY_ONLINE_COVERS = "manga_online_covers"
        const val KEY_TRACKING_OFFERED = "manga_tracking_offered"
        const val KEY_WORDS_HINT = "manga_words_hint"
        const val WORDS_HINTS = 3
        const val KEY_COVERS_OFFERED = "manga_online_covers_offered"
        const val KEY_DISMISSED = "manga_dismissed_continue"
        const val KEY_DIM = "manga_dim"
        const val KEY_WARM = "manga_warm"
        const val KEY_INVERTED = "manga_inverted"
        const val KEY_GREY = "manga_grey"
        const val KEY_BACKGROUND = "manga_background"
        const val KEY_ROTATION = "manga_rotation"
        const val KEY_EDGE_TAPS = "manga_edge_taps"
        const val KEY_STRAIGHT_ON = "manga_straight_on"
        const val KEY_EDGES_OVER_TEXT = "manga_edges_over_text"
        const val KEY_STRIP_ROOM = "manga_strip_room"
        const val KEY_STRIP_GAPS = "manga_strip_gaps"
        const val KEY_VOLUME_KEYS = "manga_volume_keys"
        const val KEY_PAGE_NUMBER = "manga_page_number"
        const val KEY_PAIR_WIDE = "manga_pair_only_wide"
        const val KEY_NEWEST_FIRST = "manga_chapters_newest_first"
        const val KEY_RECOGNITION_OFFERED = "manga_recognition_offered"
        const val KEY_NEW_SERIES_MODE = "manga_new_series_mode"
        const val KEY_BACKUP_HINT = "manga_backup_hint_dismissed"
    }
}

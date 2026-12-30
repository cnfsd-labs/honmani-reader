package app.honmani.reader.data.manga

import app.honmani.reader.data.backup.BackupMangaChapter
import app.honmani.reader.data.backup.BackupMangaSeries
import app.honmani.reader.data.readStored
import app.honmani.reader.data.writeTextAtomically
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Deterministic strictly-negative `book_id` (`< -1L`, never `Long.MIN_VALUE`) for recording manga
 * reading time and character counts directly in `ReadingDao` without modifying the Room schema.
 *
 * Uses a high-magnitude negative range (`<= -2^32`) so it never collides with `RestoredBooks`
 * sequential waiting book IDs (`-1`, `-2`, ...).
 */
fun mangaStatsBookId(seriesId: String): Long {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("manga:$seriesId".toByteArray(Charsets.UTF_8))
    var raw = 0L
    for (i in 0 until 8) {
        raw = (raw shl 8) or (digest[i].toLong() and 0xFFL)
    }
    val magnitude = (raw and 0x3FFF_FFFF_FFFF_FFFFL) or 0x0000_0001_0000_0000L
    return -magnitude
}

/** Whether [bookId] is one of [mangaStatsBookId]: the same for a series on every device. */
fun isMangaStatsBookId(bookId: Long): Boolean = bookId <= -0x0000_0001_0000_0000L

/** One watched folder (e.g. Mihon root/downloads or a local manga folder). */
@Serializable
data class MangaWatchedFolder(
    val id: String,
    val treeHandle: String,
    val displayName: String,
    val addedAt: Long,
)

/** Persistent manga series metadata decoupled from volatile file handles and Room schemas. */
@Serializable
data class MangaSeries(
    val seriesId: String,
    val title: String,
    val altTitles: List<String> = emptyList(),
    val sourceName: String? = null,
    /** As its files tell (ComicInfo.xml, which Mihon writes too). */
    val author: String? = null,
    val description: String? = null,
    val coverThumbPath: String? = null,
    /** Its folder holds a cover picture. */
    val hasOwnCover: Boolean = false,
    /** When a cover was last looked for online; [MangaLibraryStore.NEVER_ONLINE]: the reader wants none from there. */
    val onlineCoverAt: Long = 0L,
    val highestChapterRead: Float? = null,
    val lastReadAt: Long = 0L,
    val watchedFolderId: String? = null,
    val readingMode: MangaReadingMode = MangaReadingMode.RTL_PAGED,
    /** Two pages side by side are paired from the first page on, instead of leaving the cover alone. */
    val pairedFromCover: Boolean = false,
    /** How the screen turns, whether empty margins are cut and whether it is read panel by panel in this series; null: as for all manga. */
    val rotation: MangaRotation? = null,
    val cropMargins: Boolean? = null,
    val panelByPanel: Boolean? = null,
    /** The reader's own shelves it is on; null as long as nothing was chosen, here or in Mihon. */
    val categories: List<String>? = null,
    /** Off the shelf by the reader's wish; its files stay, and the search still finds it. */
    val hidden: Boolean = false,
    /** When its first chapter was found on this device; 0: before this was kept. */
    val addedAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/**
 * Persistent manga chapter state keyed by `(seriesId, canonicalChapterKey)`.
 *
 * Reading progress (`status`, `lastPage`, `pageCount`, `lastReadAt`) survives chapter deletion on
 * disk (e.g. Mihon auto-deleting read chapters) and reconnects cleanly if re-downloaded later.
 */
@Serializable
data class MangaChapter(
    val seriesId: String,
    val canonicalChapterKey: String,
    val title: String,
    val chapterNumber: Float? = null,
    val volume: String? = null,
    val isDownloaded: Boolean = false,
    val fileHandle: String? = null,
    val isArchive: Boolean = false,
    val watchedFolderId: String? = null,
    val sourceFolderId: String? = null,
    val mokuroHandle: String? = null,
    val status: MangaReadStatus = MangaReadStatus.UNREAD,
    val lastPage: Int = 0,
    val pageCount: Int = 0,
    val bookmarked: Boolean = false,
    val lastReadAt: Long = 0L,
    val updatedAt: Long = 0L,
    /** When its file came to this device, by the file's own date if it has one; 0 if not known. */
    val addedAt: Long = 0L,
    /** When its pages were last open here; marking it as read does not count. 0: never, or before this was kept. */
    val openedAt: Long = 0L,
) {
    /** The app's own copy, imported or from a server; those in a folder of the reader's go only when the reader is told so ([MangaChapterFiles]). */
    val isOwnFile: Boolean get() = isDownloaded && watchedFolderId == MangaLibraryStore.STANDALONE_FOLDER_ID

    /**
     * When it was read, here or in Mihon; 0 if it was only marked as read: marking gives both dates the same moment and
     * leaves the page alone.
     */
    val readAt: Long get() = when {
        status == MangaReadStatus.UNREAD -> 0L
        openedAt > 0L -> openedAt
        lastPage > 0 || lastReadAt != updatedAt -> lastReadAt
        else -> 0L
    }

    /** Read, and opened again since: at a page in the middle. Marking it as read alone does not make it so. */
    val readAgain: Boolean get() =
        status == MangaReadStatus.COMPLETED && openedAt > 0L && openedAt == updatedAt && lastPage in 1..pageCount - 3
}

/** Per-series aggregate counts for shelf cards and headers. */
data class MangaSeriesSummary(
    val seriesId: String,
    val readCount: Int,
    val downloadedCount: Int,
    val totalKnown: Int,
)

/** Immutable snapshot of the decoupled manga library store. */
@Serializable
data class MangaLibrarySnapshot(
    val watchedFolders: List<MangaWatchedFolder> = emptyList(),
    val series: List<MangaSeries> = emptyList(),
    val chapters: List<MangaChapter> = emptyList(),
)

/**
 * Decoupled JSON progress and library store persisted atomically at `<dataDir>/manga-library.json`.
 *
 * Separates permanent reading progress from ephemeral watched-folder file handles so Mihon
 * auto-deletions, folder rescans, `.tachibk` sync, and cross-device backup/sync merges work cleanly
 * with zero Room schema changes.
 */
class MangaLibraryStore(
    dataDir: File,
    private val ocrCache: MangaOcrCache? = null,
    private val now: () -> Long = System::currentTimeMillis,
    /** How a series not seen before is read. */
    private val newSeriesMode: () -> MangaReadingMode = { MangaReadingMode.RTL_PAGED },
) {
    val storeFile: File = File(dataDir, STORE_FILE_NAME)

    private val lock = Any()

    /** One writer of the file at a time. Taken alone or inside [lock], never the other way round. */
    private val writeLock = Any()
    private var written: MangaLibrarySnapshot? = null
    private val watchedFoldersMap = LinkedHashMap<String, MangaWatchedFolder>()
    private val seriesMap = LinkedHashMap<String, MangaSeries>()
    private val chaptersMap = LinkedHashMap<Pair<String, String>, MangaChapter>()

    private val _state = MutableStateFlow(MangaLibrarySnapshot())

    /** Live snapshot of watched folders, series, and chapters. */
    val state: StateFlow<MangaLibrarySnapshot> = _state.asStateFlow()

    init {
        val loaded = readStored(storeFile, MangaLibrarySnapshot()) { file ->
            json.decodeFromString(MangaLibrarySnapshot.serializer(), file.readText())
        }
        synchronized(lock) {
            for (folder in loaded.watchedFolders) watchedFoldersMap[folder.id] = folder
            for (series in loaded.series) seriesMap[series.seriesId] = series
            for (chapter in loaded.chapters) chaptersMap[chapter.seriesId to chapter.canonicalChapterKey] = chapter
            _state.value = snapshotLocked()
        }
    }

    /** Registers a watched folder (reusing an existing record if [treeHandle] matches). */
    fun addWatchedFolder(treeHandle: String, displayName: String): MangaWatchedFolder = changing {
        watchedFoldersMap.values.firstOrNull { it.treeHandle == treeHandle }?.let { return it }
        val id = watchedFolderIdOf(treeHandle)
        val folder = MangaWatchedFolder(
            id = id,
            treeHandle = treeHandle,
            displayName = displayName.ifBlank { treeHandle },
            addedAt = now(),
        )
        watchedFoldersMap[id] = folder
        publishLocked()
        folder
    }

    /**
     * Removes a watched folder and marks its chapters as not downloaded, purging their OCR cache
     * while permanently preserving all reading progress.
     */
    fun removeWatchedFolder(folderId: String) {
        changing {
            if (watchedFoldersMap.remove(folderId) == null) return
            for ((key, chapter) in chaptersMap.entries.toList()) {
                if (chapter.watchedFolderId == folderId && chapter.isDownloaded) {
                    chaptersMap[key] = chapter.copy(
                        isDownloaded = false,
                        fileHandle = null,
                        mokuroHandle = null,
                    )
                    ocrCache?.purgeChapter(chapter.seriesId, chapter.canonicalChapterKey)
                }
            }
            publishLocked()
        }
    }

    fun watchedFolders(): List<MangaWatchedFolder> = synchronized(lock) {
        watchedFoldersMap.values.toList()
    }

    /**
     * Reconciles a fresh [MihonLibraryScanner] scan against stored state:
     * - Matches existing chapters by `(seriesId, canonicalChapterKey)` with zero duplicates.
     * - Marks vanished chapters from [scan.watchedFolderId] as `isDownloaded = false`, clears
     *   `fileHandle`/`mokuroHandle`, purges their OCR cache, and **permanently preserves** `status`,
     *   `lastPage`, `pageCount`, and `lastReadAt`.
     * - Reconnects re-downloaded chapters cleanly to their existing progress rows.
     *
     * A scan that could not read everything (an unplugged drive, a revoked permission) only adds:
     * what it did not see may still be there. `updatedAt` says when the reader changed something, so
     * a scan leaves it alone; otherwise every rescan would count as newer than another device's change.
     */
    fun applyScan(
        scan: MangaLibraryScanResult,
        /** Does nothing, and returns false, if the folder was removed while it was looked through. */
        onlyIfWatched: Boolean = false,
        coverThumbnailWriter: ((ScannedMangaSeries) -> String?)? = null,
    ): Boolean {
        // Reads the chapters' files, so not under the lock, which the screens wait for.
        val covers = coverThumbnailWriter?.let { write -> scan.series.map(write) }
        synchronized(lock) {
            if (onlyIfWatched && scan.watchedFolderId !in watchedFoldersMap) return false
            applyScanLocked(scan, covers)
        }
        return true
    }

    private fun foundAt(chapter: ScannedMangaChapter): Long = chapter.modified.takeIf { it > 0L }?.coerceAtMost(now()) ?: now()

    private fun applyScanLocked(scan: MangaLibraryScanResult, covers: List<String?>?) {
        val seenKeys = HashSet<Pair<String, String>>()
        val touchedSeriesIds = HashSet<String>()

        for ((index, scannedSeries) in scan.series.withIndex()) {
            val matchedSeries = findSeriesLocked(scannedSeries.title, scannedSeries.altTitles)
            val targetSeriesId = matchedSeries?.seriesId ?: scannedSeries.seriesId
            touchedSeriesIds.add(targetSeriesId)

            val hasOwnCover = scannedSeries.coverEntryId != null
            val thumbPath = matchedSeries?.coverThumbPath
                ?.takeIf { (isChosenCover(it) || (isOnlineCover(it) && !hasOwnCover)) && File(it).isFile }
                ?: covers?.get(index)
                ?: matchedSeries?.coverThumbPath
            val mergedAlts = mergeAltTitles(
                title = matchedSeries?.title ?: scannedSeries.title,
                existing = matchedSeries?.altTitles.orEmpty(),
                incoming = scannedSeries.altTitles + listOf(scannedSeries.title),
            )
            seriesMap[targetSeriesId] = (matchedSeries ?: MangaSeries(
                seriesId = targetSeriesId,
                title = scannedSeries.title,
                readingMode = newSeriesMode(),
            )).copy(
                altTitles = mergedAlts,
                sourceName = scannedSeries.sourceName ?: matchedSeries?.sourceName,
                author = scannedSeries.author ?: matchedSeries?.author,
                description = scannedSeries.description ?: matchedSeries?.description,
                coverThumbPath = thumbPath,
                hasOwnCover = hasOwnCover,
                watchedFolderId = scan.watchedFolderId,
                addedAt = matchedSeries?.addedAt?.takeIf { it > 0L } ?: scannedSeries.chapters.minOfOrNull(::foundAt) ?: now(),
            )

            for (scanned in scannedSeries.chapters) {
                // Known by its name since the volume before it was here: it stays that chapter when that volume goes.
                val ch = if (scanned.nameKey != null && (targetSeriesId to scanned.nameKey) in chaptersMap) scanned.byName() else scanned
                val key = targetSeriesId to ch.canonicalChapterKey
                seenKeys.add(key)
                val existing = chaptersMap[key]
                // Downloaded or imported as well: that file stays the chapter's until the reader deletes it, or nothing would know of it any more.
                if (existing?.isOwnFile == true && existing.fileHandle?.let { File(it).isFile } == true) continue
                // Another edition under the same name: the text kept belongs to other pages.
                if (existing != null && existing.isDownloaded && ch.pageCount > 0 && existing.pageCount > 0 && ch.pageCount != existing.pageCount) {
                    ocrCache?.purgeChapter(targetSeriesId, ch.canonicalChapterKey)
                }
                chaptersMap[key] = if (existing != null) {
                    existing.copy(
                        title = ch.title,
                        chapterNumber = ch.chapterNumber ?: existing.chapterNumber,
                        volume = ch.volume ?: existing.volume,
                        isDownloaded = true,
                        fileHandle = ch.fileHandle,
                        isArchive = ch.isArchive,
                        watchedFolderId = scan.watchedFolderId,
                        sourceFolderId = scannedSeries.folderId,
                        mokuroHandle = ch.mokuroHandle,
                        pageCount = if (ch.pageCount > 0) ch.pageCount else existing.pageCount,
                        addedAt = if (existing.isDownloaded && existing.addedAt > 0L) existing.addedAt else foundAt(ch),
                    )
                } else {
                    MangaChapter(
                        seriesId = targetSeriesId,
                        canonicalChapterKey = ch.canonicalChapterKey,
                        title = ch.title,
                        chapterNumber = ch.chapterNumber,
                        volume = ch.volume,
                        isDownloaded = true,
                        fileHandle = ch.fileHandle,
                        isArchive = ch.isArchive,
                        watchedFolderId = scan.watchedFolderId,
                        sourceFolderId = scannedSeries.folderId,
                        mokuroHandle = ch.mokuroHandle,
                        status = MangaReadStatus.UNREAD,
                        lastPage = 0,
                        pageCount = ch.pageCount,
                        lastReadAt = 0L,
                        updatedAt = 0L,
                        addedAt = foundAt(ch),
                    )
                }
            }
        }

        // Reconcile chapters that belonged to this watched folder and have now vanished on disk.
        val vanished = if (scan.unreadableFolders > 0) emptyList() else chaptersMap.entries.toList()
        for ((key, chapter) in vanished) {
            if (chapter.watchedFolderId == scan.watchedFolderId && chapter.isDownloaded && key !in seenKeys) {
                chaptersMap[key] = chapter.copy(
                    isDownloaded = false,
                    fileHandle = null,
                    mokuroHandle = null,
                )
                ocrCache?.purgeChapter(chapter.seriesId, chapter.canonicalChapterKey)
                touchedSeriesIds.add(chapter.seriesId)
            }
        }

        for (sid in touchedSeriesIds) {
            recomputeSeriesStatsLocked(sid)
        }
        publishLocked()
    }

    /** Registers a manually imported standalone `.cbz` file from `<dataDir>/manga-imports/`. */
    fun registerStandaloneImport(
        seriesTitle: String,
        chapterTitle: String,
        cbzFile: File,
        comicInfo: ComicInfo? = null,
        pageCount: Int = 0,
    ): MangaChapter {
        var replaced: String? = null
        val added = changing {
            val ts = now()
            val effectiveSeriesTitle = comicInfo?.series?.takeIf { it.isNotBlank() } ?: seriesTitle
            val existingSeries = findSeriesLocked(effectiveSeriesTitle, listOf(seriesTitle))
            val seriesId = existingSeries?.seriesId ?: MangaSeriesId.of(effectiveSeriesTitle)

            seriesMap[seriesId] = (existingSeries ?: MangaSeries(
                seriesId = seriesId,
                title = effectiveSeriesTitle,
                readingMode = newSeriesMode(),
            )).copy(
                altTitles = mergeAltTitles(
                    title = existingSeries?.title ?: effectiveSeriesTitle,
                    existing = existingSeries?.altTitles.orEmpty(),
                    incoming = listOf(seriesTitle),
                ),
                addedAt = existingSeries?.addedAt?.takeIf { it > 0L } ?: ts,
                updatedAt = maxOf(existingSeries?.updatedAt ?: 0L, ts),
            )

            val chapterNum = MangaChapterKeys.parseChapterNumber(chapterTitle, comicInfo?.number)
            val canonicalKey = MangaChapterKeys.canonicalKey(chapterTitle, chapterNum)
            val key = seriesId to canonicalKey
            val existing = chaptersMap[key]
            val otherFile = existing?.fileHandle != cbzFile.absolutePath
            if (existing != null && existing.isOwnFile && otherFile) replaced = existing.fileHandle
            // The text read from the file before belongs to other pages.
            if (existing != null && (otherFile || existing.pageCount != pageCount)) ocrCache?.purgeChapter(seriesId, canonicalKey)
            val chapter = (existing ?: MangaChapter(
                seriesId = seriesId,
                canonicalChapterKey = canonicalKey,
                title = comicInfo?.title?.takeIf { it.isNotBlank() } ?: chapterTitle,
                chapterNumber = chapterNum,
                volume = comicInfo?.volume?.trim()?.ifEmpty { null } ?: MangaChapterKeys.volumeOf(chapterTitle),
            )).copy(
                isDownloaded = true,
                fileHandle = cbzFile.absolutePath,
                mokuroHandle = existing?.mokuroHandle?.takeUnless { otherFile },
                isArchive = true,
                watchedFolderId = STANDALONE_FOLDER_ID,
                pageCount = if (pageCount > 0) pageCount else (existing?.pageCount ?: 0),
                addedAt = ts,
                updatedAt = maxOf(existing?.updatedAt ?: 0L, ts),
            )
            chaptersMap[key] = chapter
            recomputeSeriesStatsLocked(seriesId)
            publishLocked()
            chapter
        }
        // The app's own copy that this one takes the place of.
        replaced?.let { File(it).delete() }
        return added
    }

    /** Records page reading progress for a chapter, optionally marking it [MangaReadStatus.COMPLETED]. */
    fun recordProgress(
        seriesId: String,
        canonicalChapterKey: String,
        pageIndex: Int,
        pageCount: Int = 0,
        completed: Boolean = false,
    ) {
        synchronized(lock) {
            val key = seriesId to canonicalChapterKey
            val existing = chaptersMap[key] ?: return
            val ts = now()
            val safePage = pageIndex.coerceAtLeast(0)
            val effectivePageCount = maxOf(existing.pageCount, pageCount.coerceAtLeast(0))
            val reachedEnd = completed || (effectivePageCount > 0 && safePage >= effectivePageCount - 1)
            val nextStatus = when {
                reachedEnd || existing.status == MangaReadStatus.COMPLETED -> MangaReadStatus.COMPLETED
                safePage > 0 -> MangaReadStatus.IN_PROGRESS
                else -> existing.status
            }
            chaptersMap[key] = existing.copy(
                status = nextStatus,
                lastPage = safePage,
                pageCount = effectivePageCount,
                lastReadAt = ts,
                updatedAt = ts,
                openedAt = ts,
            )
            recomputeSeriesStatsLocked(seriesId)
            _state.value = snapshotLocked()
        }
        // Not under the lock, which the screens wait for: this runs at every page turn.
        save()
    }

    /** Explicitly sets a chapter's read status (e.g. user "Mark as read" / "Mark as unread"). */
    fun markChapterStatus(
        seriesId: String,
        canonicalChapterKey: String,
        status: MangaReadStatus,
        lastPage: Int? = null,
        pageCount: Int? = null,
    ) {
        changing {
            markLocked(seriesId, canonicalChapterKey, status, lastPage, pageCount)
            publishLocked()
        }
    }

    /** Sets several chapters read or unread at once. */
    fun markChapters(seriesId: String, canonicalChapterKeys: Collection<String>, status: MangaReadStatus) {
        changing {
            for (key in canonicalChapterKeys) {
                // One already so keeps the time it was read at.
                if (chaptersMap[seriesId to key]?.status != status) markLocked(seriesId, key, status, null, null)
            }
            publishLocked()
        }
    }

    /**
     * Sets whole series read or unread: read are the chapters on this device, unread is everything known. The result
     * is what they were before, for [restoreMarks].
     */
    fun markSeries(seriesIds: Collection<String>, status: MangaReadStatus): MangaLibrarySnapshot = changing {
        val series = seriesIds.mapNotNull { seriesMap[it] }
        val wanted = series.mapTo(HashSet()) { it.seriesId }
        val chapters = chaptersMap.values.filter {
            it.seriesId in wanted && it.status != status && (it.isDownloaded || status == MangaReadStatus.UNREAD)
        }
        for (chapter in chapters) markLocked(chapter.seriesId, chapter.canonicalChapterKey, status, null, null)
        publishLocked()
        MangaLibrarySnapshot(series = series, chapters = chapters)
    }

    /** Takes [markSeries] back; what changed about the chapters otherwise stays. */
    fun restoreMarks(before: MangaLibrarySnapshot) {
        changing {
            val ts = now()
            for (old in before.chapters) {
                val key = old.seriesId to old.canonicalChapterKey
                val chapter = chaptersMap[key] ?: continue
                // Newer than the mark, so another device takes it back as well.
                chaptersMap[key] = chapter.copy(status = old.status, lastPage = old.lastPage, lastReadAt = old.lastReadAt, updatedAt = ts)
            }
            for (old in before.series) {
                seriesMap[old.seriesId]?.let {
                    seriesMap[old.seriesId] = it.copy(highestChapterRead = old.highestChapterRead, lastReadAt = old.lastReadAt)
                }
            }
            publishLocked()
        }
    }

    /** Puts several series on the shelves [added] and takes them off [removed]; their other ones stay. */
    fun changeCategories(seriesIds: Collection<String>, added: List<String>, removed: List<String>) {
        changing {
            for (id in seriesIds) {
                val existing = seriesMap[id] ?: continue
                val chosen = cleanCategories(existing.categories.orEmpty() - removed.toSet() + added)
                if (existing.categories.orEmpty() != chosen) seriesMap[id] = existing.copy(categories = chosen, updatedAt = now())
            }
            publishLocked()
        }
    }

    /** Deletes the files of those chapters the app holds itself ([isOwnFile]); what was read is kept. */
    fun deleteFiles(seriesId: String, canonicalChapterKeys: Collection<String>) {
        val files = changing {
            canonicalChapterKeys.mapNotNull { chapterKey ->
                val key = seriesId to chapterKey
                val chapter = chaptersMap[key]?.takeIf { it.isOwnFile } ?: return@mapNotNull null
                goneLocked(chapter)
                chapter.fileHandle
            }.also {
                recomputeSeriesStatsLocked(seriesId)
                publishLocked()
            }
        }
        files.forEach { File(it).delete() }
    }

    /** The files of those chapters were deleted ([MangaChapterFiles]); what was read is kept. */
    fun filesGone(seriesId: String, canonicalChapterKeys: Collection<String>) {
        if (canonicalChapterKeys.isEmpty()) return
        changing {
            canonicalChapterKeys.mapNotNull { chaptersMap[seriesId to it] }.forEach(::goneLocked)
            recomputeSeriesStatsLocked(seriesId)
            publishLocked()
        }
    }

    private fun goneLocked(chapter: MangaChapter) {
        chaptersMap[chapter.seriesId to chapter.canonicalChapterKey] = chapter.copy(isDownloaded = false, fileHandle = null, mokuroHandle = null)
        ocrCache?.purgeChapter(chapter.seriesId, chapter.canonicalChapterKey)
    }

    /** Puts a bookmark on chapters, or takes it off. */
    fun setBookmarked(seriesId: String, canonicalChapterKeys: Collection<String>, bookmarked: Boolean) {
        changing {
            for (chapterKey in canonicalChapterKeys) {
                val key = seriesId to chapterKey
                val existing = chaptersMap[key] ?: continue
                if (existing.bookmarked != bookmarked) chaptersMap[key] = existing.copy(bookmarked = bookmarked, updatedAt = now())
            }
            publishLocked()
        }
    }

    private fun markLocked(seriesId: String, canonicalChapterKey: String, status: MangaReadStatus, lastPage: Int?, pageCount: Int?) {
        val key = seriesId to canonicalChapterKey
        val existing = chaptersMap[key] ?: return
        val ts = now()
        chaptersMap[key] = existing.copy(
            status = status,
            lastPage = (lastPage ?: if (status == MangaReadStatus.UNREAD) 0 else existing.lastPage).coerceAtLeast(0),
            pageCount = (pageCount ?: existing.pageCount).coerceAtLeast(0),
            lastReadAt = if (status == MangaReadStatus.UNREAD) existing.lastReadAt else ts,
            updatedAt = ts,
        )
        // "Mark as unread" on the furthest chapter also takes back how far the series was read.
        val number = existing.chapterNumber
        if (status != MangaReadStatus.COMPLETED && number != null) {
            seriesMap[seriesId]?.takeIf { it.highestChapterRead == number }?.let {
                seriesMap[seriesId] = it.copy(highestChapterRead = null)
            }
        }
        recomputeSeriesStatsLocked(seriesId)
    }

    /** Shows the picture at [path] for the series; one [isChosenCover] tells is kept by later scans. */
    fun setCover(seriesId: String, path: String?) {
        changing {
            val existing = seriesMap[seriesId] ?: return
            seriesMap[seriesId] = existing.copy(coverThumbPath = path)
            publishLocked()
        }
    }

    /** Back to the cover from the folder or the first page, whatever is found online. */
    fun resetCover(seriesId: String) {
        changing {
            val existing = seriesMap[seriesId] ?: return
            seriesMap[seriesId] = existing.copy(coverThumbPath = null, onlineCoverAt = NEVER_ONLINE)
            publishLocked()
        }
    }

    /** Series on this device to look for a cover online: without one of their own, and not asked for since [before]. */
    fun withoutCover(before: Long): List<String> = synchronized(lock) {
        val onDevice = chaptersMap.values.filter { it.isDownloaded }.mapTo(HashSet()) { it.seriesId }
        seriesMap.values.filter {
            val path = it.coverThumbPath
            it.seriesId in onDevice && it.onlineCoverAt < before && !it.hasOwnCover &&
                (path == null || !(isChosenCover(path) || isOnlineCover(path)) || !File(path).isFile)
        }.sortedByDescending { it.lastReadAt }.map { it.seriesId }
    }

    /** A cover was looked for online; [path] is null if there is none. One the reader picked meanwhile stays. */
    fun setOnlineCover(seriesId: String, path: String?, at: Long) {
        changing {
            val existing = seriesMap[seriesId] ?: return
            if (existing.onlineCoverAt == NEVER_ONLINE) return
            val keep = path == null || existing.hasOwnCover || existing.coverThumbPath?.let(::isChosenCover) == true
            seriesMap[seriesId] = existing.copy(coverThumbPath = if (keep) existing.coverThumbPath else path, onlineCoverAt = at)
            publishLocked()
        }
    }

    fun forgetOnlineCovers() {
        changing {
            for (series in seriesMap.values.toList()) {
                seriesMap[series.seriesId] = series.copy(
                    coverThumbPath = series.coverThumbPath?.takeUnless(::isOnlineCover),
                    onlineCoverAt = 0L,
                )
            }
            publishLocked()
        }
    }

    fun setPairedFromCover(seriesId: String, paired: Boolean) {
        changing {
            val series = seriesMap[seriesId] ?: return
            if (series.pairedFromCover == paired) return
            seriesMap[seriesId] = series.copy(pairedFromCover = paired)
            publishLocked()
        }
    }

    /** What this series has of its own instead of the settings for all manga; null: nothing. */
    fun setOwnLook(seriesId: String, rotation: MangaRotation?, cropMargins: Boolean?, panelByPanel: Boolean?) {
        changing {
            val series = seriesMap[seriesId] ?: return
            if (series.rotation == rotation && series.cropMargins == cropMargins && series.panelByPanel == panelByPanel) return
            seriesMap[seriesId] = series.copy(rotation = rotation, cropMargins = cropMargins, panelByPanel = panelByPanel)
            publishLocked()
        }
    }

    /** Updates the per-series viewer reading mode. */
    fun setReadingMode(seriesId: String, mode: MangaReadingMode) {
        changing {
            val existing = seriesMap[seriesId] ?: return
            if (existing.readingMode == mode) return
            seriesMap[seriesId] = existing.copy(readingMode = mode, updatedAt = now())
            publishLocked()
        }
    }

    /** Takes the series off the shelf, or puts it back. */
    fun setHidden(seriesIds: Collection<String>, hidden: Boolean) {
        changing {
            for (id in seriesIds) {
                val existing = seriesMap[id] ?: continue
                if (existing.hidden != hidden) seriesMap[id] = existing.copy(hidden = hidden, updatedAt = now())
            }
            publishLocked()
        }
    }

    /** Puts the series on the reader's own shelves [categories], and on no others. */
    fun setCategories(seriesId: String, categories: List<String>) {
        changing {
            val existing = seriesMap[seriesId] ?: return
            val chosen = cleanCategories(categories)
            if (existing.categories == chosen) return
            seriesMap[seriesId] = existing.copy(categories = chosen, updatedAt = now())
            publishLocked()
        }
    }

    /** Gives the shelf [from] another name, everywhere; an empty [to] takes the shelf away, never the manga on it. */
    fun renameCategory(from: String, to: String) {
        changing {
            val ts = now()
            for (series in seriesMap.values.toList()) {
                val own = series.categories ?: continue
                if (from in own) seriesMap[series.seriesId] = series.copy(categories = cleanCategories(own.map { if (it == from) to else it }), updatedAt = ts)
            }
            publishLocked()
        }
    }

    /** The shelves series had in Mihon, by series id, for those on which nothing was chosen here. */
    fun adoptCategories(categories: Map<String, List<String>>) {
        changing {
            var changed = false
            for ((seriesId, names) in categories) {
                val series = seriesMap[seriesId] ?: continue
                val clean = cleanCategories(names)
                if (series.categories != null || clean.isEmpty()) continue
                seriesMap[seriesId] = series.copy(categories = clean, updatedAt = now())
                changed = true
            }
            if (changed) publishLocked()
        }
    }

    private fun cleanCategories(names: List<String>): List<String> =
        names.map { it.trim().take(MAX_CATEGORY_LENGTH) }.filter { it.isNotEmpty() }.distinct()

    /** Applies a batch of ahead-only updates produced by [TachibkSync] in one atomic persistence write. */
    internal fun applyTachibkUpdates(updates: List<TachibkChapterUpdate>): Int = changing {
        if (updates.isEmpty()) return 0
        val ts = now()
        var applied = 0
        val touchedSeries = HashSet<String>()

        for (u in updates) {
            val existingSeries = seriesMap[u.seriesId] ?: findSeriesLocked(u.seriesTitle, u.altTitles)
            val targetSeriesId = existingSeries?.seriesId ?: u.seriesId
            val mergedAlts = mergeAltTitles(
                title = existingSeries?.title ?: u.seriesTitle,
                existing = existingSeries?.altTitles.orEmpty(),
                incoming = u.altTitles + listOf(u.seriesTitle),
            )
            seriesMap[targetSeriesId] = (existingSeries ?: MangaSeries(
                seriesId = targetSeriesId,
                title = u.seriesTitle,
            )).copy(
                altTitles = mergedAlts,
                sourceName = existingSeries?.sourceName ?: u.sourceName,
                updatedAt = maxOf(existingSeries?.updatedAt ?: 0L, ts),
            )

            val key = targetSeriesId to u.canonicalChapterKey
            val existing = chaptersMap[key]
            val effectiveReadAt = maxOf(existing?.lastReadAt ?: 0L, u.lastReadAt.takeIf { it > 0L } ?: ts)

            if (existing == null) {
                chaptersMap[key] = MangaChapter(
                    seriesId = targetSeriesId,
                    canonicalChapterKey = u.canonicalChapterKey,
                    title = u.chapterTitle,
                    chapterNumber = u.chapterNumber,
                    volume = u.volume,
                    isDownloaded = false,
                    fileHandle = null,
                    isArchive = false,
                    status = u.newStatus,
                    lastPage = u.newLastPage.coerceAtLeast(0),
                    pageCount = 0,
                    lastReadAt = effectiveReadAt,
                    updatedAt = ts,
                )
                applied++
                touchedSeries.add(targetSeriesId)
            } else {
                // Re-verify ahead-only invariant against latest state.
                val aheadStatus = statusRank(u.newStatus) > statusRank(existing.status)
                val aheadPage = existing.status != MangaReadStatus.COMPLETED &&
                    u.newStatus != MangaReadStatus.UNREAD &&
                    u.newLastPage > existing.lastPage
                if (aheadStatus || aheadPage) {
                    chaptersMap[key] = existing.copy(
                        status = if (aheadStatus) u.newStatus else existing.status,
                        lastPage = maxOf(existing.lastPage, u.newLastPage),
                        chapterNumber = existing.chapterNumber ?: u.chapterNumber,
                        volume = existing.volume ?: u.volume,
                        lastReadAt = effectiveReadAt,
                        updatedAt = ts,
                    )
                    applied++
                    touchedSeries.add(targetSeriesId)
                }
            }
        }

        if (applied > 0) {
            for (sid in touchedSeries) {
                recomputeSeriesStatsLocked(sid)
            }
            publishLocked()
        }
        applied
    }

    /** Series with at least one chapter currently downloaded on this device. */
    fun activeSeries(): List<MangaSeries> = synchronized(lock) {
        val activeIds = chaptersMap.values.filter { it.isDownloaded }.mapTo(HashSet()) { it.seriesId }
        seriesMap.values
            .filter { it.seriesId in activeIds }
            .sortedWith(SERIES_SHELF_COMPARATOR)
    }

    /** Series known from reading history, Mihon backups, or deleted chapters with 0 chapters on disk. */
    fun notOnDeviceSeries(): List<MangaSeries> = synchronized(lock) {
        val activeIds = chaptersMap.values.filter { it.isDownloaded }.mapTo(HashSet()) { it.seriesId }
        seriesMap.values
            .filter { it.seriesId !in activeIds }
            .sortedWith(SERIES_SHELF_COMPARATOR)
    }

    /** All known chapters for [seriesId], sorted by chapter number then natural title order. */
    fun chaptersOf(seriesId: String): List<MangaChapter> = synchronized(lock) {
        chaptersMap.values
            .filter { it.seriesId == seriesId }
            .sortedWith(CHAPTER_COMPARATOR)
    }

    fun chapterOf(seriesId: String, chapterKey: String): MangaChapter? = synchronized(lock) { chaptersMap[seriesId to chapterKey] }

    fun seriesById(seriesId: String): MangaSeries? = synchronized(lock) { seriesMap[seriesId] }

    /** Looks up a series matching [title] or any [altTitles] after NFKC lowercase normalization. */
    fun findSeriesByTitleOrAlt(title: String, altTitles: List<String> = emptyList()): MangaSeries? =
        synchronized(lock) { findSeriesLocked(title, altTitles) }

    /**
     * Picks the best downloaded chapter to resume for [seriesId]:
     * 1. Most recently read `IN_PROGRESS` downloaded chapter
     * 2. First `UNREAD` downloaded chapter after `highestChapterRead` (or earliest `UNREAD`)
     * 3. The one being read again, if all are read
     * 4. Null if no unfinished downloaded chapters remain.
     */
    fun nextChapterToContinue(seriesId: String): MangaChapter? = synchronized(lock) {
        val downloaded = chaptersMap.values
            .filter { it.seriesId == seriesId && it.isDownloaded }
            .sortedWith(CHAPTER_COMPARATOR)
        if (downloaded.isEmpty()) return null

        val inProgress = downloaded.filter { it.status == MangaReadStatus.IN_PROGRESS }
        if (inProgress.isNotEmpty()) {
            return inProgress.maxWithOrNull(
                compareBy<MangaChapter> { it.lastReadAt }
                    .thenByDescending { it.lastPage },
            )
        }

        val unread = downloaded.filter { it.status == MangaReadStatus.UNREAD }
        if (unread.isEmpty()) return downloaded.filter { it.readAgain }.maxByOrNull { it.openedAt }

        val highest = seriesMap[seriesId]?.highestChapterRead
        if (highest != null) {
            unread.firstOrNull { (it.chapterNumber ?: Float.NEGATIVE_INFINITY) > highest }?.let { return it }
        }
        return unread.first()
    }

    /** Aggregate read/downloaded/total chapter counts for [seriesId]. */
    fun summary(seriesId: String): MangaSeriesSummary = synchronized(lock) {
        val list = chaptersMap.values.filter { it.seriesId == seriesId }
        MangaSeriesSummary(
            seriesId = seriesId,
            readCount = list.count { it.status == MangaReadStatus.COMPLETED },
            downloadedCount = list.count { it.isDownloaded },
            totalKnown = list.size,
        )
    }

    /**
     * Exports metadata-only manga reading progress for [BackupFile] and [SyncFolder].
     * Never includes local file handles, SAF URIs, thumbnails, or OCR cache data.
     */
    fun exportProgress(): List<BackupMangaSeries> = synchronized(lock) {
        val bySeries = chaptersMap.values.groupBy { it.seriesId }
        seriesMap.values.mapNotNull { series ->
            val progressChapters = bySeries[series.seriesId].orEmpty()
                .filter { it.status != MangaReadStatus.UNREAD || it.bookmarked || it.lastPage > 0 || it.lastReadAt > 0L || it.updatedAt > 0L }
                .sortedWith(CHAPTER_COMPARATOR)
                .map { ch ->
                    BackupMangaChapter(
                        canonicalKey = ch.canonicalChapterKey,
                        title = ch.title,
                        chapterNumber = ch.chapterNumber,
                        volume = ch.volume,
                        status = ch.status.name,
                        lastPage = ch.lastPage,
                        pageCount = ch.pageCount,
                        bookmarked = ch.bookmarked,
                        lastReadMs = ch.lastReadAt,
                        updatedMs = ch.updatedAt,
                    )
                }
            val hasSeriesState = progressChapters.isNotEmpty() ||
                series.highestChapterRead != null ||
                series.lastReadAt > 0L ||
                series.readingMode != MangaReadingMode.RTL_PAGED ||
                series.categories != null ||
                // Whatever was changed, also back to as it was: another device may still have the old state.
                series.updatedAt > 0L
            if (!hasSeriesState) return@mapNotNull null
            BackupMangaSeries(
                seriesId = series.seriesId,
                title = series.title,
                altTitles = series.altTitles,
                sourceName = series.sourceName,
                highestChapterRead = series.highestChapterRead,
                readingMode = series.readingMode.name,
                categories = series.categories,
                hidden = series.hidden,
                lastReadMs = series.lastReadAt,
                updatedMs = series.updatedAt,
                chapters = progressChapters,
            )
        }.sortedBy { it.seriesId }
    }

    /**
     * Merges incoming manga progress from a backup or another device's sync file.
     * Ahead progress / later timestamps win; local `isDownloaded`, `fileHandle`, and `mokuroHandle`
     * are NEVER cleared or overwritten.
     */
    fun mergeProgress(
        incoming: List<BackupMangaSeries>,
        maxTimestampMs: Long? = null,
    ): Unit = changing {
        if (incoming.isEmpty()) return
        fun clamp(ts: Long): Long = if (maxTimestampMs != null) minOf(ts, maxTimestampMs) else ts
        var changed = false
        val touchedSeries = HashSet<String>()

        for (incSeries in incoming) {
            if (incSeries.seriesId.isBlank() && incSeries.title.isBlank()) continue
            val safeIncomingId = incSeries.seriesId.takeIf { VALID_SERIES_ID.matches(it) }
            val existingSeries = safeIncomingId?.let { seriesMap[it] }
                ?: findSeriesLocked(incSeries.title, incSeries.altTitles)
            val targetSeriesId = existingSeries?.seriesId
                ?: safeIncomingId
                ?: MangaSeriesId.of(incSeries.title)

            val incLastRead = clamp(incSeries.lastReadMs.coerceAtLeast(0L))
            val incUpdated = clamp(incSeries.updatedMs.coerceAtLeast(0L))
            val parsedMode = incSeries.readingMode?.let { name ->
                MangaReadingMode.entries.firstOrNull { it.name == name }
            }

            val mergedSeries = if (existingSeries == null) {
                MangaSeries(
                    seriesId = targetSeriesId,
                    title = incSeries.title.ifBlank { targetSeriesId },
                    altTitles = incSeries.altTitles.distinct(),
                    sourceName = incSeries.sourceName,
                    highestChapterRead = incSeries.highestChapterRead?.takeIf { it.isFinite() },
                    lastReadAt = incLastRead,
                    readingMode = parsedMode ?: MangaReadingMode.RTL_PAGED,
                    categories = incSeries.categories?.let(::cleanCategories),
                    hidden = incSeries.hidden == true,
                    updatedAt = incUpdated,
                )
            } else {
                existingSeries.copy(
                    altTitles = mergeAltTitles(existingSeries.title, existingSeries.altTitles, incSeries.altTitles + listOf(incSeries.title)),
                    sourceName = existingSeries.sourceName ?: incSeries.sourceName,
                    highestChapterRead = maxFloat(existingSeries.highestChapterRead, incSeries.highestChapterRead?.takeIf { it.isFinite() }),
                    lastReadAt = maxOf(existingSeries.lastReadAt, incLastRead),
                    readingMode = if (parsedMode != null && incUpdated > existingSeries.updatedAt) parsedMode else existingSeries.readingMode,
                    categories = incSeries.categories?.takeIf { existingSeries.categories == null || incUpdated > existingSeries.updatedAt }
                        ?.let(::cleanCategories) ?: existingSeries.categories,
                    hidden = incSeries.hidden?.takeIf { incUpdated > existingSeries.updatedAt } ?: existingSeries.hidden,
                    updatedAt = maxOf(existingSeries.updatedAt, incUpdated),
                )
            }
            if (mergedSeries != existingSeries) {
                seriesMap[targetSeriesId] = mergedSeries
                changed = true
            }
            touchedSeries.add(targetSeriesId)

            for (incCh in incSeries.chapters) {
                if (incCh.canonicalKey.isBlank()) continue
                val incStatus = MangaReadStatus.entries.firstOrNull { it.name == incCh.status } ?: MangaReadStatus.UNREAD
                val chLastRead = clamp(incCh.lastReadMs.coerceAtLeast(0L))
                val chUpdated = clamp(incCh.updatedMs.coerceAtLeast(0L))
                val key = targetSeriesId to incCh.canonicalKey
                val existing = chaptersMap[key]

                val merged = if (existing == null) {
                    MangaChapter(
                        seriesId = targetSeriesId,
                        canonicalChapterKey = incCh.canonicalKey,
                        title = incCh.title.ifBlank { incCh.canonicalKey },
                        chapterNumber = incCh.chapterNumber?.takeIf { it.isFinite() },
                        volume = incCh.volume,
                        isDownloaded = false,
                        fileHandle = null,
                        isArchive = false,
                        status = incStatus,
                        lastPage = incCh.lastPage.coerceAtLeast(0),
                        pageCount = incCh.pageCount.coerceAtLeast(0),
                        bookmarked = incCh.bookmarked,
                        lastReadAt = chLastRead,
                        updatedAt = chUpdated,
                    )
                } else {
                    val localRank = statusRank(existing.status)
                    val incRank = statusRank(incStatus)
                    val nextStatus = when {
                        incRank > localRank -> incStatus
                        incRank < localRank -> existing.status
                        else -> existing.status
                    }
                    val nextPage = when {
                        incRank > localRank -> maxOf(existing.lastPage, incCh.lastPage.coerceAtLeast(0))
                        incRank == localRank -> maxOf(existing.lastPage, incCh.lastPage.coerceAtLeast(0))
                        else -> existing.lastPage
                    }
                    existing.copy(
                        chapterNumber = existing.chapterNumber ?: incCh.chapterNumber?.takeIf { it.isFinite() },
                        volume = existing.volume ?: incCh.volume,
                        status = nextStatus,
                        lastPage = nextPage,
                        pageCount = maxOf(existing.pageCount, incCh.pageCount.coerceAtLeast(0)),
                        bookmarked = if (chUpdated > existing.updatedAt) incCh.bookmarked else existing.bookmarked,
                        lastReadAt = maxOf(existing.lastReadAt, chLastRead),
                        updatedAt = maxOf(existing.updatedAt, chUpdated),
                    )
                }
                if (merged != existing) {
                    chaptersMap[key] = merged
                    changed = true
                }
            }
        }

        if (changed) {
            for (sid in touchedSeries) {
                recomputeSeriesStatsLocked(sid)
            }
            publishLocked()
        }
    }

    private fun findSeriesLocked(title: String, altTitles: List<String>): MangaSeries? {
        val directId = MangaSeriesId.of(title)
        seriesMap[directId]?.let { return it }

        val candidates = HashSet<String>(altTitles.size + 1)
        val normTitle = MangaSeriesId.normalizeTitle(title)
        if (normTitle.isNotEmpty()) candidates.add(normTitle)
        for (alt in altTitles) {
            val n = MangaSeriesId.normalizeTitle(alt)
            if (n.isNotEmpty()) candidates.add(n)
        }
        if (candidates.isEmpty()) return null

        for (series in seriesMap.values) {
            if (MangaSeriesId.normalizeTitle(series.title) in candidates) return series
            if (series.altTitles.any { MangaSeriesId.normalizeTitle(it) in candidates }) return series
        }
        return null
    }

    private fun recomputeSeriesStatsLocked(seriesId: String) {
        val series = seriesMap[seriesId] ?: return
        var highest = series.highestChapterRead
        var latestRead = series.lastReadAt
        for (ch in chaptersMap.values) {
            if (ch.seriesId != seriesId) continue
            if (ch.status == MangaReadStatus.COMPLETED && ch.chapterNumber != null) {
                highest = maxFloat(highest, ch.chapterNumber)
            }
            if (ch.lastReadAt > latestRead) {
                latestRead = ch.lastReadAt
            }
        }
        seriesMap[seriesId] = series.copy(
            highestChapterRead = highest,
            lastReadAt = latestRead,
        )
    }

    private fun snapshotLocked(): MangaLibrarySnapshot = MangaLibrarySnapshot(
        watchedFolders = watchedFoldersMap.values.toList(),
        series = seriesMap.values.toList(),
        chapters = chaptersMap.values.toList(),
    )

    private fun publishLocked() {
        _state.value = snapshotLocked()
    }

    /** [change] under the lock, then the file outside of it: the screens wait for the lock when they read. */
    private inline fun <T> changing(change: () -> T): T = try {
        synchronized(lock) { change() }
    } finally {
        save()
    }

    /** Brings the file up to the newest state; after it returns, whatever was changed before the call is in the file. */
    private fun save() = synchronized(writeLock) {
        val newest = _state.value
        if (newest !== written && writeTextAtomically(storeFile, json.encodeToString(MangaLibrarySnapshot.serializer(), newest))) {
            written = newest
        }
    }

    private fun mergeAltTitles(title: String, existing: List<String>, incoming: List<String>): List<String> {
        val canonicalNorm = MangaSeriesId.normalizeTitle(title)
        val seen = HashSet<String>().apply { add(canonicalNorm) }
        val result = ArrayList<String>()
        for (candidate in existing + incoming) {
            val trimmed = candidate.trim()
            if (trimmed.isEmpty()) continue
            val norm = MangaSeriesId.normalizeTitle(trimmed)
            if (seen.add(norm)) result.add(trimmed)
        }
        return result
    }

    private fun maxFloat(a: Float?, b: Float?): Float? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }

    private fun statusRank(status: MangaReadStatus): Int = when (status) {
        MangaReadStatus.UNREAD -> 0
        MangaReadStatus.IN_PROGRESS -> 1
        MangaReadStatus.COMPLETED -> 2
    }

    private fun watchedFolderIdOf(treeHandle: String): String {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(treeHandle.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "wf-$hash"
    }

    companion object {
        const val STORE_FILE_NAME = "manga-library.json"
        const val MAX_CATEGORY_LENGTH = 40
        /** Part of the file name of a cover the reader picked. */
        const val CHOSEN_COVER = ".chosen-"

        fun isChosenCover(path: String): Boolean = CHOSEN_COVER in path.substringAfterLast('/').substringAfterLast('\\')

        /** Part of the file name of a cover found online. */
        const val ONLINE_COVER = ".online-"

        fun isOnlineCover(path: String): Boolean = ONLINE_COVER in path.substringAfterLast('/').substringAfterLast('\\')

        const val NEVER_ONLINE = Long.MAX_VALUE

        const val STANDALONE_FOLDER_ID = "standalone-imports"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        private val VALID_SERIES_ID = Regex("^[0-9a-f]{32}$")

        private val SERIES_SHELF_COMPARATOR = compareByDescending<MangaSeries> { it.lastReadAt }
            .thenBy(NaturalOrderComparator) { it.title }

        private val CHAPTER_COMPARATOR = compareBy<MangaChapter> { it.chapterNumber ?: Float.MAX_VALUE }
            .thenBy(NaturalOrderComparator) { it.title }

        /** Delegates to top-level [app.honmani.reader.data.manga.mangaStatsBookId]. */
        fun mangaStatsBookId(seriesId: String): Long =
            app.honmani.reader.data.manga.mangaStatsBookId(seriesId)
    }
}

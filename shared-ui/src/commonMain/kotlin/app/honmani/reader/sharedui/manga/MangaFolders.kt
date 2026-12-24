package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaScanMemory
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.BufferOverflow
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaShelf
import app.honmani.reader.data.manga.MangaWatchedFolder
import app.honmani.reader.data.manga.MihonLibraryScanner
import app.honmani.reader.data.manga.TachibkPromptCandidate
import app.honmani.reader.data.manga.TachibkSync
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What a scan the reader asked for found. */
data class MangaScanResult(val folders: Int, val series: Int, val unreadable: Int, val failed: Boolean = false)

/**
 * Looks through the watched manga folders, longer than any screen is open: for new and removed chapters, and for what
 * Mihon's newest backup says was read.
 */
class MangaFolders(
    private val scope: CoroutineScope,
    private val store: MangaLibraryStore,
    private val tachibkSync: TachibkSync,
    private val openTree: (String) -> DocumentTree?,
    /** Where the last scan's findings are kept; without them (first scan, cache cleared) every archive is opened. */
    memoryFile: File? = null,
    private val onScanned: () -> Unit = {},
) {
    private val memory = MangaScanMemory(memoryFile)

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _results = Channel<MangaScanResult>(capacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Each result once; one that comes while no screen shows it (added in Settings) waits. */
    val results: Flow<MangaScanResult> = _results.receiveAsFlow()

    private val _ahead = MutableStateFlow<TachibkPromptCandidate?>(null)

    /** A Mihon backup that is further ahead, for the reader to accept. */
    val ahead: StateFlow<TachibkPromptCandidate?> = _ahead.asStateFlow()

    private val _backups = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** When the newest Mihon backup in each folder was made, by folder id; 0: there is none. Empty until a scan. */
    val backups: StateFlow<Map<String, Long>> = _backups.asStateFlow()

    private var scannedOnce = false
    private val mutex = Mutex()

    /** The first look since the app started, without a message. */
    fun scanOnce() {
        if (scannedOnce) return
        scannedOnce = true
        if (store.watchedFolders().isNotEmpty()) scan(quiet = true)
    }

    fun scan(quiet: Boolean = false) {
        if (_scanning.value) return
        run(quiet) { store.watchedFolders() }
    }

    /** Watches a folder; it takes the place of watched folders inside it, such as Mihon's downloads. */
    fun add(handle: String, name: String) {
        scannedOnce = true
        run(quiet = false) { listOf(store.addWatchedFolder(handle, name)) }
    }

    fun remove(folder: MangaWatchedFolder) {
        scope.launch(Dispatchers.IO) { store.removeWatchedFolder(folder.id) }
    }

    fun acceptAhead() {
        val candidate = _ahead.value ?: return
        _ahead.value = null
        scope.launch(Dispatchers.IO) {
            tachibkSync.applyDiff(candidate.diff)
            tachibkSync.markPrompted(candidate.fingerprint)
        }
    }

    fun skipAhead() {
        val candidate = _ahead.value ?: return
        _ahead.value = null
        tachibkSync.markPrompted(candidate.fingerprint)
    }

    /** One after the other: a folder added during a scan is looked through next. */
    private fun run(quiet: Boolean, folders: () -> List<MangaWatchedFolder>) {
        scope.launch(Dispatchers.IO) {
            val result = mutex.withLock {
                _scanning.value = true
                try {
                    scanAll(folders())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    HonmaniLog.w(TAG, "Manga folder scan failed", e)
                    MangaScanResult(0, 0, 0, failed = true)
                } finally {
                    _scanning.value = false
                }
            }
            if (!quiet) _results.trySend(result)
            onScanned()
        }
    }

    private suspend fun scanAll(folders: List<MangaWatchedFolder>): MangaScanResult {
        val dataDir = store.storeFile.parentFile ?: File(".")
        var scanned = 0
        var unreadable = 0
        var series = 0
        for (folder in folders) {
            // Removed meanwhile, or replaced by the folder around it.
            if (store.watchedFolders().none { it.id == folder.id }) continue
            val tree = openTree(folder.treeHandle)
            if (tree == null) {
                unreadable++
                continue
            }
            val result = MihonLibraryScanner.scan(tree, folder.id, known = memory.archivesOf(folder.id))
            val applied = store.applyScan(result, onlyIfWatched = true) { series ->
                memory.coverOnce(series, mangaCoverFile(dataDir, series.seriesId)) { writeSeriesCoverThumbnail(dataDir, tree, series) }
            }
            if (!applied) continue
            memory.remember(result, store.watchedFolders().mapTo(HashSet()) { it.id })
            scanned++
            unreadable += result.unreadableFolders
            series += result.series.size
            _backups.value += folder.id to (result.tachibkFiles.maxOfOrNull { it.modified } ?: 0L)
            if (result.unreadableFolders == 0) {
                // Only folders whose chapters now belong to this one: it may not have looked that deep.
                val holding = store.state.value.chapters.filter { it.isDownloaded }.mapTo(HashSet()) { it.watchedFolderId }
                store.watchedFolders().filter { MangaShelf.isInside(it, folder) && it.id !in holding }.forEach { store.removeWatchedFolder(it.id) }
            }
            if (result.tachibkFiles.isEmpty()) continue
            val candidate = runCatching {
                tachibkSync.evaluateLatestBackup(result.tachibkFiles) { backup ->
                    backup.localFile?.takeIf { it.isFile }?.inputStream() ?: tree.open(backup.id)
                }
            }.onFailure { HonmaniLog.w(TAG, "Could not read the Mihon backup", it) }.getOrNull()
            if (candidate != null && candidate.file.modified >= (_ahead.value?.file?.modified ?: 0L)) _ahead.value = candidate
        }
        return MangaScanResult(scanned, series, unreadable)
    }

    private companion object {
        const val TAG = "Honmani.manga.folders"
    }
}

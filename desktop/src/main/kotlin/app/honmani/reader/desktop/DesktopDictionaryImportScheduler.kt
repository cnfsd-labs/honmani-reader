package app.honmani.reader.desktop

import app.honmani.reader.data.dictionary.CatalogDictionary
import app.honmani.reader.data.dictionary.DictionaryAlreadyInstalledException
import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.dictionary.DictionaryFileFormat
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.dictionary.DictionaryImporter
import app.honmani.reader.data.dictionary.DictionaryUpdate
import app.honmani.reader.data.dictionary.DownloadCheck
import app.honmani.reader.data.dictionary.DownloadException
import app.honmani.reader.data.dictionary.DownloadProgress
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.dictionary.ImportError
import app.honmani.reader.data.dictionary.ImportStatus
import app.honmani.reader.data.dictionary.IncompleteReleaseException
import app.honmani.reader.data.dictionary.NoTermsException
import app.honmani.reader.data.dictionary.ReplacedDictionaryGoneException
import app.honmani.reader.data.dictionary.withReleaseFallback
import app.honmani.reader.data.dictionary.yomitan.InvalidDictionaryException
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coroutine-backed sequential [DictionaryImportScheduler] for desktop JVM.
 *
 * Mirrors Android's `WorkManagerDictionaryImportScheduler` behavior: runs one download/import
 * at a time in FIFO order, supports resumable downloads via `.part` files and publisher release
 * fallbacks, and reports live [ImportStatus] updates.
 */
class DesktopDictionaryImportScheduler(
    private val importer: DictionaryImporter,
    private val downloader: DictionaryDownloader,
    private val cacheDir: File,
    private val scope: CoroutineScope,
) : DictionaryImportScheduler {
    private val lock = Any()
    private val pending = ArrayDeque<Task>()
    private val statuses = LinkedHashMap<String, ImportStatus>()
    private val _imports = MutableStateFlow<List<ImportStatus>>(emptyList())
    override val imports: Flow<List<ImportStatus>> = _imports.asStateFlow()

    private var activeId: String? = null
    private var activeJob: Job? = null

    override fun enqueue(uri: String) {
        val id = UUID.randomUUID().toString()
        submit(Task.LocalFile(id = id, pathOrUri = uri))
    }

    override fun download(dictionary: CatalogDictionary) {
        val id = UUID.randomUUID().toString()
        submit(
            Task.Remote(
                id = id,
                name = dictionary.name,
                url = dictionary.url,
                fallbackUrl = dictionary.fallbackUrl,
                format = dictionary.format,
                dictionaryId = dictionary.id,
                replaces = null,
            ),
        )
    }

    override fun update(update: DictionaryUpdate) {
        val id = UUID.randomUUID().toString()
        submit(
            Task.Remote(
                id = id,
                name = update.name,
                url = update.downloadUrl,
                fallbackUrl = null,
                format = DictionaryFileFormat.YOMITAN,
                dictionaryId = null,
                replaces = update.dictionaryId,
            ),
        )
    }

    override fun cancel(id: String) {
        synchronized(lock) {
            val queued = pending.firstOrNull { it.id == id }
            if (queued != null) {
                pending.remove(queued)
                statuses[id] = ImportStatus.Failed(
                    id = id,
                    error = ImportError.CANCELLED,
                    detail = null,
                    dictionaryId = queued.dictionaryId,
                    replaces = queued.replaces,
                )
                publishLocked()
                return
            }
            if (activeId == id) {
                activeJob?.cancel()
            }
        }
    }

    override fun clearFailures() {
        synchronized(lock) {
            statuses.entries.removeAll { it.value is ImportStatus.Failed }
            publishLocked()
        }
    }

    private fun submit(task: Task) {
        synchronized(lock) {
            // Asked for twice, it comes once.
            val onItsWay = statuses.values.any {
                it !is ImportStatus.Failed &&
                    (task.dictionaryId != null && it.dictionaryId == task.dictionaryId || task.replaces != null && it.replaces == task.replaces)
            }
            if (onItsWay) return
            pending.addLast(task)
            statuses[task.id] = ImportStatus.Queued(
                id = task.id,
                replaces = task.replaces,
                dictionaryId = task.dictionaryId,
            )
            publishLocked()
            if (activeJob == null || activeJob?.isCompleted == true) {
                pumpNextLocked()
            }
        }
    }

    private fun pumpNextLocked() {
        val next = pending.removeFirstOrNull() ?: run {
            activeId = null
            activeJob = null
            return
        }
        activeId = next.id
        statuses[next.id] = ImportStatus.Running(
            id = next.id,
            progress = null,
            replaces = next.replaces,
            dictionaryId = next.dictionaryId,
        )
        publishLocked()

        activeJob = scope.launch(Dispatchers.IO) {
            val tempCopy = File(cacheDir, "dictionary-import-${next.id}.zip")
            try {
                cacheDir.mkdirs()
                when (next) {
                    is Task.LocalFile -> {
                        val file = resolveLocalFile(next.pathOrUri)
                            ?: throw InvalidDictionaryException("Could not open dictionary file")
                        importer.import(file = file, format = DictionaryFileFormat.YOMITAN) { progress ->
                            updateStatus(
                                next.id,
                                ImportStatus.Running(
                                    id = next.id,
                                    progress = progress,
                                    replaces = next.replaces,
                                    dictionaryId = next.dictionaryId,
                                ),
                            )
                        }
                    }
                    is Task.Remote -> {
                        withReleaseFallback(next.name, next.url, next.fallbackUrl) { fromUrl ->
                            val partial = DictionaryDownloader.partialFile(cacheDir, fromUrl)
                            downloader.download(fromUrl, tempCopy, partial = partial) { done, total ->
                                updateStatus(
                                    next.id,
                                    ImportStatus.Running(
                                        id = next.id,
                                        progress = null,
                                        download = DownloadProgress(next.name, done, total),
                                        replaces = next.replaces,
                                        dictionaryId = next.dictionaryId,
                                    ),
                                )
                            }
                            if (next.format == DictionaryFileFormat.YOMITAN && !DownloadCheck.hasContentBank(tempCopy)) {
                                throw IncompleteReleaseException(next.name)
                            }
                            importer.import(tempCopy, next.format, next.replaces) { progress ->
                                updateStatus(
                                    next.id,
                                    ImportStatus.Running(
                                        id = next.id,
                                        progress = progress,
                                        replaces = next.replaces,
                                        dictionaryId = next.dictionaryId,
                                    ),
                                )
                            }
                        }
                    }
                }
                removeStatus(next.id)
            } catch (e: CancellationException) {
                if (next is Task.Remote) {
                    listOfNotNull(next.url, next.fallbackUrl).forEach { url ->
                        DictionaryDownloader.discardPartial(DictionaryDownloader.partialFile(cacheDir, url))
                    }
                }
                updateStatus(
                    next.id,
                    ImportStatus.Failed(
                        id = next.id,
                        error = ImportError.CANCELLED,
                        detail = null,
                        dictionaryId = next.dictionaryId,
                        replaces = next.replaces,
                    ),
                )
                throw e
            } catch (e: DownloadException) {
                updateStatus(
                    next.id,
                    ImportStatus.Failed(
                        id = next.id,
                        error = ImportError.DOWNLOAD_FAILED,
                        detail = e.message,
                        dictionaryId = next.dictionaryId,
                        reason = e.reason,
                        replaces = next.replaces,
                    ),
                )
            } catch (e: InvalidDictionaryException) {
                updateStatus(
                    next.id,
                    ImportStatus.Failed(
                        id = next.id,
                        error = ImportError.INVALID,
                        detail = e.message,
                        dictionaryId = next.dictionaryId,
                        replaces = next.replaces,
                    ),
                )
            } catch (e: DictionaryAlreadyInstalledException) {
                updateStatus(
                    next.id,
                    ImportStatus.Failed(
                        id = next.id,
                        error = ImportError.ALREADY_INSTALLED,
                        detail = e.title,
                        dictionaryId = next.dictionaryId,
                        replaces = next.replaces,
                    ),
                )
            } catch (e: NoTermsException) {
                updateStatus(
                    next.id,
                    ImportStatus.Failed(
                        id = next.id,
                        error = ImportError.NO_TERMS,
                        detail = e.title,
                        dictionaryId = next.dictionaryId,
                        replaces = next.replaces,
                    ),
                )
            } catch (e: IncompleteReleaseException) {
                updateStatus(
                    next.id,
                    ImportStatus.Failed(
                        id = next.id,
                        error = ImportError.INCOMPLETE_RELEASE,
                        detail = e.name,
                        dictionaryId = next.dictionaryId,
                        replaces = next.replaces,
                    ),
                )
            } catch (_: ReplacedDictionaryGoneException) {
                removeStatus(next.id)
            } catch (e: Exception) {
                HonmaniLog.w(TAG, "Dictionary import failed", e)
                updateStatus(
                    next.id,
                    ImportStatus.Failed(
                        id = next.id,
                        error = ImportError.FAILED,
                        detail = e.message,
                        dictionaryId = next.dictionaryId,
                        reason = FailureReason.of(e),
                        replaces = next.replaces,
                    ),
                )
            } finally {
                if (tempCopy.exists()) tempCopy.delete()
                synchronized(lock) {
                    if (activeId == next.id) {
                        activeId = null
                        activeJob = null
                        pumpNextLocked()
                    }
                }
            }
        }
    }

    private fun resolveLocalFile(pathOrUri: String): File? {
        val trimmed = pathOrUri.trim()
        if (trimmed.isEmpty()) return null
        val file = if (trimmed.startsWith("file:", ignoreCase = true)) {
            runCatching { File(URI(trimmed)) }.getOrNull()
        } else {
            File(trimmed)
        }
        return file?.takeIf { it.isFile }
    }

    private fun updateStatus(id: String, status: ImportStatus) {
        synchronized(lock) {
            statuses[id] = status
            publishLocked()
        }
    }

    private fun removeStatus(id: String) {
        synchronized(lock) {
            statuses.remove(id)
            publishLocked()
        }
    }

    private fun publishLocked() {
        _imports.value = statuses.values.toList()
    }

    private sealed interface Task {
        val id: String
        val dictionaryId: String?
        val replaces: Long?

        data class LocalFile(
            override val id: String,
            val pathOrUri: String,
        ) : Task {
            override val dictionaryId: String? = null
            override val replaces: Long? = null
        }

        data class Remote(
            override val id: String,
            val name: String,
            val url: String,
            val fallbackUrl: String?,
            val format: DictionaryFileFormat,
            override val dictionaryId: String?,
            override val replaces: Long?,
        ) : Task
    }

    private companion object {
        const val TAG = "Honmani.dictionaries"
    }
}

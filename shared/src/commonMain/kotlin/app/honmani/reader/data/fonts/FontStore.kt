package app.honmani.reader.data.fonts

import app.honmani.reader.data.dictionary.DownloadException
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.replaceFileAtomically
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a catalog font stands on this phone. */
sealed interface FontState {
    data object Available : FontState

    /** [progress] from 0 to 1, or null while the size is unknown. */
    data class Downloading(val progress: Float?) : FontState

    data object Installed : FontState

    data class Failed(val reason: FailureReason) : FontState
}

/**
 * The downloaded reader fonts, in [dir] under their catalog file names (served to the reader by
 * `FontPathHandler`). A few MB each, so they download in the app's scope rather than as
 * WorkManager jobs; an interrupted download leaves only a `.part` file, removed on the next try.
 */
class FontStore(
    private val dir: File,
    private val scope: CoroutineScope,
    /** Downloads a URL into a file, reporting bytes done and the total (-1 if unknown). */
    private val download: suspend (url: String, destination: File, onProgress: suspend (Long, Long) -> Unit) -> Unit,
    private val catalog: List<CatalogFont> = FontCatalog.fonts,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _states = MutableStateFlow(catalog.associate { it.id to stateOnDisk(it) })
    val states: StateFlow<Map<String, FontState>> = _states.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()

    private val _own = MutableStateFlow(ownOnDisk())

    /** The fonts the reader added from files, by name. */
    val own: StateFlow<List<OwnFont>> = _own.asStateFlow()

    fun file(font: CatalogFont): File = File(dir, font.fileName)

    fun file(font: OwnFont): File = File(dir, font.fileName)

    /** Keeps a copy of the font file [open] gives, called [pickedName]; null if it is none this device can draw ([draws]). */
    suspend fun add(pickedName: String, open: () -> InputStream?, draws: suspend (File) -> Boolean = { true }): OwnFont? {
        val part = File(dir, "own-${System.nanoTime()}.part")
        try {
            val added = withContext(io) {
                dir.mkdirs()
                if (!copyFont(open, part)) return@withContext null
                val extension = OwnFont.extensionOf(part) ?: return@withContext null
                val file = File(dir, "own-${sha256(part).take(OWN_ID_LENGTH)}.$extension")
                // Added before: the same file, already known to work.
                if (!file.isFile) {
                    if (!draws(part) || !replaceFileAtomically(part, file)) return@withContext null
                }
                OwnFont.displayName(pickedName).takeIf { it.isNotEmpty() }?.let { OwnFont.nameFile(file).writeText(it) }
                OwnFont.of(file)
            }
            if (added != null) _own.value = withContext(io) { ownOnDisk() }
            return added
        } catch (e: IOException) {
            return null
        } catch (e: SecurityException) {
            return null
        } finally {
            withContext(NonCancellable + io) { part.delete() }
        }
    }

    suspend fun delete(font: OwnFont) {
        withContext(io) {
            file(font).delete()
            OwnFont.nameFile(file(font)).delete()
        }
        _own.update { list -> list.filter { it.id != font.id } }
    }

    private fun ownOnDisk(): List<OwnFont> = dir.listFiles().orEmpty().mapNotNull(OwnFont::of).sortedBy { it.name.lowercase() }

    /** False if there is nothing to read or it is far too big for a font. */
    private fun copyFont(open: () -> InputStream?, to: File): Boolean {
        val input = open() ?: return false
        input.use {
            to.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = it.read(buffer)
                    if (read < 0) return true
                    total += read
                    if (total > MAX_OWN_BYTES) return false
                    output.write(buffer, 0, read)
                }
            }
        }
        return true
    }

    /** The catalog fonts that are on this phone. */
    fun installed(): List<CatalogFont> = catalog.filter { _states.value[it.id] == FontState.Installed }

    /** Starts downloading [font]; does nothing while it downloads or once it is installed. */
    fun download(font: CatalogFont) {
        val state = _states.value[font.id]
        if (state is FontState.Downloading || state == FontState.Installed) return
        set(font, FontState.Downloading(null))
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val part = File(dir, font.fileName + ".part")
            try {
                withContext(io) { dir.mkdirs() }
                val limit = font.sizeBytes + SIZE_MARGIN_BYTES
                download(font.url, part) { done, total ->
                    // A file far bigger than the catalog says is not this font: stop early.
                    if (done > limit || total > limit) throw DownloadException("The download is larger than this font")
                    val size = if (total > 0) total else font.sizeBytes
                    set(font, FontState.Downloading((done.toFloat() / size).coerceIn(0f, 1f)))
                }
                withContext(io) {
                    if (part.length() > limit) throw DownloadException("The download is larger than this font")
                    if (sha256(part) != font.sha256) throw IOException("The downloaded file is damaged")
                    if (!replaceFileAtomically(part, file(font))) throw IOException("Could not save the font")
                }
                set(font, FontState.Installed)
            } catch (e: Exception) {
                withContext(NonCancellable + io) { part.delete() }
                // A cancelled download (the font was deleted meanwhile) is not a failure.
                if (e is CancellationException) throw e
                if (isActive) set(font, FontState.Failed(FailureReason.of(e)))
            } finally {
                // Only this download's own entry: a newer download may have replaced it.
                jobs.remove(font.id, coroutineContext.job)
            }
        }
        jobs[font.id] = job
        job.start()
    }

    /** Removes [font] (or stops its download, waiting for it to end before removing its files). */
    fun delete(font: CatalogFont) {
        val running = jobs.remove(font.id)
        scope.launch {
            running?.cancelAndJoin()
            withContext(io) {
                file(font).delete()
                File(dir, font.fileName + ".part").delete()
            }
            set(font, FontState.Available)
        }
    }

    private fun set(font: CatalogFont, state: FontState) = _states.update { it + (font.id to state) }

    private fun stateOnDisk(font: CatalogFont): FontState =
        if (file(font).isFile) FontState.Installed else FontState.Available

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        /** How much bigger than the catalog's size a download may grow before it is stopped. */
        const val SIZE_MARGIN_BYTES = 1L shl 20

        /** The biggest Japanese fonts with every weight in one file are about 30 MB. */
        const val MAX_OWN_BYTES = 64L shl 20
        const val OWN_ID_LENGTH = 12
    }
}

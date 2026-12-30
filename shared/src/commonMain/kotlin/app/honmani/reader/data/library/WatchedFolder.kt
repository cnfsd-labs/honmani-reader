package app.honmani.reader.data.library

import app.honmani.reader.data.backup.FolderTarget
import app.honmani.reader.platform.KeyValueStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

/**
 * The one folder the library looks in for new books each time it opens (optional, off by default).
 * Kept in the "device" preferences, so it is never backed up: the folder and its permission belong
 * to this phone. [seen] lives in the no-backup storage.
 */
class WatchedFolder(
    private val preferences: KeyValueStore,
    seenFile: File,
    private val target: FolderTarget,
    /** Whether the app still holds the persisted permission for a folder. */
    private val permitted: (String) -> Boolean,
) {
    val seen = SeenFiles(seenFile)

    sealed interface State {
        data object None : State

        data class Watching(val name: String) : State

        /** The permission is gone or the folder could not be read at the last scan. */
        data class Unavailable(val name: String) : State
    }

    /** The folder's tree address, or null if none is watched. */
    val folder: String? get() = preferences.getString(KEY_FOLDER, null)

    /** Whether the folder can be read now: the permission is still held. */
    fun isPermitted(): Boolean = folder?.let(permitted) == true

    fun state(): State {
        val folder = folder ?: return State.None
        val name = nameOf(folder)
        return if (!permitted(folder) || preferences.getBoolean(KEY_PROBLEM, false)) State.Unavailable(name) else State.Watching(name)
    }

    /**
     * Calls [onChange] (on the main thread) whenever the folder or its problem changes, also from a
     * scan; returns the function that stops it.
     */
    fun observe(onChange: () -> Unit): () -> Unit =
        preferences.registerListener { key ->
            if (key == null || key == KEY_FOLDER || key == KEY_PROBLEM) onChange()
        }

    /** The last scan found the folder unreadable ([problem]) or fine. */
    fun setProblem(problem: Boolean) {
        if (preferences.getBoolean(KEY_PROBLEM, false) != problem) {
            preferences.edit { putBoolean(KEY_PROBLEM, problem) }
        }
    }

    /**
     * Watches [chosen] from now on, taking its permission (the old folder's is given up). Files
     * already in it are looked at on the next scan, as is everything after a change of folder.
     * Returns false if the permission could not be kept.
     */
    fun choose(chosen: String): Boolean {
        val old = folder
        try {
            target.grant(chosen)
        } catch (_: Exception) {
            return false
        }
        if (old != null && old != chosen) target.release(old)
        preferences.edit {
            putString(KEY_FOLDER, chosen)
            putBoolean(KEY_PROBLEM, false)
        }
        if (old != chosen) seen.clear()
        return true
    }

    /** Stops watching and gives up the permission. The books already imported stay. */
    fun stop() {
        folder?.let(target::release)
        preferences.edit {
            remove(KEY_FOLDER)
            remove(KEY_PROBLEM)
        }
        seen.clear()
    }

    companion object {
        private const val KEY_FOLDER = "watched_folder"
        private const val KEY_PROBLEM = "watched_folder_problem"

        /** The folder's name for the settings row: the last part of its path. */
        fun nameOf(folder: String): String {
            val raw = folder.substringBefore('?').substringBefore('#')
                .replace('\\', '/')
                .trimEnd('/')
            val segment = raw.substringAfterLast('/')
            val id = decodePercent(segment)
            return id.substringAfterLast('/').substringAfterLast(':').ifBlank { id }
        }

        /** Where a folder is, readable; null for a provider whose ids say nothing (`msd:269`). */
        fun pathOf(folder: String): String? {
            if (!folder.startsWith("content://")) return folder
            if (!folder.startsWith("content://com.android.externalstorage.documents/")) return null
            return decodePercent(folder.trimEnd('/').substringAfterLast('/')).substringAfter(':').ifBlank { null }
        }

        private fun decodePercent(value: String): String {
            if ('%' !in value) return value
            val out = ByteArrayOutputStream(value.length)
            var i = 0
            while (i < value.length) {
                val c = value[i]
                if (c == '%' && i + 2 < value.length) {
                    val hi = value[i + 1].digitToIntOrNull(16)
                    val lo = value[i + 2].digitToIntOrNull(16)
                    if (hi != null && lo != null) {
                        out.write((hi shl 4) or lo)
                        i += 3
                        continue
                    }
                }
                out.write(c.toString().toByteArray(Charsets.UTF_8))
                i++
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}

/**
 * Files the watched folder's scan has dealt with, by document id, with the size and modified time
 * they had then: an unchanged one is not read again. A tab-separated text file, one file per line.
 */
class SeenFiles(private val file: File) {
    private var stamps: MutableMap<String, String>? = null

    @Synchronized
    private fun load(): MutableMap<String, String> = stamps ?: run {
        val map = LinkedHashMap<String, String>()
        try {
            if (file.exists()) {
                for (line in file.readLines()) {
                    val parts = line.split('\t', limit = 2)
                    if (parts.size == 2) map[parts[1]] = parts[0]
                }
            }
        } catch (_: IOException) {
            map.clear()
        }
        map.also { stamps = it }
    }

    private fun stamp(entry: TreeEntry) = "${entry.size}:${entry.modified}"

    @Synchronized
    fun isUnchanged(entry: TreeEntry): Boolean = load()[entry.id] == stamp(entry)

    @Synchronized
    fun mark(entry: TreeEntry) {
        load()[entry.id] = stamp(entry)
    }

    @Synchronized
    fun size(): Int = load().size

    @Synchronized
    fun clear() {
        stamps = LinkedHashMap()
        file.delete()
    }

    /** Writes the list; a failure only means the next scan looks at those files again. */
    @Synchronized
    fun save() {
        val map = stamps ?: return
        try {
            file.parentFile?.mkdirs()
            file.writeText(map.entries.joinToString("\n") { "${it.value}\t${it.key.replace('\n', ' ')}" })
        } catch (_: IOException) {
            // Nothing to do.
        }
    }
}

/** What a scan of the watched folder found to add. */
data class WatchedScan(
    val files: List<TreeEntry>,
    /** The content hash of each of [files], by document id. */
    val hashes: Map<String, String> = emptyMap(),
    /** New files whose content the reader had removed from the library before. */
    val removed: Int,
    val unreadableFolders: Int,
    val incomplete: Boolean,
    /** New files larger than a book may be, skipped unread; the library counts them as failed once. */
    val tooLarge: Int = 0,
)

object WatchedFolderScan {
    /** How long a file must stay unmodified before a scan imports it (it may still be copied in). */
    const val SETTLE_MILLIS = 15_000L

    /**
     * A copy may keep the source's modified time, so new files are also listed again this long
     * after the first look (and their hashing): one whose size changed meanwhile waits.
     */
    const val RECHECK_MILLIS = 1_500L

    /**
     * A modified time further than this in the future (a wrong clock where the file was made) never
     * settles: such a file counts as settled at once, the recheck still catches a copy in progress.
     */
    const val FUTURE_MILLIS = 60_000L

    /**
     * Walks [tree] (same limits as the folder import) and returns the book files that are new or
     * changed since [seen]. Those are hashed with [hashOf] (null: could not be read, tried again
     * next time); one whose hash is in [removedHashes] is marked seen and left out. Unchanged
     * files are not read at all. A file modified at or after [modifiedBefore] may still be being
     * copied into the folder: it is left alone (not hashed, not marked) until a later scan, unless its
     * time lies more than [FUTURE_MILLIS] ahead. A file
     * larger than [BookImporter.MAX_BOOK_BYTES] is marked seen without being read. The folder is
     * listed again [recheckMillis] after the first look; a file whose size or modified time
     * changed meanwhile is still being copied and is left for a later scan too.
     */
    suspend fun find(
        tree: DocumentTree,
        seen: SeenFiles,
        removedHashes: Set<String>,
        modifiedBefore: Long = Long.MAX_VALUE,
        recheckMillis: Long = RECHECK_MILLIS,
        hashOf: suspend (TreeEntry) -> String?,
    ): WatchedScan {
        val listedAt = System.currentTimeMillis()
        val scan = TreeWalker.findBooks(tree)
        val candidates = mutableListOf<Pair<TreeEntry, String>>()
        val files = mutableListOf<TreeEntry>()
        val hashes = HashMap<String, String>()
        var removed = 0
        var tooLarge = 0
        for (entry in scan.files) {
            coroutineContext.ensureActive()
            if (seen.isUnchanged(entry)) continue
            if (entry.modified >= modifiedBefore && entry.modified <= listedAt + FUTURE_MILLIS) continue
            if (entry.size > BookImporter.MAX_BOOK_BYTES) {
                // The import would refuse it: don't read it at every scan.
                seen.mark(entry)
                tooLarge++
                continue
            }
            val hash = hashOf(entry) ?: continue
            candidates += entry to hash
        }
        if (candidates.isNotEmpty()) {
            delay(recheckMillis - (System.currentTimeMillis() - listedAt))
            val now = TreeWalker.findBooks(tree).files.associateBy { it.id }
            candidates.retainAll { (entry, _) -> now[entry.id]?.let { it.size == entry.size && it.modified == entry.modified } == true }
        }
        for ((entry, hash) in candidates) {
            if (hash in removedHashes) {
                seen.mark(entry)
                removed++
            } else {
                files += entry
                hashes[entry.id] = hash
            }
        }
        return WatchedScan(files, hashes, removed, scan.unreadableFolders, scan.incomplete, tooLarge)
    }

    /** SHA-256 of [input] as lowercase hex, the same as a book's content hash. */
    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

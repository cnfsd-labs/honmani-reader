package app.honmani.reader.data.backup

import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueEditor
import app.honmani.reader.platform.KeyValueStore
import java.io.ByteArrayOutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How this phone's sync file stands (Settings → Sync folder). */
sealed interface SyncFolderState {
    data object Off : SyncFolderState

    /** A folder is chosen ([name] as the provider calls it); [lastAt] is when the file was last written (epoch ms). */
    data class On(
        val name: String?,
        val lastAt: Long?,
        /** The phones whose files the last sync that took any in merged, and when (epoch ms). */
        val syncedWith: List<String> = emptyList(),
        val syncedAt: Long? = null,
        /** A phone whose file this Honmani is too old to read. */
        val newerDevice: String? = null,
        /** A file with dates far in the future, waiting for the reader's decision ([SyncFolder.mergeHeld], [SyncFolder.skipHeld]). */
        val held: HeldFile? = null,
        /** Another phone's file that could not be read or merged at the last sync: its phone, or "" when the file is too damaged to tell. */
        val unreadable: String? = null,
    ) : SyncFolderState

    /** The last write failed: the folder is gone, or the right to write to it. */
    data class Unavailable(val name: String?) : SyncFolderState
}

/** A phone's file held back because its dates lie in the future: the phone, and the latest date in the file (epoch ms). */
data class HeldFile(val device: String, val latest: Long)

/**
 * Keeps this phone in step with the reader's other phones through a folder they chose (a Syncthing,
 * Nextcloud or Drive folder). Each phone writes one file of its own, `honmani-sync-<installationId>.zip`,
 * and reads the others' ([SyncMerge]). One writer per file, so folder sync tools never see a conflict.
 * It is a [BackupFile] with the sync additions and without what stays on the phone (most settings,
 * book servers, passwords). Honmani makes no network call; moving the files is the folder app's job.
 *
 * Off by default. [sync] reads and writes when the app comes to the front and right after the folder
 * is chosen; [write] only writes, when it goes to the background. A file is merged once, unless it
 * changes; one that fails (still being copied, say) is tried again next time and named in the state
 * ([SyncFolderState.On.unreadable]) until it works. The own file is written
 * only if the content changed. A failure only shows as [SyncFolderState.Unavailable]. The folder is
 * tied to this phone ("device" preferences, not backed up).
 *
 * A phone with a wrong clock writes edit times in the future, which would beat every later edit once
 * its clock is right. A file with a time more than a day ahead ([SyncStamps]) is therefore not merged
 * but held ([SyncFolderState.On.held]): [mergeHeld] takes it with those times set back to the ceiling,
 * [skipHeld] leaves it (it is looked at again only when the file changes). Other files go on meanwhile.
 */
class SyncFolder(
    private val device: KeyValueStore,
    private val target: FolderTarget,
    private val installationId: () -> String,
    private val deviceName: String,
    /** Builds the file's content for this phone (see [Backup.export]). */
    private val export: suspend (SyncIdentity) -> BackupFile,
    /** Takes another phone's file into this phone's data. */
    private val merge: suspend (BackupFile) -> Unit,
    /** Drops deletion markers deleted before the given time (epoch ms). */
    private val pruneTombstones: suspend (before: Long) -> Unit,
    /** Shared with the other writers of backup files, so they never run at once. */
    private val mutex: Mutex = Mutex(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<SyncFolderState> = _state.asStateFlow()

    /** The folder written into (a tree address), or null when sync is off. */
    val folder: String? get() = device.getString(KEY_FOLDER, null)

    private fun read(): SyncFolderState {
        val folder = device.getString(KEY_FOLDER, null) ?: return SyncFolderState.Off
        val name = device.getString(KEY_NAME, null)
        return if (device.getBoolean(KEY_FAILED, false)) {
            SyncFolderState.Unavailable(name)
        } else {
            SyncFolderState.On(
                name,
                device.getLong(KEY_LAST, 0L).takeIf { it > 0 },
                device.getString(KEY_SYNCED_WITH, null)?.split(NAME_SEPARATOR).orEmpty(),
                device.getLong(KEY_SYNCED_AT, 0L).takeIf { it > 0 },
                device.getString(KEY_NEWER, null),
                device.getString(KEY_HELD_STAMP, null)?.let {
                    HeldFile(device.getString(KEY_HELD_NAME, null) ?: ANOTHER_PHONE, device.getLong(KEY_HELD_LATEST, 0L))
                },
                device.getString(KEY_UNREADABLE, null),
            )
        }
    }

    /** Held while the settings of a folder are written: a run still under way for the folder before must not write its own into them. */
    private val changing = Any()

    private fun edit(of: String, block: KeyValueEditor.() -> Unit) = synchronized(changing) { if (device.getString(KEY_FOLDER, null) == of) device.edit(block) }

    /** Starts syncing into [folder] (a tree address the reader picked). Returns whether it was accepted. */
    fun choose(folder: String): Boolean {
        try {
            target.grant(folder)
        } catch (e: Exception) {
            HonmaniLog.w("Honmani.sync", "Folder not accepted", e)
            return false
        }
        val earlier = device.getString(KEY_FOLDER, null)
        if (earlier != null && earlier != folder) target.release(earlier)
        synchronized(changing) { device.edit {
            putString(KEY_FOLDER, folder)
            putString(KEY_NAME, target.displayName(folder))
            remove(KEY_LAST)
            remove(KEY_FINGERPRINT)
            remove(KEY_SEEN)
            remove(KEY_SYNCED_WITH)
            remove(KEY_SYNCED_AT)
            remove(KEY_NEWER)
            remove(KEY_UNREADABLE)
            remove(KEY_HELD_STAMP)
            remove(KEY_HELD_ADDRESS)
            remove(KEY_HELD_NAME)
            remove(KEY_HELD_LATEST)
            putBoolean(KEY_FAILED, false)
        } }
        _state.value = read()
        return true
    }

    /** Stops syncing: gives the folder's right back and forgets it. The file already there stays. */
    fun disable() {
        device.getString(KEY_FOLDER, null)?.let(target::release)
        synchronized(changing) { device.edit {
            remove(KEY_FOLDER)
            remove(KEY_NAME)
            remove(KEY_LAST)
            remove(KEY_FINGERPRINT)
            remove(KEY_FAILED)
            remove(KEY_SEEN)
            remove(KEY_SYNCED_WITH)
            remove(KEY_SYNCED_AT)
            remove(KEY_NEWER)
            remove(KEY_UNREADABLE)
            remove(KEY_HELD_STAMP)
            remove(KEY_HELD_ADDRESS)
            remove(KEY_HELD_NAME)
            remove(KEY_HELD_LATEST)
        } }
        _state.value = SyncFolderState.Off
    }

    /** Writes the file if sync is on and something changed; never throws. */
    suspend fun write() {
        mutex.withLock { writeLocked() }
    }

    /** Merges the other phones' changed files, then writes this phone's, if sync is on; never throws. */
    suspend fun sync() {
        mutex.withLock {
            val folder = device.getString(KEY_FOLDER, null) ?: return
            withContext(Dispatchers.IO) {
                try {
                    readOthers(folder)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The write below finds out the same and shows it.
                    HonmaniLog.w("Honmani.sync", "Reading the sync folder failed", e)
                }
            }
            writeLocked()
        }
    }

    /** Merges [backup] (times beyond the ceiling set back) and returns its phone's name. */
    private suspend fun mergeFile(backup: BackupFile): String {
        merge(SyncStamps.clamp(backup, SyncStamps.ceiling(now())))
        return backup.deviceName ?: ANOTHER_PHONE
    }

    /** Notes the phones whose files were just merged, if any. */
    private fun noteSynced(folder: String, names: Collection<String>) {
        if (names.isEmpty()) return
        edit(folder) {
            putString(KEY_SYNCED_WITH, names.joinToString(NAME_SEPARATOR))
            putLong(KEY_SYNCED_AT, now())
        }
    }

    private suspend fun readOthers(folder: String) {
        val id = installationId()
        val seen = device.getStringSet(KEY_SEEN, null).orEmpty()
        val nowSeen = HashSet<String>()
        var newer: String? = null
        var unreadable: String? = null
        val heldStamp = device.getString(KEY_HELD_STAMP, null)
        var held: Held? = heldStamp?.let { Held(it, device.getString(KEY_HELD_ADDRESS, null).orEmpty(), device.getString(KEY_HELD_NAME, null) ?: ANOTHER_PHONE, device.getLong(KEY_HELD_LATEST, 0L)) }
        var heldPresent = false
        val merged = LinkedHashSet<String>()
        for (file in target.list(folder)) {
            if (!OTHER_FILE.matches(file.name) || file.name == fileName(id)) continue
            val stamp = "${file.address}|${file.size}|${file.modified}"
            if (stamp in seen) {
                nowSeen += stamp
                continue
            }
            if (stamp == heldStamp) {
                heldPresent = true
                continue
            }
            var from: String? = null
            try {
                val backup = target.read(file.address).use { BackupCodec.read(it) }
                from = backup.deviceName ?: ANOTHER_PHONE
                when {
                    backup.syncFormat == null || backup.deviceId == id -> nowSeen += stamp
                    backup.syncFormat > FORMAT -> newer = backup.deviceName ?: ANOTHER_PHONE
                    else -> {
                        val latest = SyncStamps.latest(backup)
                        if (latest > SyncStamps.ceiling(now())) {
                            // One question at a time; a second such file is looked at again once this one is settled.
                            if (held == null) {
                                held = Held(stamp, file.address, backup.deviceName ?: ANOTHER_PHONE, latest)
                                heldPresent = true
                            }
                        } else {
                            merged += mergeFile(backup)
                            nowSeen += stamp
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: NewerBackupException) {
                newer = e.deviceName ?: ANOTHER_PHONE
            } catch (e: Exception) {
                // Half copied, or a merge that failed: not marked as seen, so it is tried again.
                HonmaniLog.w("Honmani.sync", "Merging a sync file failed", e)
                if (unreadable == null) unreadable = from.orEmpty()
            }
        }
        noteSynced(folder, merged)
        // A held file that changed or went away is no longer the one the reader was asked about.
        if (!heldPresent) held = null
        val keep = held
        edit(folder) {
            putStringSet(KEY_SEEN, nowSeen)
            putString(KEY_NEWER, newer)
            putString(KEY_UNREADABLE, unreadable)
            if (keep == null) {
                remove(KEY_HELD_STAMP)
                remove(KEY_HELD_ADDRESS)
                remove(KEY_HELD_NAME)
                remove(KEY_HELD_LATEST)
            } else {
                putString(KEY_HELD_STAMP, keep.stamp)
                putString(KEY_HELD_ADDRESS, keep.address)
                putString(KEY_HELD_NAME, keep.name)
                putLong(KEY_HELD_LATEST, keep.latest)
            }
        }
    }

    private class Held(val stamp: String, val address: String, val name: String, val latest: Long)

    /** Takes in the held file with its future dates set back to a day from now, then writes this phone's file. Never throws. */
    suspend fun mergeHeld() = settleHeld(take = true)

    /** Leaves the held file out; it is asked about again only if the file changes. Never throws. */
    suspend fun skipHeld() = settleHeld(take = false)

    private suspend fun settleHeld(take: Boolean) {
        mutex.withLock {
            val folder = device.getString(KEY_FOLDER, null) ?: return
            val stamp = device.getString(KEY_HELD_STAMP, null) ?: return
            val address = device.getString(KEY_HELD_ADDRESS, null).orEmpty()
            withContext(Dispatchers.IO) {
                try {
                    if (take) noteSynced(folder, listOf(mergeFile(target.read(address).use { BackupCodec.read(it) })))
                    val seen = device.getStringSet(KEY_SEEN, null).orEmpty() + stamp
                    edit(folder) {
                        putStringSet(KEY_SEEN, seen)
                        remove(KEY_HELD_STAMP)
                        remove(KEY_HELD_ADDRESS)
                        remove(KEY_HELD_NAME)
                        remove(KEY_HELD_LATEST)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Still being copied, say: the question stays.
                    HonmaniLog.w("Honmani.sync", "Merging the held sync file failed", e)
                }
            }
            writeLocked()
        }
    }

    private suspend fun writeLocked() {
        val folder = device.getString(KEY_FOLDER, null) ?: return
        withContext(Dispatchers.IO) {
            val worked = try {
                writeFile(folder)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Permission lost, folder deleted, storage full, a provider that misbehaves.
                HonmaniLog.w("Honmani.sync", "Writing the sync file failed", e)
                false
            }
            edit(folder) { putBoolean(KEY_FAILED, !worked) }
            _state.value = read()
        }
    }

    private suspend fun writeFile(folder: String) {
        pruneTombstones(now() - TOMBSTONE_KEEP_MS)
        val id = installationId()
        val file = export(SyncIdentity(id, deviceName))
        val fingerprint = BackupCodec.fingerprint(file)
        val name = fileName(id)
        // The file may have been deleted from the folder since: then it is written again.
        if (device.getString(KEY_FINGERPRINT, null) == fingerprint && target.find(folder, name) != null) return
        val bytes = ByteArrayOutputStream().also { BackupCodec.write(file, it) }.toByteArray()
        target.replaceFile(folder, name, tempName(id)) { it.write(bytes) }
        edit(folder) {
            putString(KEY_FINGERPRINT, fingerprint)
            putLong(KEY_LAST, now())
        }
    }

    companion object {
        /** The first sync file format ([BackupFile.syncFormat]). */
        const val FORMAT = 1

        /** A deletion marker has reached every phone long before this. */
        const val TOMBSTONE_KEEP_MS = 365L * 24 * 60 * 60 * 1000

        fun fileName(installationId: String) = "honmani-sync-$installationId.zip"

        /**
         * The temporary file (the provider wants a zip's name to end in .zip, or it adds it itself).
         * A reader of the folder ignores names that start with a dot.
         */
        fun tempName(installationId: String) = ".honmani-sync-$installationId.part.zip"

        /** Another phone's file: no temporary file or a folder app's conflict copy ("name (1).zip", "name.sync-conflict-….zip"). */
        private val OTHER_FILE = Regex("^honmani-sync-[^. ]+\\.zip$")

        private const val ANOTHER_PHONE = "Another phone"

        /** Between the names in [KEY_SYNCED_WITH] (a phone's name has no line break). */
        private const val NAME_SEPARATOR = "\n"
        private const val KEY_SEEN = "sync_folder_seen"
        private const val KEY_SYNCED_WITH = "sync_folder_synced_with"
        private const val KEY_SYNCED_AT = "sync_folder_synced_at"
        private const val KEY_NEWER = "sync_folder_newer"
        private const val KEY_UNREADABLE = "sync_folder_unreadable"
        private const val KEY_HELD_STAMP = "sync_folder_held_stamp"
        private const val KEY_HELD_ADDRESS = "sync_folder_held_address"
        private const val KEY_HELD_NAME = "sync_folder_held_name"
        private const val KEY_HELD_LATEST = "sync_folder_held_latest"
        private const val KEY_FOLDER = "sync_folder_uri"
        private const val KEY_NAME = "sync_folder_name"
        private const val KEY_LAST = "sync_folder_last"
        private const val KEY_FAILED = "sync_folder_failed"
        private const val KEY_FINGERPRINT = "sync_folder_fingerprint"
    }
}

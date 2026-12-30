package app.honmani.reader.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.backup.AutoBackup
import app.honmani.reader.data.backup.BackupCodec
import app.honmani.reader.data.backup.BackupContents
import app.honmani.reader.data.backup.BackupFile
import app.honmani.reader.data.backup.BackupFormatException
import app.honmani.reader.data.backup.FolderBackupState
import app.honmani.reader.data.backup.FoundBackup
import app.honmani.reader.data.backup.ReaderSettingsCheck
import app.honmani.reader.data.backup.RestoreSummary
import app.honmani.reader.data.backup.TtuHistory
import app.honmani.reader.data.backup.contents
import app.honmani.reader.data.backup.withoutCatalogs
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.fonts.FontCatalog
import app.honmani.reader.data.fonts.FontState
import app.honmani.reader.data.settings.ReaderFont
import app.honmani.reader.data.settings.ReaderSettings
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.ui.reader.TtuLibraryException
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupState {
    data object Idle : BackupState

    data object Working : BackupState

    data object Saved : BackupState

    /**
     * A backup file was read; nothing is restored until the reader confirms. [found] is set when it
     * is the backup found in a newly chosen backup folder ([FoundBackup]).
     */
    data class Confirm(val backup: BackupFile, val contents: BackupContents, val found: FoundBackup? = null) : BackupState

    /** [history]: what came over was another reader's history. */
    data class Restored(val summary: RestoreSummary, val history: Boolean = false) : BackupState

    data object NotABackup : BackupState

    /** The file could not be read or written; [noSpace] when the phone's storage is full. */
    data class Failed(val noSpace: Boolean = false) : BackupState
}

/**
 * Settings → Back up and restore: writes a backup to a file the reader picks, or restores one.
 * Runs on the main thread, as the reader page (ttu's settings and positions) needs.
 */
class BackupViewModel(
    private val container: HonmaniContainer,
) : ViewModel() {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    /** Whether the automatic backup is over Android's 10 MB limit (see [AutoBackup.tooLarge]). */
    val tooLarge: StateFlow<Boolean> = container.autoBackup.tooLarge

    /** The folder backup, to tell whether it is on; its copy has no size limit. */
    val folderState: StateFlow<FolderBackupState> = container.folderBackup.state

    /** A backup found in a newly chosen backup folder, to offer ([offerFound]). */
    val foundBackup: StateFlow<FoundBackup?> = container.folderBackup.found

    /** The file name offered when saving. */
    fun fileName(today: LocalDate = LocalDate.now()) = "honmani-backup-$today.zip"

    /** Writes the backup to [handle] (see [HonmaniContainer.openOutput]). */
    fun export(handle: String) = launchWork {
        // ttu's settings live in the reader page; without it the backup has the rest.
        val readerSettings = try {
            container.ttuLibrary.readSettings()
        } catch (_: TtuLibraryException) {
            null
        }
        val backup = withContext(Dispatchers.Default) { container.backup.export(readerSettings) }
        withContext(Dispatchers.IO) {
            writeViaTemporaryFile(
                temporary = File(container.cacheDir, "backup-export.zip"),
                write = { BackupCodec.write(backup, it) },
                open = { container.openOutput(handle) ?: throw IOException("Cannot write $handle") },
            )
        }
        BackupState.Saved
    }

    /** Reads the file [handle] the reader picked; what it holds is shown before anything is restored. */
    fun restore(handle: String) = launchWork {
        val backup = withContext(Dispatchers.IO) {
            val input = container.openPicked(handle)?.input ?: throw IOException("Cannot read $handle")
            try {
                input.use { BackupCodec.read(it.buffered()) }
            } catch (e: BackupFormatException) {
                readHistory(handle) ?: throw e
            } catch (e: ZipException) {
                readHistory(handle) ?: throw e
            }
        }
        BackupState.Confirm(backup, backup.contents())
    }

    /** The history an export of ッツ or Hoshi Reader holds; read from a copy, as its zip needs a file. */
    private fun readHistory(handle: String): BackupFile? {
        val copy = File(container.cacheDir, "history-import.zip")
        try {
            val input = container.openPicked(handle)?.input ?: throw IOException("Cannot read $handle")
            input.use { from -> copy.outputStream().use(from::copyTo) }
            return TtuHistory.read(copy, System.currentTimeMillis())
        } finally {
            copy.delete()
        }
    }

    /** Offers the backup found in a newly chosen backup folder, once: it is dismissed as it is read. */
    fun offerFound(found: FoundBackup) = launchWork {
        val folderBackup = container.folderBackup
        folderBackup.dismissFound()
        val backup = folderBackup.read(found)
        BackupState.Confirm(backup, backup.contents(), found)
    }

    /** The reader confirmed the [BackupState.Confirm]; [withCatalogs] false leaves its book servers out. */
    fun confirmRestore(backup: BackupFile, withCatalogs: Boolean) = launchWork {
        restore(if (withCatalogs) backup else backup.withoutCatalogs())
    }

    /** Restores the backup the old phone left ([AutoBackup.offer]); answered once it is restored. */
    fun restoreAutoBackup() = launchWork {
        restoreOffered(container.autoBackup) { restore(it) }
    }

    /**
     * Merges [backup] into this phone's data and hands positions and reader settings to ttu. It
     * runs to the end even if the screen is left meanwhile: a half-finished restore would leave
     * positions and settings behind.
     */
    private suspend fun restore(backup: BackupFile): BackupState = withContext(NonCancellable) {
        val summary = try {
            withContext(Dispatchers.Default) { container.backup.restore(backup) }
        } finally {
            // Also after a failed step: the settings that did come back are in the preferences.
            reloadSettings()
        }
        val ttu = container.ttuLibrary
        // Books in the library whose position moved forward: ttu opens them there, unless progress
        // sync has a newer one when the book opens (the position keeps the time it was read).
        val restored = container.restoredBooks
        for (book in summary.positions) {
            val ttuId = book.ttuId ?: continue
            val position = withContext(Dispatchers.IO) { restored.takePosition(book.contentHash) } ?: continue
            try {
                ttu.setBookmark(ttuId, position.characters, position.progress.toDouble(), position.savedAt)
            } catch (_: TtuLibraryException) {
                // Given to ttu when the book opens.
                withContext(Dispatchers.IO) { restored.setPosition(book.contentHash, position) }
            }
        }
        backup.readerSettings?.let { stored ->
            val values = ReaderSettingsCheck.valid(stored).toMutableMap()
            // A downloaded font that isn't on this phone (yet) would keep books waiting for it.
            values[FONT_KEY]?.let { family ->
                val font = FontCatalog.byFamily(family)
                if (font != null && container.fontStore.states.value[font.id] != FontState.Installed) {
                    values[FONT_KEY] = ReaderFont.SERIF.storage
                }
            }
            if (values.isNotEmpty()) {
                // The data is merged by now: a reader page that doesn't answer must not turn this
                // into a failed restore.
                try {
                    ttu.writeSettings(values)
                    if (ReaderSettings.EINK in values) {
                        container.appearanceSettings.setEInk(ReaderSettings.fromStorage(values).eInk)
                    }
                    ttu.reload()
                } catch (e: TtuLibraryException) {
                    logWarning("Honmani.backup", "Reader settings could not be restored", e)
                }
            }
        }
        // The automatic backup (and the folder's copy) should hold what was just restored.
        container.saveAutoBackup(force = true)
        BackupState.Restored(summary, backup.history)
    }

    private fun reloadSettings() {
        container.appearanceSettings.reload()
        container.readingGoalSettings.reload()
        container.readingTimeSettings.reload()
        container.readAloudSettings.reload()
        container.highlightSettings.reload()
        container.ambienceSettings.reload()
        container.ankiSettings.reload()
        container.reviewSettings.reload()
        container.daySettings.reload()
        container.downloadSettings.reload()
    }

    fun dismiss() {
        _state.value = BackupState.Idle
    }

    private var lastWork: (suspend () -> BackupState)? = null

    private fun launchWork(work: suspend () -> BackupState) {
        if (_state.value == BackupState.Working) return
        lastWork = work
        _state.value = BackupState.Working
        viewModelScope.launch {
            _state.value = try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (_: BackupFormatException) {
                BackupState.NotABackup
            } catch (e: OutOfMemoryError) {
                logWarning("Honmani.backup", "Backup was too large to restore", e)
                BackupState.Failed()
            } catch (e: Exception) {
                logWarning("Honmani.backup", "Backup could not be read or restored", e)
                // IOException, SecurityException, or whatever the picked file's app throws.
                failedState(e)
            }
        }
    }

    /** Repeats the work that just failed (the failure dialog's "Try again"). */
    fun retry() {
        if (_state.value is BackupState.Failed) lastWork?.let { launchWork(it) }
    }

    companion object {
        /**
         * Restores the backup the old phone left with [restore]. The offer counts as answered only
         * once it is restored (declining answers it in the dialog): a failed or cancelled restore
         * leaves it, so the next try or start still offers it.
         */
        suspend fun restoreOffered(autoBackup: AutoBackup, restore: suspend (BackupFile) -> BackupState): BackupState {
            val state = restore(autoBackup.read())
            if (state is BackupState.Restored) autoBackup.answered()
            return state
        }

        /** The failure state for [error]: a full phone gets its own sentence. */
        fun failedState(error: Throwable): BackupState.Failed =
            BackupState.Failed(noSpace = FailureReason.ofStorage(error) == FailureReason.NO_SPACE)

        /**
         * Writes with [write] into [temporary] first and copies that into the stream [open] gives
         * only when it is complete: a write that fails half way (full storage) must not truncate
         * a backup the reader picked to overwrite. [open] truncates, so it is called last.
         */
        fun writeViaTemporaryFile(temporary: File, write: (OutputStream) -> Unit, open: () -> OutputStream) {
            try {
                temporary.parentFile?.mkdirs()
                temporary.outputStream().use(write)
                open().use { output -> temporary.inputStream().use { it.copyTo(output) } }
            } finally {
                temporary.delete()
            }
        }

        /** ttu's localStorage key for the font (see `ReaderSettings`). */
        private const val FONT_KEY = "fontFamilyGroupOne"

        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer { BackupViewModel(container) }
        }
    }
}

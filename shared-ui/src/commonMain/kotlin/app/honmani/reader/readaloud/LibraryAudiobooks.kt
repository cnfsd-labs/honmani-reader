package app.honmani.reader.readaloud

import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.audiobook_export_failed
import app.honmani.reader.sharedui.resources.audiobook_export_folder
import app.honmani.reader.sharedui.resources.audiobook_export_missing
import app.honmani.reader.sharedui.resources.audiobook_export_nothing
import app.honmani.reader.sharedui.resources.audiobook_export_saved
import app.honmani.reader.sharedui.resources.audiobook_export_saved_no_subtitles
import app.honmani.reader.sharedui.resources.audiobook_export_space
import kotlinx.coroutines.flow.Flow

/** What the library does with audiobooks, where the app has them (Android only so far). Books go by content hash. */
interface LibraryAudiobooks {
    /** Whether the book has an audiobook that can be exported. Reads files: call it off the main thread. */
    fun canExport(bookHash: String): Boolean

    /** Saves the audio and the subtitles, named after [title], into [folder] (a handle from the folder picker). */
    suspend fun export(bookHash: String, title: String, folder: String): AudiobookExportResult

    /** Whether the book should be offered as "Continue listening"; [changes] ticks when that may have changed. */
    fun continueListening(bookHash: String): Boolean

    val changes: Flow<Int>

    /** The next opening of the book starts its audiobook. */
    fun armAutoplay(bookHash: String)

    /** The book is removed: its pairing and a generated audiobook go too. */
    suspend fun forget(bookHash: String)
}

/** How an audiobook export ended. */
sealed interface AudiobookExportResult {
    /** The audio and the subtitles are in the folder; [audioName] is the name the audio file asked for. */
    data class Saved(val audioName: String) : AudiobookExportResult

    /** The audio is in the folder, but the book's subtitle copy is gone from this phone, so no subtitle file was written. */
    data class SavedWithoutSubtitles(val audioName: String) : AudiobookExportResult

    /** The book has no audiobook that is ready (none, or a generated one still in the making). */
    data object NothingToExport : AudiobookExportResult

    /** The audio file the reader paired is gone or can no longer be read. */
    data object AudioMissing : AudiobookExportResult

    /** The chosen folder cannot be written. */
    data object FolderUnusable : AudiobookExportResult

    data object OutOfSpace : AudiobookExportResult

    /** Anything else; what was written has been deleted. */
    data object Failed : AudiobookExportResult

    /** A readable sentence for a snackbar. */
    fun message(title: String): String = when (this) {
        is Saved -> textOf(Res.string.audiobook_export_saved, title)
        is SavedWithoutSubtitles -> textOf(Res.string.audiobook_export_saved_no_subtitles, title)
        NothingToExport -> textOf(Res.string.audiobook_export_nothing)
        AudioMissing -> textOf(Res.string.audiobook_export_missing)
        FolderUnusable -> textOf(Res.string.audiobook_export_folder)
        OutOfSpace -> textOf(Res.string.audiobook_export_space)
        Failed -> textOf(Res.string.audiobook_export_failed)
    }
}

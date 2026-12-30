package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.MutableState
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.manga.MangaRotation
import app.honmani.reader.ui.anki.AnkiProblemNotice
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A file selected by the user via a native file dialog or drag-and-drop. */
data class PickedPlatformFile(
    /** Its address: a document URI on Android, a path on the desktop. */
    val handle: String,
    /** Blank if unknown. */
    val name: String,
    val localFile: File?,
    val openStream: () -> InputStream?,
)

/** A folder selected by the user via SAF DocumentTree (Android) or a directory dialog (desktop). */
data class PickedPlatformFolder(
    val handle: String,
    val displayName: String,
)

/** Platform capabilities and native OS actions consumed by `:shared-ui`. */
interface PlatformActions {
    val isDesktop: Boolean
    val supportsAnkiDroid: Boolean
    val supportsAnkiConnect: Boolean
    val supportsMobileDataSetting: Boolean
    val supportsWidget: Boolean

    suspend fun pickBookFile(
        extensions: List<String> = listOf("epub", "txt", "pdf", "cbz"),
    ): PickedPlatformFile?

    /** As [pickBookFile], for several files; empty if cancelled. */
    suspend fun pickFiles(extensions: List<String>): List<PickedPlatformFile> = listOfNotNull(pickBookFile(extensions))

    /** Asks where to save a file called [suggestedName]; null if cancelled. Desktop only: Android has [rememberSavePicker]. */
    suspend fun pickSaveLocation(suggestedName: String): String? = null

    suspend fun pickFolder(title: String): PickedPlatformFolder?

    fun openDocumentTree(handle: String): DocumentTree?

    fun openExternalUrl(url: String)

    /** Opens a new message in the mail program; nothing is sent until the reader sends it there. */
    fun composeEmail(address: String, subject: String, body: String)

    fun copyToClipboard(text: String)

    /** The system itself tells that something was copied (Android 13 and later). */
    val confirmsCopies: Boolean get() = false

    /**
     * Hands [file] over: a save dialog on desktop, the share menu on Android. False if nothing was
     * written (cancelled or failed); the share menu does not tell, so opening it counts as true.
     */
    suspend fun shareOrSaveFile(file: File, mimeType: String, suggestedName: String): Boolean

    /**
     * Asks where to save a file called [suggestedName] and lets [write] fill it. False if the reader
     * cancelled; throws what [write] throws or an [IOException].
     */
    suspend fun saveFile(suggestedName: String, mimeType: String, write: suspend (OutputStream) -> Unit): Boolean

    fun isMihonInstalled(): Boolean

    fun openMihonApp(): Boolean

    /** Mihon with its search over all sources filled in with [query]; just opened if this version has no such search. */
    fun searchInMihon(query: String): Boolean = openMihonApp()

    /** Mihon with its page for restoring [backup]; the app that wrote [ownBackupName], if it is there. False if none takes it. */
    fun sendProgressToMihon(backup: File, ownBackupName: String): Boolean = false

    fun keepScreenOn(on: Boolean)

    /** The clock and the navigation bar around the app; while hidden, a swipe from the edge shows them for a moment. */
    fun showSystemBars(show: Boolean) = Unit

    /** How the screen may turn, until it is set to [MangaRotation.AUTO] again; a window on a desktop doesn't turn. */
    fun setRotation(rotation: MangaRotation) = Unit

    /** The volume buttons turn pages (true: the next one) while [onTurn] is set, instead of changing the volume. */
    fun setVolumePageTurn(onTurn: ((next: Boolean) -> Unit)?) = Unit

    /** The problem with the reader's own Anki note type that a dialog is telling about; null: none. */
    val ankiProblem: MutableState<AnkiProblemNotice?>

    /** Looks [text] up on its own, over what is on screen; with [preview] it is only a peek and leaves no trace in Words. */
    fun openInDictionary(text: String, preview: Boolean = false)

    /** The window is only being set up again (Android: a recreated activity), not left. */
    val isRecreating: Boolean get() = false

    /** The home-screen widget shows what changed; nothing without one. */
    fun refreshWidget() = Unit

    /** "Refresh the widget every hour" was switched on or off. */
    fun widgetRefreshChanged() = Unit

    /** Whether this device can remind of reviews. */
    val hasReviewReminder: Boolean get() = false

    /** The hour of the review reminder changed ([app.honmani.reader.data.settings.ReminderSettings]). */
    fun reviewReminderChanged() = Unit

    fun requestNotificationPermission(onResult: (Boolean) -> Unit)
}

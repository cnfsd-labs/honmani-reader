package app.honmani.reader.sharedui.platform

import app.honmani.reader.data.library.DocumentTree
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A file selected by the user via a native file dialog or drag-and-drop. */
data class PickedPlatformFile(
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

    suspend fun pickFolder(title: String): PickedPlatformFolder?

    fun openDocumentTree(handle: String): DocumentTree?

    fun openExternalUrl(url: String)

    fun copyToClipboard(text: String)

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

    fun keepScreenOn(on: Boolean)

    /** A short message over whatever is on screen. */
    fun showMessage(text: String)

    /** The home-screen widget shows what changed; nothing without one. */
    fun refreshWidget() = Unit

    fun requestNotificationPermission(onResult: (Boolean) -> Unit)
}

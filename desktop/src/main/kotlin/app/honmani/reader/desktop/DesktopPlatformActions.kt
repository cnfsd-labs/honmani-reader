package app.honmani.reader.desktop

import androidx.compose.runtime.mutableStateOf
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.app.DictionaryRequest
import app.honmani.reader.sharedui.platform.PickedPlatformFile
import app.honmani.reader.sharedui.platform.PickedPlatformFolder
import app.honmani.reader.sharedui.platform.PlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.email_no_app
import app.honmani.reader.ui.anki.AnkiProblemNotice
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.FilenameFilter
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import java.net.URLEncoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import javax.swing.JFileChooser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/**
 * Desktop implementation of [PlatformActions] using AWT/Swing native dialogs, [FileDocumentTree],
 * guarded `http`/`https` external browsing, and the system clipboard.
 */
class DesktopPlatformActions(
    private val parentFrameProvider: () -> Frame?,
    private val scope: CoroutineScope,
    /** Tells the reader something at the foot of the window. */
    private val onMessage: (String) -> Unit = {},
) : PlatformActions {
    override val isDesktop: Boolean = true
    override val supportsAnkiDroid: Boolean = false
    override val supportsAnkiConnect: Boolean = true
    override val supportsMobileDataSetting: Boolean = false
    override val supportsWidget: Boolean = false

    override suspend fun pickBookFile(extensions: List<String>): PickedPlatformFile? = pick(extensions, several = false).firstOrNull()

    override suspend fun pickFiles(extensions: List<String>): List<PickedPlatformFile> = pick(extensions, several = true)

    private suspend fun pick(extensions: List<String>, several: Boolean): List<PickedPlatformFile> {
        if (GraphicsEnvironment.isHeadless()) return emptyList()
        val normalizedExts = extensions.map { it.trim().trimStart('.').lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .toSet()

        val selected = withContext(Dispatchers.Main) {
            val dialog = FileDialog(parentFrameProvider(), "Open File", FileDialog.LOAD)
            if (normalizedExts.isNotEmpty()) {
                dialog.filenameFilter = FilenameFilter { _, name ->
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    ext in normalizedExts
                }
                if (NativeWin32Loader.isWindows) {
                    dialog.file = normalizedExts.joinToString(";") { "*.$it" }
                }
            }
            dialog.isMultipleMode = several
            dialog.isVisible = true
            dialog.files.toList()
        }
        return selected.filter { it.isFile }.map { file ->
            PickedPlatformFile(
                handle = file.absolutePath,
                name = file.name,
                localFile = file,
                openStream = { runCatching { file.inputStream() }.getOrNull() },
            )
        }
    }

    override suspend fun pickFolder(title: String): PickedPlatformFolder? {
        if (GraphicsEnvironment.isHeadless()) return null
        val chosen = withContext(Dispatchers.Main) {
            val chooser = JFileChooser().apply {
                dialogTitle = title.ifBlank { "Choose Folder" }
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
            }
            val result = chooser.showOpenDialog(parentFrameProvider())
            if (result == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
        } ?: return null

        if (!chosen.isDirectory) return null
        val canonical = runCatching { chosen.canonicalFile }.getOrDefault(chosen.absoluteFile)
        return PickedPlatformFolder(
            handle = canonical.absolutePath,
            displayName = canonical.name.ifBlank { canonical.absolutePath },
        )
    }

    override fun openDocumentTree(handle: String): DocumentTree? {
        if (handle.isBlank() || '\u0000' in handle) return null
        val dir = File(handle)
        return if (dir.isDirectory) FileDocumentTree(dir) else null
    }

    override fun composeEmail(address: String, subject: String, body: String) {
        val uri = mailtoUri(address, subject, body)
        scope.launch(Dispatchers.IO) {
            try {
                Desktop.getDesktop().mail(uri)
            } catch (t: Throwable) {
                HonmaniLog.w(TAG, "No mail program opened", t)
                onMessage(getString(Res.string.email_no_app, address))
            }
        }
    }

    override fun openExternalUrl(url: String) {
        val uri = parseAllowedExternalUri(url) ?: return
        scope.launch(Dispatchers.IO) {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(uri)
                } else if (NativeWin32Loader.isWindows) {
                    ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", uri.toString()).start()
                }
            } catch (t: Throwable) {
                HonmaniLog.w(TAG, "Failed opening external URL", t)
            }
        }
    }

    override fun copyToClipboard(text: String) {
        if (GraphicsEnvironment.isHeadless()) return
        runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        }.onFailure { t ->
            HonmaniLog.w(TAG, "Failed copying text to clipboard", t)
        }
    }

    override suspend fun shareOrSaveFile(file: File, mimeType: String, suggestedName: String): Boolean {
        if (!file.isFile) return false
        return try {
            saveFile(suggestedName.ifBlank { file.name }, mimeType) { out -> file.inputStream().use { it.copyTo(out) } }
        } catch (e: IOException) {
            HonmaniLog.w(TAG, "Failed saving exported file", e)
            false
        }
    }

    override suspend fun pickSaveLocation(suggestedName: String): String? {
        if (GraphicsEnvironment.isHeadless()) return null
        return withContext(Dispatchers.Main) {
            val dialog = FileDialog(parentFrameProvider(), "Save File", FileDialog.SAVE).apply { file = suggestedName }
            dialog.isVisible = true
            val dir = dialog.directory
            val name = dialog.file
            if (dir == null || name == null) null else File(dir, name).absolutePath
        }
    }

    override suspend fun saveFile(suggestedName: String, mimeType: String, write: suspend (OutputStream) -> Unit): Boolean {
        val destination = File(pickSaveLocation(suggestedName) ?: return false)
        withContext(Dispatchers.IO) {
            // Written beside it first: a failed export must not leave half a file or lose the old one.
            val partial = File(destination.path + ".part")
            try {
                partial.outputStream().use { write(it) }
                Files.move(partial.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                partial.delete()
            }
        }
        return true
    }

    override fun isMihonInstalled(): Boolean = false

    override fun openMihonApp(): Boolean = false

    override fun keepScreenOn(on: Boolean) {
        // Desktop screens follow OS power preferences.
    }

    override val ankiProblem = mutableStateOf<AnkiProblemNotice?>(null)

    /** A word to look up over what is on screen; the window shows it and clears this when done. */
    val dictionaryRequest = mutableStateOf<DictionaryRequest?>(null)

    override fun openInDictionary(text: String, preview: Boolean) {
        dictionaryRequest.value = DictionaryRequest(text, preview)
    }

    override fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        onResult(true)
    }

    companion object {
        private const val TAG = "Honmani.actions"

        /** A `mailto:` address with everything in it encoded, so no text can add a field of its own. */
        fun mailtoUri(address: String, subject: String, body: String): URI {
            fun encoded(text: String) = URLEncoder.encode(text, Charsets.UTF_8).replace("+", "%20")
            return URI("mailto:$address?subject=${encoded(subject)}&body=${encoded(body.replace("\n", "\r\n"))}")
        }

        /** Allows only `http://` and `https://` URLs with a non-empty host. */
        fun parseAllowedExternalUri(url: String): URI? {
            if (url.isBlank() || '\u0000' in url) return null
            val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") return null
            if (uri.host.isNullOrBlank()) return null
            return uri
        }
    }
}

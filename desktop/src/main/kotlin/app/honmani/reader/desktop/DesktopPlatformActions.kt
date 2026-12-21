package app.honmani.reader.desktop

import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.PickedPlatformFile
import app.honmani.reader.sharedui.platform.PickedPlatformFolder
import app.honmani.reader.sharedui.platform.PlatformActions
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.FilenameFilter
import java.net.URI
import java.util.Locale
import javax.swing.JFileChooser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Desktop implementation of [PlatformActions] using AWT/Swing native dialogs, [FileDocumentTree],
 * guarded `http`/`https` external browsing, and the system clipboard.
 */
class DesktopPlatformActions(
    private val parentFrameProvider: () -> Frame?,
    private val uiSounds: DesktopUiSounds,
    private val scope: CoroutineScope,
) : PlatformActions {
    override val isDesktop: Boolean = true
    override val supportsAnkiDroid: Boolean = false
    override val supportsAnkiConnect: Boolean = true
    override val supportsMobileDataSetting: Boolean = false
    override val supportsWidget: Boolean = false

    override suspend fun pickBookFile(extensions: List<String>): PickedPlatformFile? {
        if (GraphicsEnvironment.isHeadless()) return null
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
            dialog.isVisible = true
            val dir = dialog.directory
            val file = dialog.file
            if (dir != null && file != null) File(dir, file) else null
        } ?: return null

        if (!selected.isFile) return null
        return PickedPlatformFile(
            name = selected.name,
            localFile = selected,
            openStream = { runCatching { selected.inputStream() }.getOrNull() },
        )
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
        if (!file.isFile || GraphicsEnvironment.isHeadless()) return false
        val destination = withContext(Dispatchers.Main) {
            val dialog = FileDialog(parentFrameProvider(), "Save File", FileDialog.SAVE).apply {
                this.file = suggestedName.ifBlank { file.name }
            }
            dialog.isVisible = true
            val dir = dialog.directory
            val name = dialog.file
            if (dir == null || name == null) null else File(dir, name)
        } ?: return false
        return withContext(Dispatchers.IO) {
            runCatching {
                file.copyTo(destination, overwrite = true)
            }.onFailure { t ->
                HonmaniLog.w(TAG, "Failed saving exported file", t)
            }.isSuccess
        }
    }

    override fun isMihonInstalled(): Boolean = false

    override fun openMihonApp(): Boolean = false

    override fun keepScreenOn(on: Boolean) {
        // Desktop screens follow OS power preferences.
    }

    override fun hapticTick(confirm: Boolean) {
        // No haptic actuator on desktop.
    }

    override fun playUiSound(kind: String) {
        uiSounds.play(kind)
    }

    override fun requestNotificationPermission(onResult: (Boolean) -> Unit) {
        onResult(true)
    }

    companion object {
        private const val TAG = "Honmani.actions"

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

package app.honmani.reader.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.awtTransferable
import app.honmani.reader.platform.HonmaniLog
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import java.util.Locale

/** Books and manga dragged from the Explorer onto the window; other files are left out. */
@OptIn(ExperimentalComposeUiApi::class)
class FileDropTarget(private val onFiles: (List<File>) -> Unit) : DragAndDropTarget {
    override fun onDrop(event: DragAndDropEvent): Boolean {
        val files = runCatching { readable(event.awtTransferable) }
            .onFailure { HonmaniLog.w("Honmani.dnd", "Failed processing dropped files", it) }
            .getOrDefault(emptyList())
        if (files.isNotEmpty()) onFiles(files)
        return files.isNotEmpty()
    }

    companion object {
        private val EXTENSIONS = setOf("epub", "txt", "pdf", "cbz")

        fun accepts(event: DragAndDropEvent): Boolean = event.awtTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)

        fun readable(dropped: Transferable): List<File> =
            (dropped.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>).orEmpty()
                .filterIsInstance<File>()
                .filter { it.isFile && it.extension.lowercase(Locale.ROOT) in EXTENSIONS }
    }
}

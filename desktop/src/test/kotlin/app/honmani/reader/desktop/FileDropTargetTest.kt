package app.honmani.reader.desktop

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileDropTargetTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun onlyFilesHonmaniReadsAreTaken() {
        val book = folder.newFile("book.EPUB")
        val text = folder.newFile("text.txt")
        val files = listOf(book, folder.newFile("picture.png"), folder.newFolder("folder.epub"), text, File(folder.root, "gone.pdf"))

        assertEquals(listOf(book, text), FileDropTarget.readable(FileList(files)))
    }
}

internal class FileList(private val files: List<File>) : Transferable {
    override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
    override fun getTransferData(flavor: DataFlavor): Any = files
}

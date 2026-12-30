package app.honmani.reader.data.manga

import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.FileDocumentTree
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaChapterFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var series: File
    private lateinit var store: MangaLibraryStore
    private lateinit var files: MangaChapterFiles
    private val id = MangaSeriesId.of("Yotsuba")
    private var wrap: (DocumentTree) -> DocumentTree = { it }

    /** A folder of the reader's: chapters 1 and 2 as archives, 3 and 4 as folders of pictures, 4 with something else in it. */
    @Before
    fun setUp() {
        val root = temp.newFolder("manga")
        series = File(root, "Source/Yotsuba").apply { mkdirs() }
        file("Chapter 1.cbz", 100)
        file("Chapter 2.cbz", 200)
        file("cover.jpg", 7)
        for (page in 1..3) file("Chapter 3/00$page.jpg", 10)
        file("Chapter 3/.nomedia", 0)
        for (page in 1..2) file("Chapter 4/00$page.jpg", 10)
        file("Chapter 4/cover.jpg", 5)
        file("Chapter 4/my notes.txt", 5)

        store = MangaLibraryStore(temp.newFolder("data"))
        files = MangaChapterFiles(store) { handle -> wrap(FileDocumentTree(File(handle))) }
        val folder = store.addWatchedFolder(root.absolutePath, "manga")
        val scan = runBlocking { MihonLibraryScanner.scan(FileDocumentTree(root), folder.id) }
        store.applyScan(scan)
        assertEquals(4, onDevice().size)
    }

    private fun file(name: String, bytes: Int) = File(series, name).apply { parentFile.mkdirs() }.writeBytes(ByteArray(bytes))
    private fun onDevice() = store.chaptersOf(id).filter { it.isDownloaded }.map { it.canonicalChapterKey }

    @Test
    fun theFilesOfChosenChaptersGo_andWhatWasReadStays() {
        store.markChapters(id, listOf("ch:1"), MangaReadStatus.COMPLETED)
        assertEquals(130L, files.size(id, listOf("ch:1", "ch:3")))
        assertEquals(0, files.delete(id, listOf("ch:1", "ch:3")))

        assertFalse(File(series, "Chapter 1.cbz").exists())
        assertFalse("an emptied folder goes too", File(series, "Chapter 3").exists())
        assertTrue(File(series, "Chapter 2.cbz").exists())
        assertTrue(File(series, "cover.jpg").exists())
        assertEquals(listOf("ch:2", "ch:4"), onDevice())
        assertEquals(MangaReadStatus.COMPLETED, store.chapterOf(id, "ch:1")!!.status)
    }

    @Test
    fun whatElseLiesInAChaptersFolder_stays() {
        assertEquals(20L, files.size(id, listOf("ch:4")))
        assertEquals(0, files.delete(id, listOf("ch:4")))
        assertEquals(listOf("cover.jpg", "my notes.txt"), File(series, "Chapter 4").list()!!.sorted())
        assertFalse("ch:4" in onDevice())
    }

    @Test
    fun aChapterThatCannotBeDeleted_staysOnTheShelf() {
        wrap = { tree -> object : DocumentTree by tree { override fun delete(handle: String) = "Chapter 1" !in handle && tree.delete(handle) } }
        assertEquals(1, files.delete(id, listOf("ch:1", "ch:2")))
        assertEquals(listOf("ch:1", "ch:3", "ch:4"), onDevice())
    }

    @Test
    fun aFolderOnTheComputerIsOnlyDeletedEmpty() {
        val tree = FileDocumentTree(series.parentFile.parentFile)
        assertFalse(tree.delete(File(series, "Chapter 3").absolutePath))
        assertFalse(tree.delete(File(temp.root, "data").absolutePath))
        assertTrue(File(series, "Chapter 3/001.jpg").exists())
    }
}

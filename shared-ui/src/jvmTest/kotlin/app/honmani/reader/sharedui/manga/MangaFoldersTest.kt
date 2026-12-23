package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.TachibkSync
import app.honmani.reader.platform.FileKeyValueStore
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaFoldersTest {
    @get:Rule
    val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun stop() = scope.cancel()

    private val data by lazy { temp.newFolder("data") }
    private val store by lazy { MangaLibraryStore(data) }
    private val folders by lazy {
        MangaFolders(
            scope, store, TachibkSync(store, FileKeyValueStore(File(data, "device.json"))), openTree = { FileDocumentTree(File(it)) },
        )
    }

    private fun chapter(path: File) {
        path.parentFile!!.mkdirs()
        ZipOutputStream(path.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("001.jpg"))
            zip.write(byteArrayOf(1, 2, 3))
        }
    }

    private suspend fun resultOf(start: () -> Unit): MangaScanResult = coroutineScope {
        val result = async(start = CoroutineStart.UNDISPATCHED) { folders.results.first() }
        start()
        withTimeout(10_000) { result.await() }
    }

    @Test
    fun choosingMihonsOwnFolderTakesThePlaceOfItsDownloads() {
        val mihon = temp.newFolder("Mihon")
        chapter(File(mihon, "downloads/Source (JA)/Yotsuba/Ch. 1.cbz"))
        runBlocking {
            assertEquals(1, resultOf { folders.add(File(mihon, "downloads").path, "downloads") }.series)
            val before = store.state.value.chapters.single()
            store.recordProgress(before.seriesId, before.canonicalChapterKey, pageIndex = 0, pageCount = 1, completed = true)

            assertEquals(1, resultOf { folders.add(mihon.path, "Mihon") }.series)
        }
        val after = store.state.value
        assertEquals(listOf(mihon.path), after.watchedFolders.map { it.treeHandle })
        assertEquals(MangaReadStatus.COMPLETED, after.chapters.single().status)
        assertTrue(after.chapters.single().isDownloaded)
    }

    /** With a folder "downloads" in it, only that one is looked through: the manga beside it are not found. */
    @Test
    fun aFolderStaysIfTheOneAroundItDoesNotFindItsManga() {
        val home = temp.newFolder("home")
        File(home, "Downloads").mkdirs()
        chapter(File(home, "Manga/Yotsuba/Ch. 1.cbz"))
        runBlocking {
            assertEquals(1, resultOf { folders.add(File(home, "Manga").path, "Manga") }.series)
            assertEquals(0, resultOf { folders.add(home.path, "home") }.series)
            resultOf { folders.scan() }
        }
        assertEquals(2, store.state.value.watchedFolders.size)
        assertTrue(store.state.value.chapters.single().isDownloaded)
    }
}

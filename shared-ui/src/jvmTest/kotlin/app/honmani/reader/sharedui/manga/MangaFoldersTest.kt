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

    @Test
    fun choosingMihonsOwnFolderTakesThePlaceOfItsDownloads() {
        val mihon = temp.newFolder("Mihon")
        val chapter = File(mihon, "downloads/Source (JA)/Yotsuba/Ch. 1.cbz").apply { parentFile!!.mkdirs() }
        ZipOutputStream(chapter.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("001.jpg"))
            zip.write(byteArrayOf(1, 2, 3))
        }
        val data = temp.newFolder("data")
        val store = MangaLibraryStore(data)
        val folders = MangaFolders(
            scope, store, TachibkSync(store, FileKeyValueStore(File(data, "device.json"))), openTree = { FileDocumentTree(File(it)) },
        )
        runBlocking {
            suspend fun add(folder: File) {
                val result = async(start = CoroutineStart.UNDISPATCHED) { folders.results.first() }
                folders.add(folder.path, folder.name)
                assertEquals(1, withTimeout(10_000) { result.await() }.series)
            }
            add(File(mihon, "downloads"))
            val before = store.state.value.chapters.single()
            store.recordProgress(before.seriesId, before.canonicalChapterKey, pageIndex = 0, pageCount = 1, completed = true)

            add(mihon)
        }
        val after = store.state.value
        assertEquals(listOf(mihon.path), after.watchedFolders.map { it.treeHandle })
        assertEquals(MangaReadStatus.COMPLETED, after.chapters.single().status)
        assertTrue(after.chapters.single().isDownloaded)
    }
}

package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.data.manga.ArchiveFacts
import app.honmani.reader.data.manga.ComicInfo
import app.honmani.reader.data.manga.MangaLibraryScanResult
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaScanMemory
import app.honmani.reader.data.manga.ScannedMangaSeries
import app.honmani.reader.data.manga.TachibkSync
import app.honmani.reader.platform.FileKeyValueStore
import java.io.File
import java.util.zip.GZIPOutputStream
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
import org.junit.Assert.assertNull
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

    /** A Mihon backup in which the first [read] of two chapters of Yotsuba are read. */
    private fun backup(file: File, read: Int, modified: Long) {
        fun field(tag: Int, bytes: ByteArray) = (if (tag > 15) byteArrayOf(((tag shl 3 and 0x7F) or 0x82).toByte(), (tag shr 4).toByte()) else byteArrayOf((tag shl 3 or 2).toByte())) + bytes.size.toByte() + bytes
        fun chapter(number: Int) = field(1, "/$number".toByteArray()) + field(2, "Ch. $number".toByteArray()) + byteArrayOf(0x20, if (number <= read) 1 else 0)
        val manga = byteArrayOf(0x08, 42) + field(2, "/y".toByteArray()) + field(3, "Yotsuba".toByteArray()) + field(16, chapter(1)) + field(16, chapter(2))
        file.parentFile!!.mkdirs()
        GZIPOutputStream(file.outputStream()).use { it.write(field(1, manga)) }
        file.setLastModified(modified)
    }

    @Test
    fun aNewFolderBringsWhatWasReadInMihon_laterBackupsAsk() {
        val mihon = temp.newFolder("Mihon")
        chapter(File(mihon, "downloads/Source (JA)/Yotsuba/Ch. 1.cbz"))
        chapter(File(mihon, "downloads/Source (JA)/Yotsuba/Ch. 2.cbz"))
        backup(File(mihon, "autobackup/app.mihon_1.tachibk"), read = 1, modified = 1_700_000_000_000)
        runBlocking {
            assertEquals(1, resultOf { folders.add(mihon.path, "Mihon") }.fromMihon)
            assertEquals(1, store.state.value.chapters.count { it.status == MangaReadStatus.COMPLETED })
            assertNull(folders.ahead.value)

            backup(File(mihon, "autobackup/app.mihon_2.tachibk"), read = 2, modified = 1_700_000_100_000)
            assertEquals(0, resultOf { folders.scan() }.fromMihon)
        }
        assertEquals(1, folders.ahead.value?.diff?.readCount)
        assertEquals(1, store.state.value.chapters.count { it.status == MangaReadStatus.COMPLETED })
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

    @Test
    fun aCoverIsMadeAgainOnlyWhenItsFileChanged() {
        val memoryFile = File(temp.root, "scan.json")
        val cover = File(temp.root, "cover-out.jpg")
        var made = 0
        fun coverOnce(memory: MangaScanMemory, stamp: String?) = memory.coverOnce(
            ScannedMangaSeries("s", "Series", sourceName = null, folderId = "f", coverStamp = stamp, chapters = emptyList()), cover,
        ) {
            made++
            cover.writeText("x")
            cover.absolutePath
        }

        val memory = MangaScanMemory(memoryFile)
        assertEquals(cover.absolutePath, coverOnce(memory, "a"))
        assertEquals(cover.absolutePath, coverOnce(memory, "a"))
        assertEquals(1, made)
        val archives = mapOf("Series/1.cbz" to ArchiveFacts(3, 4, 5, ComicInfo(title = "One")))
        memory.remember(MangaLibraryScanResult("wf", emptyList(), emptyList(), archives = archives), setOf("wf"))

        // The next app start reads it back.
        val later = MangaScanMemory(memoryFile)
        assertEquals(archives, later.archivesOf("wf"))
        coverOnce(later, "a")
        assertEquals(1, made)
        coverOnce(later, "b")
        assertEquals(2, made)
        cover.delete()
        coverOnce(later, "b")
        assertEquals(3, made)
        // A folder that doesn't say when the cover changed: made every time, as nothing else would notice.
        coverOnce(later, null)
        coverOnce(later, null)
        assertEquals(5, made)

        // A damaged file only means a slow scan.
        memoryFile.writeText("{")
        assertEquals(emptyMap<String, ArchiveFacts>(), MangaScanMemory(memoryFile).archivesOf("wf"))
    }
}

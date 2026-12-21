package app.honmani.reader.data.manga

import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.ocr.RgbImage
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MihonLibraryScannerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun tinyPngBytes(): ByteArray =
        PlatformImages.encodePng(RgbImage(4, 4, IntArray(16) { 0xABCDEF }))

    private fun writeCbz(target: File, entries: Map<String, ByteArray>) {
        target.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(target)).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
    }

    @Test
    fun scansMihonSourceSeriesChapterLayoutWithCbzLooseFoldersCoverMokuroAndTachibk() = runTest {
        val mihonRoot = tempFolder.newFolder("Mihon")
        val downloads = File(mihonRoot, "downloads").apply { mkdirs() }
        val seriesDir = File(downloads, "MangaDex/Yotsuba").apply { mkdirs() }
        val png = tinyPngBytes()

        // Series cover
        File(seriesDir, "cover.jpg").writeBytes(png)

        // Chapter 1: CBZ archive with ComicInfo.xml, natural-sorted pages, and __MACOSX junk
        val cbz = File(seriesDir, "Ch. 1.cbz")
        writeCbz(
            cbz,
            mapOf(
                "page_10.png" to png,
                "page_2.png" to png,
                "page_1.png" to png,
                "__MACOSX/._page_1.png" to png,
                ".DS_Store" to byteArrayOf(1, 2, 3),
                "ComicInfo.xml" to """<ComicInfo><Series>Yotsuba</Series><Title>Moving</Title><Number>1</Number></ComicInfo>""".toByteArray(),
            ),
        )
        // Sibling .mokuro sidecar
        File(seriesDir, "Ch. 1.mokuro").writeText("""{"version":"0.2.0","pages":[]}""")

        // Chapter 2: loose image folder
        val looseDir = File(seriesDir, "Ch. 2.5").apply { mkdirs() }
        File(looseDir, "10.png").writeBytes(png)
        File(looseDir, "2.png").writeBytes(png)
        File(looseDir, ".hidden.png").writeBytes(png)

        // Autobackup .tachibk
        val autobackup = File(mihonRoot, "autobackup").apply { mkdirs() }
        val backupFile = File(autobackup, "mihon_2026-12-21.tachibk").apply { writeBytes(byteArrayOf(0)) }

        // Scan Mihon/downloads directly (tests 3-level layout + sibling ../autobackup detection).
        val tree = FileDocumentTree(downloads)
        val result = MihonLibraryScanner.scan(tree, watchedFolderId = "wf-mihon")

        assertEquals(1, result.series.size)
        val series = result.series.single()
        assertEquals("Yotsuba", series.title)
        assertEquals("MangaDex", series.sourceName)
        assertNotNull(series.coverHandle)
        assertEquals(2, series.chapters.size)

        val ch1 = series.chapters[0]
        assertEquals("ch:1", ch1.canonicalChapterKey)
        assertEquals("Moving", ch1.title)
        assertTrue(ch1.isArchive)
        assertEquals(3, ch1.pageCount)
        assertNotNull(ch1.mokuroHandle)

        val ch2 = series.chapters[1]
        assertEquals("ch:2.5", ch2.canonicalChapterKey)
        assertEquals(false, ch2.isArchive)
        assertEquals(2, ch2.pageCount)
        assertNull(ch2.mokuroHandle)

        // Verify natural numeric page sorting in both CBZ and loose folder.
        MangaArchive.openTreeArchive(tree, ch1.entryId).use { src ->
            assertEquals(listOf("page_1.png", "page_2.png", "page_10.png"), src.pages.map { it.name })
            val decoded = src.decodePage(0)
            assertNotNull(decoded)
            assertEquals(4, decoded!!.width)
        }
        MangaArchive.openLooseFolder(tree, ch2.entryId).use { src ->
            assertEquals(listOf("2.png", "10.png"), src.pages.map { it.name })
        }

        // Verify sibling autobackup/.tachibk was discovered.
        assertEquals(1, result.tachibkFiles.size)
        assertEquals(backupFile.name, result.tachibkFiles.single().name)
    }

    @Test
    fun scansGenericTwoLevelSeriesChapterLayout() = runTest {
        val localManga = tempFolder.newFolder("Manga")
        val seriesDir = File(localManga, "Frieren").apply { mkdirs() }
        val png = tinyPngBytes()

        writeCbz(File(seriesDir, "Ch. 10.cbz"), mapOf("01.png" to png))
        writeCbz(File(seriesDir, "Ch. 2.cbz"), mapOf("01.png" to png, "02.png" to png))

        val result = MihonLibraryScanner.scan(FileDocumentTree(localManga), watchedFolderId = "wf-local")
        assertEquals(1, result.series.size)
        val series = result.series.single()
        assertEquals("Frieren", series.title)
        assertNull(series.sourceName)
        assertEquals(listOf("ch:2", "ch:10"), series.chapters.map { it.canonicalChapterKey })
    }

    @Test
    fun importStandaloneCbzCopiesIntoMangaImportsWithoutOverwritingExisting() {
        val destDir = tempFolder.newFolder("app-data")
        val png = tinyPngBytes()
        val src = tempFolder.newFile("sample.cbz")
        writeCbz(src, mapOf("1.png" to png))

        val first = src.inputStream().use { MangaArchive.importStandaloneCbz(it, "Vol 1.cbz", destDir) }
        val second = src.inputStream().use { MangaArchive.importStandaloneCbz(it, "Vol 1.cbz", destDir) }

        assertEquals("manga-imports", first.parentFile.name)
        assertEquals("Vol 1.cbz", first.name)
        assertEquals("Vol 1 (2).cbz", second.name)
        assertTrue(first.isFile && second.isFile)
    }
}

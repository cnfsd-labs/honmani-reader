package app.honmani.reader.data.manga

import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.ocr.RgbImage
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.common.PDRectangle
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
    fun chapterNumbersThatStartAgainInEachVolumeAreAllKept() = runTest {
        val root = tempFolder.newFolder("Restarting")
        for (name in listOf("Vol.1 Ch.1", "Vol.1 Ch.2", "Vol.2 Ch.1", "Vol.2 Ch.2", "Vol.2 Ch.3")) {
            writeCbz(File(root, "Series/$name.cbz"), mapOf("1.png" to tinyPngBytes()))
        }
        val chapters = MihonLibraryScanner.scan(FileDocumentTree(root), "wf").series.single().chapters
        assertEquals(listOf("Vol.1 Ch.1", "Vol.1 Ch.2", "Vol.2 Ch.1", "Vol.2 Ch.2", "Vol.2 Ch.3"), chapters.map { it.title })
        assertEquals(listOf("ch:1", "ch:2", "name:vol.2 ch.1", "name:vol.2 ch.2", "name:vol.2 ch.3"), chapters.map { it.canonicalChapterKey })
        assertEquals("AniList counts them", listOf("1", "1", "2", "2", "2"), chapters.map { it.volume })
    }

    @Test
    fun aLaterVolumesChaptersStayTheSameOnceTheFirstVolumeIsGone() = runTest {
        val root = tempFolder.newFolder("Gone")
        val store = MangaLibraryStore(tempFolder.newFolder("gone-data"))
        val folder = store.addWatchedFolder(root.path, "Gone")
        for (name in listOf("Vol.1 Ch.1", "Vol.2 Ch.1")) writeCbz(File(root, "Series/$name.cbz"), mapOf("1.png" to tinyPngBytes()))
        store.applyScan(MihonLibraryScanner.scan(FileDocumentTree(root), folder.id))
        File(root, "Series/Vol.1 Ch.1.cbz").delete()
        store.applyScan(MihonLibraryScanner.scan(FileDocumentTree(root), folder.id))
        val id = MangaSeriesId.of("Series")
        assertEquals(true, store.chapterOf(id, "name:vol.2 ch.1")?.isDownloaded)
        assertEquals(false, store.chapterOf(id, "ch:1")?.isDownloaded ?: false)
    }

    /** Counts what a scan asks the folder for; both are slow on Android. */
    private class CountingTree(private val tree: DocumentTree) : DocumentTree by tree {
        val opened = ArrayList<String>()
        val listed = ArrayList<String>()

        override fun children(folderId: String) = tree.children(folderId).also { listed += folderId }

        override fun open(id: String) = tree.open(id).also { opened += id }

        override fun openChannel(id: String) = tree.openChannel(id).also { opened += id }

        // A handle that is a path would be opened directly, past this class.
        override fun handleOf(id: String) = "content://test/$id"
    }

    @Test
    fun theAuthorAndTheDescriptionComeFromTheFirstChapterThatTellsThem() = runTest {
        val root = tempFolder.newFolder("About")
        val info = "<ComicInfo><Number>2</Number><Writer>佐藤秀峰</Writer><Summary> 研修医の話。 </Summary></ComicInfo>".toByteArray()
        writeCbz(File(root, "Series/a 1.cbz"), mapOf("1.png" to tinyPngBytes()))
        writeCbz(File(root, "Series/a 2.cbz"), mapOf("1.png" to tinyPngBytes(), "ComicInfo.xml" to info))
        val series = MihonLibraryScanner.scan(FileDocumentTree(root), "wf").series.single()
        assertEquals("佐藤秀峰" to "研修医の話。", series.author to series.description)
    }

    @Test
    fun aSecondScanOpensOnlyNewAndChangedArchives() = runTest {
        val root = tempFolder.newFolder("Again")
        val info = "<ComicInfo><Title>First</Title><Number>1</Number></ComicInfo>".toByteArray()
        writeCbz(File(root, "Series/a 1.cbz"), mapOf("1.png" to tinyPngBytes(), "2.png" to tinyPngBytes(), "ComicInfo.xml" to info))
        writeCbz(File(root, "Series/a 2.cbz"), mapOf("1.png" to tinyPngBytes()))
        val first = MihonLibraryScanner.scan(CountingTree(FileDocumentTree(root)), "wf")
        assertEquals(setOf("Series/a 1.cbz", "Series/a 2.cbz"), first.archives.keys)

        val unchanged = CountingTree(FileDocumentTree(root))
        assertEquals(first, MihonLibraryScanner.scan(unchanged, "wf", known = first.archives))
        assertEquals(emptyList<String>(), unchanged.opened)

        writeCbz(File(root, "Series/a 2.cbz"), mapOf("1.png" to tinyPngBytes(), "2.png" to tinyPngBytes(), "3.png" to tinyPngBytes()))
        writeCbz(File(root, "Series/a 3.cbz"), mapOf("1.png" to tinyPngBytes()))
        val changed = CountingTree(FileDocumentTree(root))
        val second = MihonLibraryScanner.scan(changed, "wf", known = first.archives)
        assertEquals(setOf("Series/a 2.cbz", "Series/a 3.cbz"), changed.opened.toSet())
        assertEquals(listOf("First" to 2, "a 2" to 3, "a 3" to 1), second.series.single().chapters.map { it.title to it.pageCount })
    }

    @Test
    fun aScanListsEachFolderOnce() = runTest {
        val root = tempFolder.newFolder("Listed")
        for (chapter in 1..3) {
            File(root, "Source/Series/Chapter $chapter").mkdirs()
            File(root, "Source/Series/Chapter $chapter/1.png").writeBytes(tinyPngBytes())
        }
        val tree = CountingTree(FileDocumentTree(root))
        assertEquals(3, MihonLibraryScanner.scan(tree, "wf").series.single().chapters.size)
        assertEquals(tree.listed.distinct(), tree.listed)
    }

    @Test
    fun oneChapterFromTwoTranslatorsKeepsOneKey() = runTest {
        val root = tempFolder.newFolder("Twice")
        for (name in listOf("Team A_Chapter 1", "Team B_Chapter 1")) {
            writeCbz(File(root, "Series/$name.cbz"), mapOf("1.png" to tinyPngBytes()))
        }
        val chapters = MihonLibraryScanner.scan(FileDocumentTree(root), "wf").series.single().chapters
        assertEquals(setOf("ch:1"), chapters.map { it.canonicalChapterKey }.toSet())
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

    private fun writePdf(file: File, pages: Int) {
        file.parentFile.mkdirs()
        PDDocument().use { pdf ->
            repeat(pages) { pdf.addPage(PDPage(PDRectangle(300f, 450f))) }
            pdf.save(file)
        }
    }

    @Test
    fun pdfsAreVolumesOfTheirFolder_andReadPageByPage() = runTest {
        val root = tempFolder.newFolder("Pdfs")
        writePdf(File(root, "Series/Vol 1.pdf"), pages = 3)
        writeCbz(File(root, "Series/Vol 2.cbz"), mapOf("1.png" to tinyPngBytes()))
        writePdf(File(root, "invoice.pdf"), pages = 1)
        val tree = FileDocumentTree(root)
        val series = MihonLibraryScanner.scan(tree, "wf").series.single()
        assertEquals("a paper beside the folders is no manga", listOf(3, 1), series.chapters.map { it.pageCount })
        MangaArchive.openTreeArchive(tree, series.chapters.first().entryId).use { volume ->
            assertEquals(3, volume.pageCount)
            val page = volume.decodePage(1)!!
            assertEquals("as sharp as a scan", 2_000, page.height)
            assertEquals(1_000, volume.decodePage(1, 1_000)!!.height)
            assertEquals(0xFF.toByte(), volume.readPageBytes(2)!!.first())
            assertNull(volume.readPageBytes(3))
        }
    }

    @Test
    fun aPdfStaysAPdfWhenItIsImported() {
        val source = File(tempFolder.newFolder("From"), "Vol 1.pdf").also { writePdf(it, pages = 2) }
        val file = source.inputStream().use { MangaArchive.importStandaloneCbz(it, "Vol 1.pdf", tempFolder.newFolder("To")) }
        assertEquals("Vol 1.pdf", file.name)
        MangaArchive.openArchive(file).use { assertEquals(2, it.pageCount) }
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

    @Test
    fun volumesAreNotTakenForTheChapterInTheirTitleOrTheirYear() {
        fun key(name: String) = MangaChapterKeys.canonicalKey(name, MangaChapterKeys.parseChapterNumber(name))
        assertEquals("name:mob psycho 100 vol. 01", key("Mob Psycho 100 Vol. 01.cbz"))
        assertEquals("name:mob psycho 100 vol. 02 (2019)", key("Mob Psycho 100 Vol. 02 (2019).cbz"))
        assertEquals("ch:12", key("Vol. 3 Ch. 12"))
        assertEquals("ch:12", key("Vol. 3 - 12"))
        assertEquals("ch:5", key("High-Tech 9 #5"))
        assertEquals("ch:7.5", key("Scans_Ch.7.5"))
        assertEquals("ch:14", key("第2巻 第14話"))
    }

    @Test
    fun aWatchedFolderThatIsItselfOneSeriesOfImageFoldersIsFound() = runTest {
        val series = tempFolder.newFolder("よつばと！")
        for (chapter in listOf("Ch. 1", "Ch. 2")) {
            File(series, chapter).mkdirs()
            File(series, "$chapter/01.png").writeBytes(tinyPngBytes())
        }
        val found = MihonLibraryScanner.scan(FileDocumentTree(series), "wf").series.single()
        assertEquals("よつばと！", found.title)
        assertEquals(listOf("ch:1", "ch:2"), found.chapters.map { it.canonicalChapterKey })
        assertEquals(
            "よつばと！",
            MihonLibraryScanner.folderNameOf("content://x/tree/primary%3AManga/document/primary%3AManga%2F%E3%82%88%E3%81%A4%E3%81%B0%E3%81%A8%EF%BC%81"),
        )
    }

    @Test
    fun aFolderThatCannotBeListedMakesTheScanIncomplete() = runTest {
        val root = tempFolder.newFolder("downloads")
        writeCbz(File(root, "Source/One/Ch. 1.cbz"), mapOf("1.png" to tinyPngBytes()))
        writeCbz(File(root, "Source/Two/Ch. 1.cbz"), mapOf("1.png" to tinyPngBytes()))
        val files = FileDocumentTree(root)
        val tree = object : DocumentTree by files {
            override fun children(folderId: String) = if (folderId == "Source/Two") null else files.children(folderId)
        }
        val result = MihonLibraryScanner.scan(tree, "wf")
        assertEquals(listOf("One"), result.series.map { it.title })
        assertEquals(1, result.unreadableFolders)

        assertEquals(1, MihonLibraryScanner.scan(FileDocumentTree(File(root, "unplugged")), "wf").unreadableFolders)
    }
}

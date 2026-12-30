package app.honmani.reader.data.manga

import app.honmani.reader.data.backup.BackupCodec
import app.honmani.reader.data.backup.BackupFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaLibraryStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleScan(
        watchedFolderId: String,
        seriesTitle: String,
        chapters: List<ScannedMangaChapter>,
    ): MangaLibraryScanResult {
        val sid = MangaSeriesId.of(seriesTitle)
        return MangaLibraryScanResult(
            watchedFolderId = watchedFolderId,
            series = listOf(
                ScannedMangaSeries(
                    seriesId = sid,
                    title = seriesTitle,
                    sourceName = "MangaDex",
                    folderId = "MangaDex/$seriesTitle",
                    chapters = chapters,
                ),
            ),
            tachibkFiles = emptyList(),
        )
    }

    /** Six chapters of one series, nothing read. */
    private fun storeWithChapters(dataDir: java.io.File, now: () -> Long): Pair<MangaLibraryStore, String> {
        val store = MangaLibraryStore(dataDir, now = now)
        val folder = store.addWatchedFolder("/mihon/downloads", "Mihon")
        val chapters = (1..6).map { n ->
            ScannedMangaChapter(
                canonicalChapterKey = "ch:$n", title = "Chapter $n", chapterNumber = n.toFloat(), volume = null,
                entryId = "ch$n.cbz", fileHandle = "/mihon/downloads/ch$n.cbz", isArchive = true, pageCount = 20,
            )
        }
        store.applyScan(sampleScan(folder.id, "Yotsuba", chapters))
        return store to MangaSeriesId.of("Yotsuba")
    }

    @Test
    fun aSeriesKeepsItsOwnScreenAndMargins_untilItFollowsAllAgain() {
        val dir = tempFolder.newFolder("look")
        val (store, id) = storeWithChapters(dir) { 1_000L }
        store.setOwnLook(id, MangaRotation.LANDSCAPE, cropMargins = false, panelByPanel = true)
        val reopened = MangaLibraryStore(dir).seriesById(id)!!
        assertEquals(MangaRotation.LANDSCAPE, reopened.rotation)
        assertEquals(false, reopened.cropMargins)
        assertEquals(true, reopened.panelByPanel)

        store.setOwnLook(id, null, null, null)
        assertNull(MangaLibraryStore(dir).seriesById(id)!!.rotation)
    }

    @Test
    fun aReadChapterOpenedAgainIsReadAgain_andGoesOnOnceAllAreRead() {
        var time = 1_000L
        val (store, id) = storeWithChapters(tempFolder.newFolder("again")) { time++ }
        fun chapter() = store.state.value.chapters.first { it.canonicalChapterKey == "ch:2" }
        store.recordProgress(id, "ch:2", pageIndex = 19, pageCount = 20)
        assertFalse("just finished", chapter().readAgain)
        store.recordProgress(id, "ch:2", pageIndex = 4, pageCount = 20)
        assertTrue(chapter().readAgain)
        assertEquals("an unread one comes first", "ch:3", store.nextChapterToContinue(id)?.canonicalChapterKey)
        store.markChapters(id, (1..6).filter { it != 2 }.map { "ch:$it" }, MangaReadStatus.COMPLETED)
        assertEquals("ch:2", store.nextChapterToContinue(id)?.canonicalChapterKey)
        store.markChapters(id, listOf("ch:2"), MangaReadStatus.UNREAD)
        store.markChapters(id, listOf("ch:2"), MangaReadStatus.COMPLETED)
        assertFalse("only marked", chapter().readAgain)
        assertNull(store.nextChapterToContinue(id))
    }

    @Test
    fun aChapterTheAppHoldsItself_staysThroughAScan_untilItIsDeleted() {
        val dir = tempFolder.newFolder("own")
        val (store, id) = storeWithChapters(dir) { 1_000L }
        val own = java.io.File(dir, "own.cbz").apply { writeText("x") }
        store.registerStandaloneImport("Yotsuba", "Chapter 1", own, pageCount = 9)
        assertTrue(store.chapterOf(id, "ch:1")!!.isOwnFile)

        val folder = store.watchedFolders().single()
        val again = ScannedMangaChapter(
            canonicalChapterKey = "ch:1", title = "Chapter 1", chapterNumber = 1f, volume = null,
            entryId = "ch1.cbz", fileHandle = "/mihon/downloads/ch1.cbz", isArchive = true, pageCount = 20,
        )
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(again)))
        assertEquals(own.absolutePath, store.chapterOf(id, "ch:1")!!.fileHandle)

        store.deleteFiles(id, listOf("ch:1", "ch:2"))
        assertFalse(own.exists())
        assertFalse(store.chapterOf(id, "ch:1")!!.isDownloaded)

        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(again)))
        assertEquals("/mihon/downloads/ch1.cbz", store.chapterOf(id, "ch:1")!!.fileHandle)
        store.deleteFiles(id, listOf("ch:1"))
        assertTrue("a file in the reader's folder is not the app's to delete", store.chapterOf(id, "ch:1")!!.isDownloaded)
    }

    @Test
    fun anotherFileForAChapterTheAppHolds_takesThePlaceOfTheOldOne() {
        val dir = tempFolder.newFolder("again")
        val store = MangaLibraryStore(dir)
        val first = java.io.File(dir, "first.cbz").apply { writeText("x") }
        val second = java.io.File(dir, "second.cbz").apply { writeText("y") }
        store.registerStandaloneImport("Yotsuba", "Chapter 1", first, pageCount = 9)
        store.registerStandaloneImport("Yotsuba", "Chapter 1", first, pageCount = 9)
        assertTrue(first.exists())
        store.registerStandaloneImport("Yotsuba", "Chapter 1", second, pageCount = 9)
        assertFalse(first.exists())
        assertTrue(second.exists())
        assertEquals(second.absolutePath, MangaLibraryStore(dir).chapterOf(MangaSeriesId.of("Yotsuba"), "ch:1")!!.fileHandle)
    }

    @Test
    fun theTextOfAnotherFile_isNotKeptForAChapterOfTheSameName() {
        val dir = tempFolder.newFolder("text")
        val cache = MangaOcrCache(dir)
        val store = MangaLibraryStore(dir, ocrCache = cache)
        val folder = store.addWatchedFolder("/manga", "Manga")
        val id = MangaSeriesId.of("Yotsuba")
        fun read() = cache.put(id, "ch:1", MangaPageOcr(0, 10, 10, emptyList(), MangaOcrSource.LOCAL_MANGA_OCR))
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1))))
        read()
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1))))
        assertTrue("the same file", cache.hasChapterCache(id, "ch:1"))

        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1).copy(pageCount = 99))))
        assertFalse("another edition", cache.hasChapterCache(id, "ch:1"))

        read()
        store.registerStandaloneImport("Yotsuba", "Chapter 1", java.io.File(dir, "own.cbz"), pageCount = 99)
        assertFalse("another file", cache.hasChapterCache(id, "ch:1"))
    }

    @Test
    fun severalChaptersAreMarkedAtOnceAndThoseReadBeforeKeepTheirTime() {
        var clock = 1_000L
        val (store, id) = storeWithChapters(tempFolder.newFolder("many")) { clock }
        store.markChapterStatus(id, "ch:2", MangaReadStatus.COMPLETED)
        clock = 9_000L

        store.markChapters(id, MangaShelf.upTo(store.chaptersOf(id), setOf("ch:4", "ch:1")), MangaReadStatus.COMPLETED)

        val chapters = store.chaptersOf(id)
        assertEquals(listOf(true, true, true, true, false, false), chapters.map { it.status == MangaReadStatus.COMPLETED })
        assertEquals(listOf(9_000L, 1_000L), chapters.take(2).map { it.lastReadAt })
        assertEquals("ch:5", store.nextChapterToContinue(id)?.canonicalChapterKey)
        store.markChapters(id, listOf("ch:3", "ch:4"), MangaReadStatus.UNREAD)
        assertEquals("ch:3", store.nextChapterToContinue(id)?.canonicalChapterKey)
    }

    @Test
    fun aChaptersBookmarkIsKeptByScansAndTravelsWithTheProgress() {
        var clock = 1_000L
        val dir = tempFolder.newFolder("marks")
        val (store, id) = storeWithChapters(dir) { clock }
        store.setBookmarked(id, listOf("ch:3"), true)

        assertEquals(listOf("ch:3"), MangaShelf.listed(MangaLibraryStore(dir).chaptersOf(id), MangaChapterFilter.BOOKMARKED, false).map { it.canonicalChapterKey })
        val (other, _) = storeWithChapters(tempFolder.newFolder("other")) { clock }
        other.mergeProgress(store.exportProgress())
        assertEquals(listOf("ch:3"), other.chaptersOf(id).filter { it.bookmarked }.map { it.canonicalChapterKey })
        // Taken off later on one device: off on the other one, too.
        clock = 2_000L
        store.setBookmarked(id, listOf("ch:3"), false)
        other.mergeProgress(store.exportProgress())
        assertTrue(other.chaptersOf(id).none { it.bookmarked })
    }

    @Test
    fun vanishedChapterPreservesCompletedStatusPurgesOcrCacheAndReconnectsWithoutDuplicates() {
        val dataDir = tempFolder.newFolder("data")
        val noBackupDir = tempFolder.newFolder("nobackup")
        var clock = 1_000L
        val cache = MangaOcrCache(noBackupDir)
        val store = MangaLibraryStore(dataDir, ocrCache = cache, now = { clock })

        val wf = store.addWatchedFolder("/mihon/downloads", "Mihon")
        val ch1 = ScannedMangaChapter(
            canonicalChapterKey = "ch:1",
            title = "Chapter 1",
            chapterNumber = 1f,
            volume = "1",
            entryId = "ch1.cbz",
            fileHandle = "/mihon/downloads/MangaDex/Yotsuba/Ch. 1.cbz",
            isArchive = true,
            pageCount = 24,
        )
        val ch2 = ScannedMangaChapter(
            canonicalChapterKey = "ch:2",
            title = "Chapter 2",
            chapterNumber = 2f,
            volume = "1",
            entryId = "ch2.cbz",
            fileHandle = "/mihon/downloads/MangaDex/Yotsuba/Ch. 2.cbz",
            isArchive = true,
            pageCount = 20,
        )

        store.applyScan(sampleScan(wf.id, "Yotsuba", listOf(ch1, ch2)))
        val seriesId = MangaSeriesId.of("Yotsuba")

        // User completes Chapter 1 and caches OCR on page 0.
        clock = 2_000L
        store.recordProgress(seriesId, "ch:1", pageIndex = 23, pageCount = 24, completed = true)
        cache.put(
            seriesId,
            "ch:1",
            MangaPageOcr(
                pageIndex = 0,
                imageWidth = 1000,
                imageHeight = 1500,
                bubbles = listOf(MangaBubble("b0", MangaBox(0.1f, 0.1f, 0.2f, 0.2f), "おはよう")),
                source = MangaOcrSource.LOCAL_MANGA_OCR,
            ),
        )
        assertTrue(cache.hasChapterCache(seriesId, "ch:1"))
        assertEquals("ch:2", store.nextChapterToContinue(seriesId)?.canonicalChapterKey)

        // Mihon auto-deletes Chapter 1 on disk -> rescan only sees Chapter 2.
        clock = 3_000L
        store.applyScan(sampleScan(wf.id, "Yotsuba", listOf(ch2)))

        val chaptersAfterDelete = store.chaptersOf(seriesId)
        assertEquals(2, chaptersAfterDelete.size)
        val vanishedCh1 = chaptersAfterDelete.first { it.canonicalChapterKey == "ch:1" }
        assertFalse(vanishedCh1.isDownloaded)
        assertNull(vanishedCh1.fileHandle)
        assertEquals(MangaReadStatus.COMPLETED, vanishedCh1.status)
        assertEquals(23, vanishedCh1.lastPage)
        assertEquals(2_000L, vanishedCh1.lastReadAt)
        // OCR cache for vanished chapter was automatically purged.
        assertFalse(cache.hasChapterCache(seriesId, "ch:1"))

        // Summary reflects 1 read, 1 downloaded, 2 total known.
        val summary = store.summary(seriesId)
        assertEquals(1, summary.readCount)
        assertEquals(1, summary.downloadedCount)
        assertEquals(2, summary.totalKnown)

        // Now Chapter 2 also vanishes -> series moves from active to Not on device.
        clock = 4_000L
        store.applyScan(MangaLibraryScanResult(wf.id, emptyList(), emptyList()))
        assertTrue(store.activeSeries().isEmpty())
        assertEquals(listOf(seriesId), store.notOnDeviceSeries().map { it.seriesId })

        // Re-downloading Chapter 1 reconnects to the exact existing row with zero duplicates.
        clock = 5_000L
        store.applyScan(sampleScan(wf.id, "Yotsuba", listOf(ch1)))
        val afterRedownload = store.chaptersOf(seriesId)
        assertEquals(2, afterRedownload.size)
        val reconnected = afterRedownload.first { it.canonicalChapterKey == "ch:1" }
        assertTrue(reconnected.isDownloaded)
        assertEquals(ch1.fileHandle, reconnected.fileHandle)
        assertEquals(MangaReadStatus.COMPLETED, reconnected.status)
        assertEquals(23, reconnected.lastPage)
        assertEquals(listOf(seriesId), store.activeSeries().map { it.seriesId })
        assertTrue(store.notOnDeviceSeries().isEmpty())
    }

    @Test
    fun mangaStatsBookIdIsDeterministicStrictlyNegativeAndNeverMinValue() {
        val id1 = mangaStatsBookId(MangaSeriesId.of("Yotsuba"))
        val id2 = mangaStatsBookId(MangaSeriesId.of("Yotsuba"))
        val id3 = mangaStatsBookId(MangaSeriesId.of("Frieren"))

        assertEquals(id1, id2)
        assertNotEquals(id1, id3)
        assertTrue("Expected < -1L, got $id1", id1 < -1L)
        assertTrue("Expected != Long.MIN_VALUE", id1 != Long.MIN_VALUE)
        assertTrue("Expected < -1L, got $id3", id3 < -1L)
    }

    @Test
    fun backupAndSyncMergeRoundTripsProgressWithoutClearingLocalDownloadState() {
        val dirA = tempFolder.newFolder("deviceA")
        val dirB = tempFolder.newFolder("deviceB")
        val storeA = MangaLibraryStore(dirA, now = { 10_000L })
        val storeB = MangaLibraryStore(dirB, now = { 5_000L })

        val wfA = storeA.addWatchedFolder("/phoneA/mihon", "Mihon")
        val wfB = storeB.addWatchedFolder("/phoneB/mihon", "Mihon")

        val ch1A = ScannedMangaChapter("ch:1", "Ch 1", 1f, null, "1", "/phoneA/ch1.cbz", true, pageCount = 20)
        val ch1B = ScannedMangaChapter("ch:1", "Ch 1", 1f, null, "1", "/phoneB/ch1.cbz", true, pageCount = 20)
        val ch2A = ScannedMangaChapter("ch:2", "Ch 2", 2f, null, "2", "/phoneA/ch2.cbz", true, pageCount = 22)

        storeA.applyScan(sampleScan(wfA.id, "Yotsuba", listOf(ch1A, ch2A)))
        storeB.applyScan(sampleScan(wfB.id, "Yotsuba", listOf(ch1B)))

        val sid = MangaSeriesId.of("Yotsuba")
        storeA.recordProgress(sid, "ch:1", pageIndex = 19, pageCount = 20, completed = true)
        storeA.recordProgress(sid, "ch:2", pageIndex = 8, pageCount = 22, completed = false)
        storeA.setReadingMode(sid, MangaReadingMode.DOUBLE_SPREAD)

        // Device B is only on page 4 of ch:1.
        storeB.recordProgress(sid, "ch:1", pageIndex = 4, pageCount = 20, completed = false)

        // Round-trip through BackupCodec ZIP/JSON!
        val exported = BackupFile(exportedAt = 10_000L, mangaProgress = storeA.exportProgress())
        val zipOut = ByteArrayOutputStream()
        BackupCodec.write(exported, zipOut)
        val decoded = BackupCodec.read(ByteArrayInputStream(zipOut.toByteArray()))

        storeB.mergeProgress(decoded.mangaProgress)

        val bCh1 = storeB.chaptersOf(sid).first { it.canonicalChapterKey == "ch:1" }
        assertEquals(MangaReadStatus.COMPLETED, bCh1.status)
        assertEquals(19, bCh1.lastPage)
        // Local download state and fileHandle on Device B stay intact!
        assertTrue(bCh1.isDownloaded)
        assertEquals("/phoneB/ch1.cbz", bCh1.fileHandle)

        // Chapter 2 from Device A arrives as not-on-device IN_PROGRESS.
        val bCh2 = storeB.chaptersOf(sid).first { it.canonicalChapterKey == "ch:2" }
        assertEquals(MangaReadStatus.IN_PROGRESS, bCh2.status)
        assertEquals(8, bCh2.lastPage)
        assertFalse(bCh2.isDownloaded)
        assertNull(bCh2.fileHandle)

        assertEquals(MangaReadingMode.DOUBLE_SPREAD, storeB.seriesById(sid)?.readingMode)
    }

    private fun chapter(number: Int) = ScannedMangaChapter(
        canonicalChapterKey = "ch:$number",
        title = "Chapter $number",
        chapterNumber = number.toFloat(),
        volume = null,
        entryId = "ch$number.cbz",
        fileHandle = "/manga/ch$number.cbz",
        isArchive = true,
        pageCount = 10,
    )

    @Test
    fun aScanThatCouldNotReadEverythingRemovesNothing() {
        val cache = MangaOcrCache(tempFolder.newFolder("nobackup"))
        val store = MangaLibraryStore(tempFolder.newFolder("data"), ocrCache = cache)
        val folder = store.addWatchedFolder("/manga", "Manga")
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1), chapter(2))))
        val id = MangaSeriesId.of("Yotsuba")
        cache.put(id, "ch:2", MangaPageOcr(0, 10, 10, emptyList(), MangaOcrSource.LOCAL_MANGA_OCR))

        // The drive is unplugged: nothing at all can be listed.
        store.applyScan(MangaLibraryScanResult(folder.id, emptyList(), emptyList(), unreadableFolders = 1))
        assertEquals(2, store.chaptersOf(id).count { it.isDownloaded })
        assertNotNull(cache.get(id, "ch:2", 0))

        // Readable again, and chapter 2 is really gone.
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1))))
        assertEquals(listOf("ch:1"), store.chaptersOf(id).filter { it.isDownloaded }.map { it.canonicalChapterKey })
        assertNull(cache.get(id, "ch:2", 0))
    }

    @Test
    fun rescanningDoesNotLookLikeANewerChangeToOtherDevices() {
        var clock = 1_000L
        val store = MangaLibraryStore(tempFolder.newFolder("data"), now = { clock })
        val folder = store.addWatchedFolder("/manga", "Manga")
        val scan = sampleScan(folder.id, "Yotsuba", listOf(chapter(1), chapter(2)))
        store.applyScan(scan)
        val id = MangaSeriesId.of("Yotsuba")
        store.recordProgress(id, "ch:1", pageIndex = 3, pageCount = 10)
        val before = store.exportProgress()

        clock = 9_000L
        store.applyScan(scan)
        assertEquals(before, store.exportProgress())
        assertEquals(listOf("ch:1"), before.single().chapters.map { it.canonicalKey })
    }

    @Test
    fun markingTheFurthestChapterUnreadTakesTheSeriesBack() {
        val store = MangaLibraryStore(tempFolder.newFolder("data"))
        val folder = store.addWatchedFolder("/manga", "Manga")
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1), chapter(2), chapter(3))))
        val id = MangaSeriesId.of("Yotsuba")
        store.markChapterStatus(id, "ch:1", MangaReadStatus.COMPLETED)
        store.markChapterStatus(id, "ch:3", MangaReadStatus.COMPLETED)
        assertEquals(3f, store.seriesById(id)?.highestChapterRead)

        store.markChapterStatus(id, "ch:3", MangaReadStatus.UNREAD)
        assertEquals(1f, store.seriesById(id)?.highestChapterRead)
        assertEquals("ch:2", store.nextChapterToContinue(id)?.canonicalChapterKey)
    }

    @Test
    fun aCoverTheReaderChoseIsKeptByLaterScans() {
        val dataDir = tempFolder.newFolder("data")
        val store = MangaLibraryStore(dataDir)
        val folder = store.addWatchedFolder("/manga", "Manga")
        val id = MangaSeriesId.of("Yotsuba")
        fun scan() = store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1)))) { "/covers/first-page.jpg" }
        fun cover() = store.state.value.series.single().coverThumbPath
        scan()
        assertEquals("/covers/first-page.jpg", cover())

        val chosen = java.io.File(dataDir, "yotsuba${MangaLibraryStore.CHOSEN_COVER}1.jpg").apply { writeText("x") }
        store.setCover(id, chosen.path)
        scan()
        assertEquals(chosen.path, cover())

        // A deleted picture leaves no hole.
        chosen.delete()
        scan()
        assertEquals("/covers/first-page.jpg", cover())
    }

    @Test
    fun aCoverFoundOnlineMakesWayForTheFoldersOwnAndForTheReadersChoice() {
        val dataDir = tempFolder.newFolder("data")
        val store = MangaLibraryStore(dataDir)
        val folder = store.addWatchedFolder("/manga", "Manga")
        val id = MangaSeriesId.of("Yotsuba")
        val plain = sampleScan(folder.id, "Yotsuba", listOf(chapter(1)))
        val withCover = plain.copy(series = plain.series.map { it.copy(coverEntryId = "cover.jpg") })
        fun scan(found: MangaLibraryScanResult = plain) = store.applyScan(found) { "/covers/first-page.jpg" }
        fun cover() = store.state.value.series.single().coverThumbPath
        val online = java.io.File(dataDir, "y${MangaLibraryStore.ONLINE_COVER}1.jpg").apply { writeText("x") }
        scan()
        assertEquals(listOf(id), store.withoutCover(before = 1))

        store.setOnlineCover(id, online.path, at = 5)
        scan()
        assertEquals(online.path, cover())
        assertTrue(store.withoutCover(before = 10).isEmpty())

        scan(withCover)
        assertEquals("/covers/first-page.jpg", cover())
        assertTrue(store.withoutCover(before = 10).isEmpty())

        // Sent back by the reader: not looked for again, until it is all switched off and on.
        scan()
        store.resetCover(id)
        store.setOnlineCover(id, online.path, at = 6)
        assertEquals(null, cover())
        assertTrue(store.withoutCover(before = Long.MAX_VALUE).isEmpty())
        store.forgetOnlineCovers()
        assertEquals(listOf(id), store.withoutCover(before = 1))
    }

    @Test
    fun aFolderRemovedWhileItIsLookedThroughStaysAway() {
        val store = MangaLibraryStore(tempFolder.newFolder("data"))
        val folder = store.addWatchedFolder("/manga", "Manga")
        // Looking at the covers takes a while: the reader removes the folder meanwhile.
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1))), onlyIfWatched = true) {
            store.removeWatchedFolder(folder.id)
            null
        }
        assertTrue(store.state.value.series.isEmpty())
        assertTrue(store.state.value.chapters.isEmpty())
    }

    @Test
    fun pagesTurnedWhileOtherThingsAreSavedAreAllInTheFile() {
        val dataDir = tempFolder.newFolder("busy")
        val store = MangaLibraryStore(dataDir)
        val folder = store.addWatchedFolder("/manga", "Manga")
        val chapters = (1..4).map {
            ScannedMangaChapter("ch:$it", "Chapter $it", it.toFloat(), null, "e$it", "h$it", isArchive = true, pageCount = 1000)
        }
        store.applyScan(sampleScan(folder.id, "Busy", chapters))
        val seriesId = MangaSeriesId.of("Busy")
        val threads = (1..4).map { chapter ->
            thread {
                for (page in 1..40) {
                    store.recordProgress(seriesId, "ch:$chapter", page)
                    if (page % 10 == 0) store.setReadingMode(seriesId, MangaReadingMode.entries[page / 10 % MangaReadingMode.entries.size])
                }
            }
        }
        threads.forEach { it.join() }
        val reopened = MangaLibraryStore(dataDir)
        assertEquals(store.state.value, reopened.state.value)
        assertEquals(List(4) { 40 }, reopened.chaptersOf(seriesId).map { it.lastPage })
    }

    @Test
    fun categoriesAreKeptRenamedAndTravel() {
        var clock = 1_000L
        val dir = tempFolder.newFolder("categories")
        val (store, id) = storeWithChapters(dir) { clock }
        store.adoptCategories(mapOf(id to listOf("Reading"), "unknown" to listOf("Other")))
        assertEquals(listOf("Reading"), store.seriesById(id)?.categories)
        clock = 2_000L
        store.setCategories(id, listOf(" Now ", "Reading", "Now", " "))
        // What was chosen here is not changed by Mihon any more, not even if it was nothing.
        store.adoptCategories(mapOf(id to listOf("Old")))
        assertEquals(listOf("Now", "Reading"), MangaLibraryStore(dir).seriesById(id)?.categories)

        store.renameCategory("Now", "Reading")
        assertEquals(listOf("Reading"), store.seriesById(id)?.categories)
        val (other, _) = storeWithChapters(tempFolder.newFolder("categories-other")) { clock }
        other.mergeProgress(store.exportProgress())
        assertEquals(listOf("Reading"), other.seriesById(id)?.categories)

        clock = 3_000L
        store.renameCategory("Reading", "")
        assertEquals(emptyList<String>(), store.seriesById(id)?.categories)
        store.adoptCategories(mapOf(id to listOf("Reading")))
        assertEquals(emptyList<String>(), store.seriesById(id)?.categories)
        other.mergeProgress(store.exportProgress())
        assertEquals(emptyList<String>(), other.seriesById(id)?.categories)
    }

    @Test
    fun aChapterHasTheDateOfItsFileAndANewOneAfterItCameBack() {
        var clock = 10_000L
        val store = MangaLibraryStore(tempFolder.newFolder("dates"), now = { clock })
        val folder = store.addWatchedFolder("/manga", "Manga")
        val id = MangaSeriesId.of("Yotsuba")
        fun scan(vararg chapters: ScannedMangaChapter) = store.applyScan(sampleScan(folder.id, "Yotsuba", chapters.toList()))
        scan(chapter(1).copy(modified = 4_000L), chapter(2))
        assertEquals(listOf(4_000L, 10_000L), store.chaptersOf(id).map { it.addedAt })
        assertEquals(4_000L, store.seriesById(id)?.addedAt)
        clock = 20_000L
        scan(chapter(1).copy(modified = 5_000L))
        clock = 30_000L
        scan(chapter(1).copy(modified = 5_000L), chapter(2))
        assertEquals(listOf(4_000L, 30_000L), store.chaptersOf(id).map { it.addedAt })
        assertEquals(4_000L, store.seriesById(id)?.addedAt)
    }

    @Test
    fun aWholeSeriesIsMarkedReadAndPutBackAsItWas() {
        var now = 1_000L
        val (store, id) = storeWithChapters(tempFolder.newFolder("marks")) { now }
        store.recordProgress(id, "ch:1", 19, 20)
        store.recordProgress(id, "ch:2", 7, 20)
        now = 5_000L
        val before = store.markSeries(listOf(id), MangaReadStatus.COMPLETED)
        assertEquals(6, store.summary(id).readCount)
        assertEquals("the one read before keeps its day", 1_000L, store.chapterOf(id, "ch:1")!!.lastReadAt)
        now = 6_000L
        store.restoreMarks(before)
        assertEquals(1, store.summary(id).readCount)
        val second = store.chapterOf(id, "ch:2")!!
        assertEquals(MangaReadStatus.IN_PROGRESS to 7, second.status to second.lastPage)
        assertEquals("another device takes it back, too", 6_000L, second.updatedAt)
        assertEquals(1f, store.seriesById(id)!!.highestChapterRead)
        assertEquals(1_000L, store.seriesById(id)!!.lastReadAt)
        store.markSeries(listOf(id), MangaReadStatus.UNREAD)
        assertEquals(0, store.summary(id).readCount)
        assertNull(store.seriesById(id)!!.highestChapterRead)
    }

    @Test
    fun aHiddenSeriesStaysHiddenAndTheLastChangeTravels() {
        var clock = 1_000L
        val dir = tempFolder.newFolder("hidden")
        val (store, id) = storeWithChapters(dir) { clock }
        val (other, _) = storeWithChapters(tempFolder.newFolder("hidden-other")) { clock }
        clock = 2_000L
        store.setHidden(listOf(id, "unknown"), hidden = true)
        assertEquals(true, MangaLibraryStore(dir).seriesById(id)?.hidden)
        assertEquals(emptyList<MangaChapter>(), MangaShelf.toReadAhead(store.state.value))
        other.mergeProgress(store.exportProgress())
        assertEquals(true, other.seriesById(id)?.hidden)
        // From a version that knew no hidden ones: nothing is said about it.
        clock = 3_000L
        other.mergeProgress(store.exportProgress().map { it.copy(hidden = null, updatedMs = 9_000L) })
        assertEquals(true, other.seriesById(id)?.hidden)
        clock = 10_000L
        store.setHidden(listOf(id), hidden = false)
        other.mergeProgress(store.exportProgress())
        assertEquals(false, other.seriesById(id)?.hidden)
    }

    @Test
    fun onlyNewSeriesBeginWithTheChosenDirection() {
        var mode = MangaReadingMode.RTL_PAGED
        val store = MangaLibraryStore(tempFolder.newFolder("mode"), newSeriesMode = { mode })
        val folder = store.addWatchedFolder("/manga", "Manga")
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1))))
        mode = MangaReadingMode.CONTINUOUS_VERTICAL
        store.applyScan(sampleScan(folder.id, "Yotsuba", listOf(chapter(1), chapter(2))))
        store.applyScan(sampleScan(folder.id, "Webtoon", listOf(chapter(1))))
        assertEquals(MangaReadingMode.RTL_PAGED, store.seriesById(MangaSeriesId.of("Yotsuba"))?.readingMode)
        assertEquals(MangaReadingMode.CONTINUOUS_VERTICAL, store.seriesById(MangaSeriesId.of("Webtoon"))?.readingMode)
    }

    @Test
    fun severalSeriesGetACategoryAndKeepTheirOthers() {
        val (store, id) = storeWithChapters(tempFolder.newFolder("shelves")) { 1_000L }
        store.setCategories(id, listOf("Now", "Funny"))
        store.changeCategories(listOf(id, "unknown"), added = listOf("Later"), removed = listOf("Now"))
        assertEquals(listOf("Funny", "Later"), store.seriesById(id)!!.categories)
    }
}

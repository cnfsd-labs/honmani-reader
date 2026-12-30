package app.honmani.reader.data.manga

import app.honmani.reader.platform.FileKeyValueStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TachibkParserAndSyncTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    // Minimal protobuf wire encoder for building authentic GZIP .tachibk fixtures in tests.
    private class ProtoWriter {
        private val out = ByteArrayOutputStream()

        fun writeVarintField(fieldNumber: Int, value: Long) {
            writeTag(fieldNumber, 0)
            writeRawVarint(value)
        }

        fun writeBoolField(fieldNumber: Int, value: Boolean) {
            writeVarintField(fieldNumber, if (value) 1L else 0L)
        }

        fun writeFloatField(fieldNumber: Int, value: Float) {
            writeTag(fieldNumber, 5)
            val bits = value.toRawBits()
            out.write(bits and 0xFF)
            out.write((bits ushr 8) and 0xFF)
            out.write((bits ushr 16) and 0xFF)
            out.write((bits ushr 24) and 0xFF)
        }

        fun writeStringField(fieldNumber: Int, value: String) {
            writeBytesField(fieldNumber, value.toByteArray(Charsets.UTF_8))
        }

        fun writeMessageField(fieldNumber: Int, build: ProtoWriter.() -> Unit) {
            val child = ProtoWriter().apply(build).toByteArray()
            writeBytesField(fieldNumber, child)
        }

        private fun writeBytesField(fieldNumber: Int, bytes: ByteArray) {
            writeTag(fieldNumber, 2)
            writeRawVarint(bytes.size.toLong())
            out.write(bytes)
        }

        private fun writeTag(fieldNumber: Int, wireType: Int) {
            writeRawVarint(((fieldNumber.toLong() shl 3) or wireType.toLong()))
        }

        private fun writeRawVarint(value: Long) {
            var v = value
            while ((v and 0x7FL.inv()) != 0L) {
                out.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            out.write((v and 0x7FL).toInt())
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private fun gzip(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes) }
        return out.toByteArray()
    }

    private fun buildSampleTachibkGzip(): ByteArray {
        val raw = ProtoWriter().apply {
            // BackupSource (field 101): sourceId=42, name="MangaDex"
            writeMessageField(101) {
                writeVarintField(1, 42L)
                writeStringField(2, "MangaDex")
            }
            // BackupManga (field 1)
            writeMessageField(1) {
                writeVarintField(1, 42L)
                writeStringField(2, "/manga/yotsuba")
                writeStringField(3, "Yotsuba")
                writeStringField(114, "よつばと！")
                // Ch 1: pre-deleted in Mihon before Honmani ever saw it, marked read=true
                writeMessageField(16) {
                    writeStringField(1, "/ch/1")
                    writeStringField(2, "Chapter 1")
                    writeBoolField(4, true)
                    writeVarintField(6, 28L)
                    writeFloatField(9, 1.0f)
                    writeStringField(14, "1")
                }
                // Ch 2: Mihon is at page 3, but Honmani is already COMPLETED -> MUST NOT rewind!
                writeMessageField(16) {
                    writeStringField(1, "/ch/2")
                    writeStringField(2, "Chapter 2")
                    writeBoolField(4, false)
                    writeVarintField(6, 3L)
                    writeFloatField(9, 2.0f)
                }
                // Ch 3: Mihon is at page 12, Honmani is at page 5 -> ahead-only advance!
                writeMessageField(16) {
                    writeStringField(1, "/ch/3")
                    writeStringField(2, "Chapter 3")
                    writeBoolField(4, false)
                    writeVarintField(6, 12L)
                    writeFloatField(9, 3.0f)
                }
                // Ch 4: Mihon is at page 2, Honmani is at page 9 -> MUST NOT rewind!
                writeMessageField(16) {
                    writeStringField(1, "/ch/4")
                    writeStringField(2, "Chapter 4")
                    writeBoolField(4, false)
                    writeVarintField(6, 2L)
                    writeFloatField(9, 4.0f)
                }
                // History (field 104)
                writeMessageField(104) {
                    writeStringField(1, "/ch/1")
                    writeVarintField(2, 1_700_000_000_000L)
                }
            }
        }.toByteArray()
        return gzip(raw)
    }

    @Test
    fun decodesGzipProtobufAndAppliesStrictlyAheadOnlySyncWithPromptOnceFingerprint() {
        val gzipBytes = buildSampleTachibkGzip()
        val parsed = TachibkParser.parse(gzipBytes)

        assertEquals(1, parsed.sources.size)
        assertEquals(42L, parsed.sources.single().sourceId)
        assertEquals("MangaDex", parsed.sources.single().name)
        assertEquals(1, parsed.manga.size)
        val manga = parsed.manga.single()
        assertEquals("Yotsuba", manga.title)
        assertEquals(listOf("よつばと！"), manga.altTitles)
        assertEquals(4, manga.chapters.size)
        assertTrue(manga.chapters[0].read)
        assertEquals(1.0f, manga.chapters[0].chapterNumber, 1e-5f)

        val dataDir = tempFolder.newFolder("data")
        val deviceStore = FileKeyValueStore(File(dataDir, "device.json"))
        val libraryStore = MangaLibraryStore(dataDir, now = { 2_000_000L })
        val wf = libraryStore.addWatchedFolder("/mihon/downloads", "Mihon")

        val seriesId = MangaSeriesId.of("Yotsuba")
        libraryStore.applyScan(
            MangaLibraryScanResult(
                watchedFolderId = wf.id,
                series = listOf(
                    ScannedMangaSeries(
                        seriesId = seriesId,
                        title = "Yotsuba",
                        sourceName = "MangaDex",
                        folderId = "MangaDex/Yotsuba",
                        chapters = listOf(
                            ScannedMangaChapter("ch:2", "Chapter 2", 2f, null, "2", "/ch2.cbz", true, pageCount = 20),
                            ScannedMangaChapter("ch:3", "Chapter 3", 3f, null, "3", "/ch3.cbz", true, pageCount = 20),
                            ScannedMangaChapter("ch:4", "Chapter 4", 4f, null, "4", "/ch4.cbz", true, pageCount = 20),
                        ),
                    ),
                ),
                tachibkFiles = emptyList(),
            ),
        )
        // Honmani progress: ch:2 COMPLETED, ch:3 page 5, ch:4 page 9.
        libraryStore.recordProgress(seriesId, "ch:2", pageIndex = 19, pageCount = 20, completed = true)
        libraryStore.recordProgress(seriesId, "ch:3", pageIndex = 5, pageCount = 20, completed = false)
        libraryStore.recordProgress(seriesId, "ch:4", pageIndex = 9, pageCount = 20, completed = false)

        val sync = TachibkSync(libraryStore, deviceStore, now = { 3_000_000L })
        assertFalse(sync.autoApply.value)

        val scannedFile = ScannedTachibk(
            id = "backup.tachibk",
            name = "mihon_2026-12-21.tachibk",
            handle = "/mihon/autobackup/mihon_2026-12-21.tachibk",
            size = gzipBytes.size.toLong(),
            modified = 1_700_000_500_000L,
        )

        // First evaluation returns a prompt candidate with ONLY ch:1 (pre-deleted read) and ch:3 (page 5 -> 12).
        val candidate = sync.evaluateLatestBackup(listOf(scannedFile)) { gzipBytes.inputStream() }
        assertNotNull(candidate)
        assertEquals(2, candidate!!.diff.chapterCount)
        assertEquals(
            setOf("ch:1", "ch:3"),
            candidate.diff.updates.map { it.canonicalChapterKey }.toSet(),
        )

        // The offer shrinks as chapters are read here, and is gone once it is taken.
        assertEquals(2, candidate.diff.remaining(libraryStore.state.value).chapterCount)
        // Apply diff and mark prompted.
        val applied = sync.applyDiff(candidate.diff)
        assertEquals(2, applied)
        assertTrue(candidate.diff.remaining(libraryStore.state.value).isEmpty)
        sync.markPrompted(candidate.fingerprint)

        // Verify library state:
        val chapters = libraryStore.chaptersOf(seriesId).associateBy { it.canonicalChapterKey }
        // ch:1 created as not-on-device COMPLETED!
        val c1 = chapters.getValue("ch:1")
        assertFalse(c1.isDownloaded)
        assertEquals(MangaReadStatus.COMPLETED, c1.status)
        assertEquals(28, c1.lastPage)
        assertEquals(1_700_000_000_000L, c1.lastReadAt)
        // ch:2 never rewound!
        val c2 = chapters.getValue("ch:2")
        assertEquals(MangaReadStatus.COMPLETED, c2.status)
        assertEquals(19, c2.lastPage)
        // ch:3 advanced from page 5 to page 12!
        val c3 = chapters.getValue("ch:3")
        assertEquals(MangaReadStatus.IN_PROGRESS, c3.status)
        assertEquals(12, c3.lastPage)
        // ch:4 never rewound (stayed at page 9)!
        val c4 = chapters.getValue("ch:4")
        assertEquals(MangaReadStatus.IN_PROGRESS, c4.status)
        assertEquals(9, c4.lastPage)

        // Same backup file fingerprint is never prompted a second time.
        assertNull(sync.evaluateLatestBackup(listOf(scannedFile)) { gzipBytes.inputStream() })

        // Auto-apply toggle persists in deviceStore.
        sync.setAutoApply(true)
        assertTrue(sync.autoApply.value)
        assertTrue(deviceStore.getBoolean(TachibkSync.KEY_AUTO_APPLY, false))
    }

    @Test
    fun aSkippedBackupStaysSkippedWhenAnotherFolderHasItsOwn() {
        val dir = tempFolder.newFolder()
        val sync = TachibkSync(MangaLibraryStore(dir), FileKeyValueStore(File(dir, "device.json")))
        sync.markPrompted("b")
        sync.markPrompted("a")
        assertTrue(sync.hasPromptedFor("a"))
        assertTrue(sync.hasPromptedFor("b"))
        assertFalse(sync.hasPromptedFor("c"))
    }

    @Test
    fun aSeriesFromTwoSourcesCountsEachChapterOnceWithTheFurthestPlace() {
        val dir = tempFolder.newFolder()
        val sync = TachibkSync(MangaLibraryStore(dir), FileKeyValueStore(File(dir, "device.json")))
        fun manga(source: Long, page: Int) = TachibkManga(
            source = source,
            title = "よつばと！",
            chapters = listOf(TachibkChapter(url = "/$source/1", name = "Chapter 1", read = true, lastPageRead = page, chapterNumber = 1f)),
        )
        val diff = sync.computeAheadOnlyDiff(TachibkBackup(listOf(manga(1, 12), manga(2, 30)), emptyList()))
        assertEquals(listOf(30), diff.updates.map { it.newLastPage })
    }

    @Test
    fun mihonsCategoriesComeAlongForTheSeriesKnownHere() {
        val raw = ProtoWriter().apply {
            writeMessageField(1) {
                writeStringField(3, "Yotsuba")
                writeVarintField(17, 2L)
                writeVarintField(17, 7L)
            }
            writeMessageField(1) {
                writeStringField(3, "Not here")
                writeVarintField(17, 2L)
            }
            writeMessageField(2) {
                writeStringField(1, "Reading now")
                writeVarintField(2, 2L)
            }
            writeMessageField(2) {
                writeStringField(1, "Funny")
                writeVarintField(2, 7L)
                writeVarintField(100, 64L)
            }
        }.toByteArray()
        val dir = tempFolder.newFolder("mihon-categories")
        val store = MangaLibraryStore(dir)
        store.mergeProgress(listOf(app.honmani.reader.data.backup.BackupMangaSeries(MangaSeriesId.of("Yotsuba"), "Yotsuba")))
        val sync = TachibkSync(store, FileKeyValueStore(File(dir, "device.json")))
        val backup = TachibkParser.parse(gzip(raw))
        assertEquals(mapOf(MangaSeriesId.of("Yotsuba") to listOf("Reading now", "Funny")), sync.categoriesOf(backup))
    }

    @Test
    fun whatWasReadHereGoesBackToMihonAsABackup() {
        val backup = buildSampleTachibkGzip()
        val store = MangaLibraryStore(tempFolder.newFolder("back"), now = { 2_000_000L })
        val folder = store.addWatchedFolder("/mihon", "Mihon")
        val id = MangaSeriesId.of("Yotsuba")
        store.applyScan(
            MangaLibraryScanResult(
                watchedFolderId = folder.id,
                series = listOf(
                    ScannedMangaSeries(
                        seriesId = id, title = "Yotsuba", sourceName = "MangaDex", folderId = "MangaDex/Yotsuba",
                        chapters = listOf(2, 3, 4, 9).map { ScannedMangaChapter("ch:$it", "Chapter $it", it.toFloat(), null, "$it", "/ch$it.cbz", true, pageCount = 20) },
                    ),
                ),
                tachibkFiles = emptyList(),
            ),
        )
        assertNull("nothing read here yet", TachibkProgress.build(backup, store.state.value))
        store.recordProgress(id, "ch:2", pageIndex = 19, pageCount = 20, completed = true)
        store.recordProgress(id, "ch:3", pageIndex = 5, pageCount = 20, completed = false)
        store.recordProgress(id, "ch:4", pageIndex = 9, pageCount = 20, completed = false)
        store.recordProgress(id, "ch:9", pageIndex = 19, pageCount = 20, completed = true)

        val sent = TachibkProgress.build(backup, store.state.value)!!
        assertEquals("not 3, where Mihon is further, nor 9, which its backup doesn't know", 2, sent.chapterCount)
        assertEquals(1, sent.seriesCount)
        val read = TachibkParser.parse(sent.bytes)
        assertEquals(listOf(TachibkSource(42L, "MangaDex")), read.sources)
        val manga = read.manga.single()
        assertEquals("/manga/yotsuba" to 42L, manga.url to manga.source)
        assertEquals(listOf("よつばと！"), manga.altTitles)
        assertEquals(listOf("/ch/2" to true, "/ch/4" to false), manga.chapters.map { it.url to it.read })
        assertEquals(9, manga.chapters[1].lastPageRead)
        assertEquals(listOf("/ch/2", "/ch/4"), manga.history.map { it.url })
        assertTrue(read.categories.isEmpty() && manga.categories.isEmpty())
    }
}

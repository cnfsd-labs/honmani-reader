package app.honmani.reader.data.manga

import app.honmani.reader.platform.FileKeyValueStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaShelfTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun series(id: String, lastRead: Long = 0, highest: Float? = null, alt: List<String> = emptyList()) =
        MangaSeries(seriesId = id, title = id, altTitles = alt, lastReadAt = lastRead, highestChapterRead = highest)

    private fun chapter(series: String, number: Int, status: MangaReadStatus = MangaReadStatus.UNREAD, here: Boolean = true) =
        MangaChapter(series, "ch:$number", "Chapter $number", chapterNumber = number.toFloat(), isDownloaded = here, status = status)

    private fun ids(entries: List<MangaShelfEntry>) = entries.map { it.series.seriesId }

    @Test
    fun theStatusFollowsTheChaptersOnTheDevice() {
        val library = MangaLibrarySnapshot(
            series = listOf(series("new"), series("open"), series("done"), series("gone")),
            chapters = listOf(
                chapter("new", 1),
                chapter("open", 1, MangaReadStatus.COMPLETED, here = false), chapter("open", 2),
                chapter("done", 1, MangaReadStatus.COMPLETED),
                chapter("gone", 1, MangaReadStatus.COMPLETED, here = false),
            ),
        )
        val entries = MangaShelf.entries(library).associateBy { it.series.seriesId }
        assertEquals(MangaSeriesStatus.NOT_STARTED, entries.getValue("new").status)
        assertEquals(MangaSeriesStatus.READING, entries.getValue("open").status)
        assertEquals(0.5f, entries.getValue("open").progress)
        assertEquals(MangaSeriesStatus.FINISHED, entries.getValue("done").status)
        assertFalse(entries.getValue("gone").onDevice)
    }

    @Test
    fun sortsAndKeepsSeriesWithoutAGradeLast() {
        val entries = MangaShelf.entries(
            MangaLibrarySnapshot(
                series = listOf(series("c", 1), series("a", 3), series("b", 2)),
                chapters = listOf(chapter("b", 1), chapter("b", 2), chapter("c", 1)),
            ),
        )
        val grades = mapOf("a" to 40, "c" to 10)
        assertEquals(listOf("a", "b", "c"), ids(MangaShelf.sorted(entries, MangaSort.RECENT)))
        assertEquals(listOf("b", "c", "a"), ids(MangaShelf.sorted(entries, MangaSort.UNREAD)))
        assertEquals(listOf("a", "b", "c"), ids(MangaShelf.sorted(entries, MangaSort.TITLE)))
        assertEquals(listOf("c", "a", "b"), ids(MangaShelf.sorted(entries, MangaSort.EASIEST, grades::get)))
        assertEquals(listOf("a", "c", "b"), ids(MangaShelf.sorted(entries, MangaSort.HARDEST, grades::get)))
    }

    @Test
    fun searchIgnoresCaseSpacesAndTheKindOfKana() {
        val manga = series("よつばと", alt = listOf("Yotsuba to"))
        assertTrue(MangaShelf.matches(manga, ""))
        assertTrue(MangaShelf.matches(manga, "ヨツバ"))
        assertTrue(MangaShelf.matches(manga, "YOTSUBATO"))
        assertFalse(MangaShelf.matches(manga, "naruto"))
        // Kana in Latin letters, too.
        assertTrue(MangaShelf.matches(series("ブラックジャックによろしく"), "burakku"))
        assertFalse(MangaShelf.matches(series("ブラックジャックによろしく"), "naruto"))
    }

    @Test
    fun readsAheadInTheSeriesBeingReadFirst() {
        val library = MangaLibrarySnapshot(
            series = listOf(series("new", lastRead = 9), series("open", lastRead = 5, highest = 3f)),
            chapters = listOf(chapter("new", 2), chapter("new", 1)) +
                // Chapter 1 was skipped long ago, 2 and 3 are read.
                listOf(chapter("open", 1), chapter("open", 2, MangaReadStatus.COMPLETED), chapter("open", 3, MangaReadStatus.COMPLETED)) +
                (10 downTo 4).map { chapter("open", it) } + chapter("open", 11, here = false),
        )
        assertEquals(
            listOf("open" to "ch:4", "open" to "ch:5", "open" to "ch:6", "new" to "ch:1"),
            MangaShelf.toReadAhead(library).map { it.seriesId to it.canonicalChapterKey },
        )
    }

    private fun picked(path: String) = MangaWatchedFolder(
        path, "content://com.android.externalstorage.documents/tree/primary%3A" + path.replace("/", "%2F"), path, 0,
    )

    @Test
    fun knowsAFolderWithoutMihonsBackups() {
        assertTrue(MangaShelf.hidesMihonBackups(picked("Mihon/downloads")))
        assertFalse(MangaShelf.hidesMihonBackups(picked("Mihon")))
        // Files beside it can be read on Windows.
        assertFalse(MangaShelf.hidesMihonBackups(MangaWatchedFolder("1", "/home/x/downloads", "downloads", 0)))
    }

    @Test
    fun knowsTheFolderMihonDownloadsInto() {
        assertTrue(MangaShelf.isMihons(picked("Mihon")))
        assertTrue(MangaShelf.isMihons(picked("Download/Chimahon")))
        assertTrue(MangaShelf.isMihons(picked("Comics/downloads")))
        assertTrue("any name, if its backups are there", MangaShelf.isMihons(picked("Comics"), newestBackup = 1L))
        // Android's own folder for files from the web.
        assertFalse(MangaShelf.isMihons(picked("Download/Manga")))
    }

    @Test
    fun knowsAFolderInsideAnother() {
        assertTrue(MangaShelf.isInside(picked("Mihon/downloads"), picked("Mihon")))
        assertFalse(MangaShelf.isInside(picked("Mihon"), picked("Mihon")))
        assertFalse(MangaShelf.isInside(picked("Mihon2/downloads"), picked("Mihon")))
        assertFalse(MangaShelf.isInside(picked("Mihon"), picked("Mihon/downloads")))
        val card = MangaWatchedFolder("sd", "content://com.android.externalstorage.documents/tree/1A2B-3C4D%3AMihon", "Mihon", 0)
        assertFalse(MangaShelf.isInside(picked("Mihon/downloads"), card))
    }

    @Test
    fun theShelfIsLeftAsItWas() {
        val file = File(temp.root, "device.json")
        MangaShelfSettings(FileKeyValueStore(file)).run {
            assertFalse(open.value)
            assertFalse(readAhead.value)
            // The tab's name runs ahead and is not what the library opens on.
            setNamed(true)
            assertFalse(open.value)
            setOpen(true)
            setSort(MangaSort.UNREAD)
            assertEquals(null, volumeKeys.value)
            setVolumeKeys(false)
            setEdgeTaps(MangaEdgeTaps.ONWARD)
            setEdgesOverText(true)
            setStraightOn(true)
            setStripRoom(MangaStripRoom.SOME)
            setStripGaps(true)
        }
        val again = MangaShelfSettings(FileKeyValueStore(file))
        assertTrue(again.open.value)
        assertTrue(again.named.value)
        assertEquals(MangaSort.UNREAD, again.sort.value)
        assertEquals(false, again.volumeKeys.value)
        assertEquals(MangaEdgeTaps.ONWARD, again.edgeTaps.value)
        assertTrue(again.edgesOverText.value)
        assertTrue(again.straightOn.value)
        assertEquals(MangaStripRoom.SOME, again.stripRoom.value)
        assertTrue(again.stripGaps.value)
    }

    @Test
    fun aListOnAniListIsOfferedToWhoeverReadsAFewChapters() {
        fun reads(read: Int) = MangaShelf.readsRegularly(
            MangaLibrarySnapshot(
                chapters = List(5) { MangaChapter("s", "ch:$it", "Chapter $it", status = if (it < read) MangaReadStatus.COMPLETED else MangaReadStatus.IN_PROGRESS) },
            ),
        )
        assertFalse(reads(2))
        assertTrue(reads(3))

        val file = File(temp.root, "device.json")
        MangaShelfSettings(FileKeyValueStore(file)).dismissTrackingOffer()
        assertTrue(MangaShelfSettings(FileKeyValueStore(file)).trackingOffered.value)
    }

    @Test
    fun aSeriesIsSampledUntilThereIsEnoughTextForItsLevel() {
        val library = MangaLibrarySnapshot(
            series = listOf(series("new"), series("begun", lastRead = 5, highest = 1f)),
            chapters = listOf(chapter("new", 2), chapter("new", 1), chapter("begun", 1, MangaReadStatus.COMPLETED), chapter("begun", 2), chapter("begun", 3))
                .map { it.copy(pageCount = 18) },
        )
        fun sampled(vararg kept: Pair<String, Int>) =
            MangaShelf.toSample(library) { kept.toMap()["${it.seriesId} ${it.canonicalChapterKey}"] ?: 0 }.map { "${it.chapter.seriesId} ${it.chapter.canonicalChapterKey}" to it.pages }
        assertEquals(listOf("begun ch:2" to 40, "begun ch:3" to 40, "new ch:1" to 40, "new ch:2" to 40), sampled())
        // Every chapter's text counts, and a short chapter is followed by the next.
        assertEquals(listOf("new ch:2" to 22), sampled("begun ch:1" to 18, "begun ch:2" to 22, "new ch:1" to 18))
        // A chapter begun is read on where it stopped.
        assertEquals("new ch:1" to 40, sampled("begun ch:1" to 40, "new ch:1" to 5).first())
        assertEquals(emptyList<Pair<String, Int>>(), sampled("begun ch:1" to 40, "new ch:1" to 18, "new ch:2" to 18, "begun ch:2" to 18))
    }

    @Test
    fun thatEveryWordCanBeTappedIsSaidThreeTimesOrUntilItWasDone() {
        val settings = MangaShelfSettings(FileKeyValueStore(File(temp.root, "device.json")))
        assertEquals(listOf(true, true, true, false), List(4) { settings.takeWordsHint() })
        val other = MangaShelfSettings(FileKeyValueStore(File(temp.root, "other.json")))
        assertTrue(other.takeWordsHint())
        other.wordsHintDone()
        assertFalse(other.takeWordsHint())
    }

    @Test
    fun theColourChangesBeforeTheSlideEndsAndIsNotKept() {
        val file = File(temp.root, "device.json")
        MangaShelfSettings(FileKeyValueStore(file)).run {
            setTinted(true)
            assertTrue(tinted.value)
            assertFalse(open.value)
        }
        val again = MangaShelfSettings(FileKeyValueStore(file))
        assertFalse(again.tinted.value)
        again.setOpen(true)
        assertTrue(again.tinted.value)
    }

    @Test
    fun coversOnlineAreOfferedOnce() {
        val file = File(temp.root, "device.json")
        MangaShelfSettings(FileKeyValueStore(file)).run {
            assertFalse(coversOffered.value)
            dismissCoversOffer()
            assertFalse(onlineCovers.value)
        }
        assertTrue(MangaShelfSettings(FileKeyValueStore(file)).coversOffered.value)

        // Whoever used the switch has decided already.
        val other = MangaShelfSettings(FileKeyValueStore(File(temp.root, "other.json")))
        other.setOnlineCovers(true)
        other.setOnlineCovers(false)
        assertTrue(other.coversOffered.value)
    }

    @Test
    fun theChapterListShowsTheUnreadOnesFromEitherEnd() {
        fun chapter(n: Int, status: MangaReadStatus) = MangaChapter("s", "ch:$n", "Chapter $n", chapterNumber = n.toFloat(), status = status)
        val chapters = listOf(chapter(1, MangaReadStatus.COMPLETED), chapter(2, MangaReadStatus.IN_PROGRESS), chapter(3, MangaReadStatus.UNREAD))

        fun keys(filter: MangaChapterFilter, newest: Boolean) = MangaShelf.listed(chapters, filter, newest).map { it.canonicalChapterKey }
        assertEquals(listOf("ch:3", "ch:2", "ch:1"), keys(MangaChapterFilter.ALL, true))
        assertEquals(listOf("ch:2", "ch:3"), keys(MangaChapterFilter.UNREAD, false))
        assertEquals(emptyList<String>(), MangaShelf.upTo(chapters, setOf("gone")))
    }

    @Test
    fun aPagesColoursAreDimmedWarmedAndInverted() {
        fun MangaPageLook.apply(value: Float) = matrix().let { m -> (0..2).map { m[it * 5 + it] * value + m[it * 5 + 4] } }

        assertEquals(listOf(255f, 255f, 255f), MangaPageLook().apply(255f))
        assertEquals(listOf(0f, 0f, 0f), MangaPageLook(inverted = true).apply(255f))
        assertEquals(listOf(255f, 255f, 255f), MangaPageLook(inverted = true).apply(0f))
        // Even at its darkest white stays readable; warm takes the blue away first.
        assertTrue(MangaPageLook(dim = 1f).apply(255f).all { it in 40f..60f })
        val (red, green, blue) = MangaPageLook(warm = 1f).apply(255f)
        assertTrue(red == 255f && green in 200f..230f && blue in 100f..130f)
    }

    @Test
    fun sortsByWhatCameLastAndKnowsTheCategories() {
        val entries = MangaShelf.entries(
            MangaLibrarySnapshot(
                series = listOf(
                    series("a").copy(addedAt = 30, categories = listOf("Later")),
                    series("b").copy(addedAt = 10, categories = listOf("Now", "Later")),
                    series("c").copy(addedAt = 20),
                ),
                chapters = listOf(
                    chapter("a", 1).copy(addedAt = 5),
                    chapter("b", 1).copy(addedAt = 9),
                    // No longer here: it is not new.
                    chapter("c", 1, here = false).copy(addedAt = 99),
                ),
            ),
        )
        assertEquals(listOf("a", "c", "b"), ids(MangaShelf.sorted(entries, MangaSort.ADDED)))
        assertEquals(listOf("b", "a", "c"), ids(MangaShelf.sorted(entries, MangaSort.NEW_CHAPTERS)))
        assertEquals(listOf("Later", "Now"), MangaShelf.categories(entries))
    }

    @Test
    fun theHistoryHasWhatWasReadButNotWhatWasOnlyMarked() {
        val library = MangaLibrarySnapshot(
            series = listOf(series("a")),
            chapters = listOf(
                chapter("a", 1, MangaReadStatus.COMPLETED).copy(lastPage = 19, lastReadAt = 100, updatedAt = 100),
                chapter("a", 2, MangaReadStatus.COMPLETED).copy(lastReadAt = 900, updatedAt = 900),
                chapter("a", 3, MangaReadStatus.IN_PROGRESS).copy(lastPage = 4, lastReadAt = 300, updatedAt = 300),
                // Taken over from Mihon: read there long before.
                chapter("a", 4, MangaReadStatus.COMPLETED, here = false).copy(lastReadAt = 200, updatedAt = 950),
                chapter("a", 5),
                // Read to its end and looked at again from the first page.
                chapter("a", 6, MangaReadStatus.COMPLETED).copy(lastReadAt = 400, updatedAt = 400, openedAt = 400),
            ),
        )
        assertEquals(listOf("ch:6", "ch:3", "ch:4", "ch:1"), MangaShelf.history(library).map { it.chapter.canonicalChapterKey })
    }

    @Test
    fun withoutColoursEveryChannelIsTheSameLightness() {
        val m = MangaPageLook(grey = true).matrix()
        for (channel in 0..2) assertEquals(listOf(0.2126f, 0.7152f, 0.0722f), (0..2).map { m[channel * 5 + it] })
        assertFalse(MangaPageLook(grey = true).plain)
    }

    @Test
    fun anOnlyChapterThatIsBegunCountsItsPages() {
        val begun = chapter("one", 1, MangaReadStatus.IN_PROGRESS).copy(lastPage = 5, pageCount = 8)
        val library = MangaLibrarySnapshot(
            series = listOf(series("one"), series("two")),
            chapters = listOf(begun, begun.copy(seriesId = "two"), chapter("two", 2)),
        )
        val entries = MangaShelf.entries(library).associateBy { it.series.seriesId }
        assertEquals(0.75f, entries.getValue("one").progress)
        assertTrue(entries.getValue("one").underWay)
        assertEquals("chapters are counted as soon as there are two", 0f, entries.getValue("two").progress)
        assertFalse(entries.getValue("two").underWay)
    }
}

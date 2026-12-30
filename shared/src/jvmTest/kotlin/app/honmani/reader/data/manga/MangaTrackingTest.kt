package app.honmani.reader.data.manga

import app.honmani.reader.data.ai.FakeCipher
import app.honmani.reader.data.ai.InMemoryKeyValueStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaTrackingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { MangaLibraryStore(folder.root) }
    private val preferences = InMemoryKeyValueStore()
    private val file by lazy { File(folder.root, "tracking.json") }
    private var time = 1_000_000L
    private val list = HashMap<Int, TrackerEntry>()
    private val saved = mutableListOf<String>()
    private var trouble: IOException? = null
    private var found = listOf(TrackerManga(1, "Yotsuba to!", "よつばと！"), TrackerManga(2, "Monster"), TrackerManga(3, "Monster"))

    private val tracker = object : MangaTracker {
        override suspend fun name(token: String) = if (token == "good") "reader" else throw SignInEndedException()

        override suspend fun search(title: String) = found

        override suspend fun entry(token: String, id: Int): TrackerEntry {
            trouble?.let { throw it }
            return list[id] ?: TrackerEntry(null, MangaMark(), null, null)
        }

        override suspend fun save(token: String, id: Int, mark: MangaMark, status: String) {
            saved += "$id ${mark.chapter}/${mark.volume} $status"
            list[id] = (list[id] ?: TrackerEntry(null, MangaMark(), null, null)).copy(status = status, mark = mark)
        }
    }

    private fun tracking() = MangaTracking(CoroutineScope(Job()), { store.state }, preferences, FakeCipher(), tracker, file, now = { time })

    private fun read(title: String, chapter: String) {
        val added = store.registerStandaloneImport(title, chapter, folder.newFile())
        store.markChapterStatus(added.seriesId, added.canonicalChapterKey, MangaReadStatus.COMPLETED)
    }

    private fun id(title: String) = MangaSeriesId.of(title)

    @Test
    fun onlyWhatIsReadAfterSigningInIsSent_andNothingTwice() = runBlocking {
        read("よつばと！", "Chapter 3")
        val tracking = tracking()
        tracking.signIn("good").join()
        assertEquals("reader", tracking.notes.value.name)
        assertEquals(emptyList<String>(), saved)

        read("よつばと！", "Chapter 4")
        tracking.sendWhatIsNew()
        tracking.sendWhatIsNew()
        assertEquals(listOf("1 4/0 CURRENT"), saved)
        // Another start of the app knows it as well.
        tracking().sendWhatIsNew()
        assertEquals(1, saved.size)
    }

    @Test
    fun aListThatIsFurtherIsLeftAlone_andTheLastChapterCompletesIt() = runBlocking {
        val tracking = tracking()
        tracking.signIn("good").join()
        list[1] = TrackerEntry("PAUSED", MangaMark(9, 2), 12, 3)
        read("よつばと！", "Chapter 8")
        tracking.sendWhatIsNew()
        assertEquals(emptyList<String>(), saved)
        // Chapters numbered on beyond the end there; the volumes on the list stay.
        read("よつばと！", "Chapter 14")
        tracking.sendWhatIsNew()
        assertEquals(listOf("1 12/2 COMPLETED"), saved)
    }

    @Test
    fun aSeriesTheListCallsFinishedStaysSo_thoughAVolumeIsNewToIt() = runBlocking {
        val tracking = tracking()
        tracking.signIn("good").join()
        list[1] = TrackerEntry("COMPLETED", MangaMark(12, 0), null, null)
        store.registerStandaloneImport("よつばと！", "Vol. 2", folder.newFile(), ComicInfo(volume = "2")).let {
            store.recordProgress(it.seriesId, it.canonicalChapterKey, 9, 10, completed = true)
        }
        tracking.sendWhatIsNew()
        assertEquals(listOf("1 12/2 COMPLETED"), saved)
    }

    @Test
    fun withoutAConnectionItIsSentLater() = runBlocking {
        val tracking = tracking()
        tracking.signIn("good").join()
        read("よつばと！", "Chapter 1")
        trouble = IOException("offline")
        tracking.sendWhatIsNew()
        assertNull(tracking.notes.value.told[id("よつばと！")])
        trouble = null
        read("よつばと！", "Chapter 2")
        tracking.sendWhatIsNew()
        assertEquals(listOf("1 2/0 CURRENT"), saved)
    }

    @Test
    fun aTitleSeveralHaveIsTheReadersChoice_andASkippedOneIsNeverSent() = runBlocking {
        val tracking = tracking()
        tracking.signIn("good").join()
        read("Monster", "Chapter 5")
        tracking.sendWhatIsNew()
        assertEquals(setOf(id("Monster")), tracking.notes.value.notFound)
        assertEquals(emptyList<String>(), saved)

        tracking.choose(id("Monster"), found[2]).join()
        assertEquals(listOf("3 5/0 CURRENT"), saved)
        tracking.skip(id("Monster"))
        read("Monster", "Chapter 6")
        tracking.sendWhatIsNew()
        assertEquals(1, saved.size)
    }

    @Test
    fun volumesCountWhereNoChapterHasANumber() = runBlocking {
        val tracking = tracking()
        tracking.signIn("good").join()
        val added = store.registerStandaloneImport("よつばと！", "Vol. 2", folder.newFile(), ComicInfo(volume = "2"))
        store.markChapterStatus(added.seriesId, added.canonicalChapterKey, MangaReadStatus.COMPLETED)
        tracking.sendWhatIsNew()
        assertEquals(listOf("1 0/2 CURRENT"), saved)
    }

    @Test
    fun aRefusedSignInStopsUntilTheReaderSignsInAgain_andNothingIsLost() = runBlocking {
        val tracking = tracking()
        tracking.signIn("bad").join()
        assertEquals(MangaTracking.SignIn.REFUSED, tracking.signIn.value)
        assertNull(tracking.notes.value.name)

        tracking.signIn("good").join()
        read("よつばと！", "Chapter 1")
        trouble = SignInEndedException()
        tracking.sendWhatIsNew()
        assertTrue(tracking.notes.value.signInEnded)
        trouble = null
        tracking.signIn(" go\nod ").join()
        assertFalse(tracking.notes.value.signInEnded)
        assertEquals(listOf("1 1/0 CURRENT"), saved)

        tracking.signOut()
        read("よつばと！", "Chapter 2")
        tracking.sendWhatIsNew()
        assertEquals(1, saved.size)
        assertFalse(file.exists())
        assertNull(preferences.getString("anilist_token", null))
    }

    @Test
    fun onlyAnAnswerTheReaderAskedForSignsIn() = runBlocking {
        val tracking = tracking()
        val answer = "honmani://anilist#access_token=good&token_type=Bearer&expires_in=31536000"
        assertNull(tracking.returned(answer))
        tracking.signInOpened()
        time += 31L * 60 * 1000
        assertNull(tracking.returned(answer))

        tracking.signInOpened()
        assertNull(tracking.returned("https://example.org/#access_token=good"))
        tracking.returned(answer)!!.join()
        assertEquals("reader", tracking.notes.value.name)
        // Once only.
        assertNull(tracking.returned(answer))

        tracking.signInOpened()
        assertNull(tracking.returned("honmani://anilist?error=access_denied"))
        assertEquals(MangaTracking.SignIn.REFUSED, tracking.signIn.value)
    }

    @Test
    fun theTokenIsNotKeptReadable() = runBlocking {
        tracking().signIn("honmani://anilist#access_token=good").join()
        assertFalse(preferences.getString("anilist_token", null) == "good")
        assertFalse("good" in file.readText())
    }
}

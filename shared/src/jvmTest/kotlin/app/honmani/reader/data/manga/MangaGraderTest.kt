package app.honmani.reader.data.manga

import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.difficulty.DifficultyStore
import app.honmani.reader.data.difficulty.Lexicon
import app.honmani.reader.data.difficulty.LexiconSources
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaGraderTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun gradesAgainWithHalfAsMuchTextMoreOrOtherDictionaries() {
        assertTrue(MangaGrader.isDue(null, "v1|a#b", 1))
        assertFalse(MangaGrader.isDue("v1|a#b#20", "v1|a#b", 29))
        assertTrue(MangaGrader.isDue("v1|a#b#20", "v1|a#b", 30))
        assertTrue(MangaGrader.isDue("v1|a#b#20", "v1|other", 20))
        // One page is no reason yet to grade a single one again.
        assertFalse(MangaGrader.isDue("v1#1", "v1", 1))
    }

    @Test
    fun gradesOnlySeriesWithRecognisedText() {
        val cache = MangaOcrCache(temp.newFolder("cache"))
        val store = DifficultyStore(temp.newFolder("grades"))
        val library = MangaLibrarySnapshot(
            series = listOf(MangaSeries("read", "read"), MangaSeries("new", "new")),
            chapters = listOf(MangaChapter("read", "ch:1", "1", isDownloaded = true), MangaChapter("new", "ch:1", "1", isDownloaded = true)),
        )
        val bubble = MangaBubble("b", MangaBox(0f, 0f, 1f, 1f), "猫がいる")
        repeat(3) { cache.put("read", "ch:1", MangaPageOcr(it, 10, 10, List(40) { bubble }, MangaOcrSource.LOCAL_MANGA_OCR)) }
        val dictionary = DictionaryEntity(title = "d", revision = "1", formatVersion = 3, importedAt = 0)
        val grader = MangaGrader(
            store, cache, { library },
            sources = { LexiconSources(listOf(dictionary), dictionary) },
            lexicon = { Lexicon.Builder().add("猫", 0, 100).add("が", 0, 1).add("いる", 0, 5).build() },
        )
        runBlocking {
            assertEquals(1, grader.gradeAll())
            assertEquals(0, grader.gradeAll())
        }
        assertEquals(setOf("read"), store.grades.value.keys)
        assertEquals(3, MangaGrader.pagesOf(store.grades.value.getValue("read")))
    }
}

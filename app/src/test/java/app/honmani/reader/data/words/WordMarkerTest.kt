package app.honmani.reader.data.words

import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.difficulty.Lexicon
import app.honmani.reader.data.difficulty.LexiconSources
import app.honmani.reader.lookup.WordClass
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordMarkerTest {
    @Test
    fun staleRequestIsSkippedWithoutBuildingAnything() {
        var sourcesAsked = 0
        val marker = WordMarker(
            sources = { sourcesAsked++; null },
            lexicon = { error("not needed") },
            knowledge = { error("not needed") },
        )
        runBlocking {
            assertNull(marker.mark(listOf("本"), WordMarksMode.entries.first(), isStale = { true }))
        }
        assertEquals(0, sourcesAsked)
    }

    @Test
    fun knowsWhereAWordBegins_onceItIsReady() = runBlocking {
        val dictionary = DictionaryEntity(id = 1, title = "words", revision = "1", formatVersion = 3, importedAt = 0)
        val lexicon = Lexicon.Builder().add("大学", 0, 300).add("へ", 0, 5).add("行く", WordClass.V5, 40).build()
        val marker = WordMarker(
            sources = { LexiconSources(listOf(dictionary), dictionary) },
            lexicon = { lexicon },
            knowledge = { WordKnowledge.EMPTY },
        )
        // A tap doesn't wait for the splitter.
        assertNull(marker.wordStart("大学へ行って", 1))
        marker.mark(listOf("本"), WordMarksMode.LEARNING)
        assertEquals(listOf(null, 0, null, null, 3, 3), "大学へ行って".indices.map { marker.wordStart("大学へ行って", it) })
        // Nobody knows メロス: most likely a name, and one word all the same.
        assertEquals(0, marker.wordStart("メロス", 1))
        assertNull(marker.wordStart("猫又", 1))
    }

    @Test
    fun knowsWhereWordsEnd_onceItIsPrepared() = runBlocking {
        val dictionary = DictionaryEntity(id = 1, title = "words", revision = "1", formatVersion = 3, importedAt = 0)
        val lexicon = Lexicon.Builder().add("大学", 0, 300).add("へ", 0, 5).add("行く", WordClass.V5, 40).build()
        val marker = WordMarker(
            sources = { LexiconSources(listOf(dictionary), dictionary) },
            lexicon = { lexicon },
            knowledge = { WordKnowledge.EMPTY },
        )
        assertEquals(emptyList<Int>(), marker.wordEnds("大学へ"))
        marker.prepare()
        assertEquals(listOf(2, 3), marker.wordEnds("大学へ"))
    }

    @Test
    fun freshRequestAsksForSources() {
        var sourcesAsked = 0
        val marker = WordMarker(
            sources = { sourcesAsked++; null },
            lexicon = { error("not needed") },
            knowledge = { error("not needed") },
        )
        runBlocking {
            assertNull(marker.mark(listOf("本"), WordMarksMode.entries.first()))
        }
        assertEquals(1, sourcesAsked)
    }
}

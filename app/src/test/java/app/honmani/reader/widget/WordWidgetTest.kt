package app.honmani.reader.widget

import androidx.datastore.preferences.core.mutablePreferencesOf
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.widget.WordWidget.Companion.tapped
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordWidgetTest {
    private fun word(expression: String, reading: String = "よみ", gloss: String = "meaning") = WordEntity(
        expression = expression,
        reading = reading,
        gloss = gloss,
        lookupCount = 1,
        firstLookedUpAt = 0,
        lastLookedUpAt = 0,
        rankKey = 0.0,
        lastSentence = "",
        lastSurfaceStart = 0,
        lastSurfaceEnd = 0,
    )

    @Test
    fun eachDayHasItsOwnOrderOfTheSameWords() = runTest {
        val learning = List(60) { word("語$it") }
        val today = WidgetWord.ofDay(learning, day = 100)

        assertEquals(today, WidgetWord.ofDay(learning, day = 100))
        assertNotEquals(today, WidgetWord.ofDay(learning, day = 101))
        assertEquals(learning.take(WidgetWord.WORDS).map { it.expression }.toSet(), today.map { it.expression }.toSet())
    }

    @Test
    fun aWordWithoutAMeaningIsNoQuestion_andKanaNeedsNoReading() = runTest {
        assertTrue(WidgetWord.ofDay(listOf(word("語", gloss = "")), day = 1).isEmpty())
        assertEquals(listOf(WidgetWord("ねこ", "", "cat")), WidgetWord.ofDay(listOf(word("ねこ", "ねこ", "cat")), day = 1))
    }

    @Test
    fun aSentenceFromAHiddenBookStaysOffTheHomeScreen() = runTest {
        val word = word("猫").copy(lastSentence = "のそばに猫がいる。", lastSurfaceStart = 4, lastSurfaceEnd = 5)
        assertEquals("のそばに猫がいる。", WidgetWord.ofDay(listOf(word), day = 1).single().sentence)
        assertEquals("", WidgetWord.ofDay(listOf(word), day = 1) { true }.single().sentence)

        fun lookup(book: Long?) = WordLookupEntity(wordId = 1, surface = "猫", sentence = "", surfaceStart = 0, surfaceEnd = 1, bookId = book, lookedUpAt = 0)
        assertEquals(false, WidgetWord.isPrivate(lookup(7), shown = setOf(7)))
        assertEquals("manga and other apps have no book", false, WidgetWord.isPrivate(lookup(null), shown = setOf(7)))
        assertEquals("hidden, deleted or not back after a restore", true, WidgetWord.isPrivate(lookup(8), shown = setOf(7)))
    }

    @Test
    fun aLongSentenceIsCutAroundTheWord() {
        assertEquals("のそばに猫がいる。", WidgetWord.around("のそばに猫がいる。", 4, 5))
        assertEquals("", WidgetWord.around("猫。", 0, 1))
        val long = "あ".repeat(40) + "猫" + "い".repeat(40)
        val cut = WidgetWord.around(long, 40, 41)
        assertTrue(cut.startsWith("…") && cut.endsWith("…") && "猫" in cut && cut.length == 26)
        assertTrue(WidgetWord.around(long, 0, 1).startsWith("あ"))
        assertTrue(WidgetWord.around(long, 80, 81).endsWith("い"))
    }

    @Test
    fun aTapShowsTheAnswer_theNextOneAnotherWord_aNewDayStartsAnew() {
        val state = mutablePreferencesOf()
        fun shown() = state[WordWidget.STEP] to state[WordWidget.OPEN]
        state.tapped(day = 5)
        assertEquals(0 to true, shown())
        state.tapped(day = 5)
        assertEquals(1 to false, shown())
        state.tapped(day = 5)
        assertEquals(1 to true, shown())
        state.tapped(day = 6)
        assertEquals(0 to true, shown())
        // Yesterday's word still stood there: the tap brings today's question, not the answer to a word never asked.
        state.tapped(day = 7, shown = 6)
        assertEquals(0 to false, shown())
        state.tapped(day = 7)
        assertEquals(0 to true, shown())
    }
}

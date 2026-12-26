package app.honmani.reader.widget

import androidx.datastore.preferences.core.mutablePreferencesOf
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.widget.WordWidget.Companion.tapped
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
    fun eachDayHasItsOwnOrderOfTheSameWords() {
        val learning = List(60) { word("語$it") }
        val today = WidgetWord.ofDay(learning, day = 100)

        assertEquals(today, WidgetWord.ofDay(learning, day = 100))
        assertNotEquals(today, WidgetWord.ofDay(learning, day = 101))
        assertEquals(learning.take(WidgetWord.WORDS).map { it.expression }.toSet(), today.map { it.expression }.toSet())
    }

    @Test
    fun aWordWithoutAMeaningIsNoQuestion_andKanaNeedsNoReading() {
        assertTrue(WidgetWord.ofDay(listOf(word("語", gloss = "")), day = 1).isEmpty())
        assertEquals(listOf(WidgetWord("ねこ", "", "cat")), WidgetWord.ofDay(listOf(word("ねこ", "ねこ", "cat")), day = 1))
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
    }
}

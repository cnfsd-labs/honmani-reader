package app.honmani.reader.lookup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnknownNameTest {
    private val words = listOf("藤", "大", "病院", "病", "食べる", "食べ", "新", "三", "人")

    private fun at(text: String, index: Int) = runBlocking {
        UnknownName.at(text, index) { rest -> words.filter(rest::startsWith).maxOfOrNull { it.length } ?: 0 }
    }

    @Test
    fun kanjiNoDictionaryJoins_areAName() {
        assertEquals("斉藤", at("眠そうだな斉藤……", 6))
        assertEquals("斉藤", at("斉藤", 0))
    }

    @Test
    fun wordsAreNone() {
        assertNull(at("大病院", 0))
        assertNull(at("新食べる", 0))
        assertNull(at("三人", 0))
        assertNull(at("藤", 0))
        assertNull(at("はい", 1))
    }
}

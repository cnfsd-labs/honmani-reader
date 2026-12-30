package app.honmani.reader.ui.reader

import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.Glossary
import app.honmani.reader.data.dictionary.TermEntity
import app.honmani.reader.lookup.LookupEntry
import app.honmani.reader.lookup.LookupResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WholeWordTest {
    /** What is looked up first for a tap at [index] of a sentence whose words begin at [starts]. */
    private fun lookedUp(sentence: String, index: Int, starts: List<Int>): String? = runBlocking {
        var first: String? = null
        val words = WholeWord(
            wordStart = { _, at -> starts.last { it <= at }.takeIf { it != at } },
            lookup = { text, _ ->
                first = first ?: text
                LookupResult(emptyList())
            },
        )
        words.of(TapLookup(sentence.substring(index), sentence, index))
        first
    }

    @Test
    fun aSignThatDrawsOutAWordIsNotLookedUpByItself() {
        assertEquals("すごいー", lookedUp("すごいー", 3, listOf(0)))
        assertEquals("the word before is a single letter", "えーと", lookedUp("えーと", 1, listOf(0, 1)))
        assertEquals("nothing before it", null, lookedUp("…ーあ", 1, listOf(0, 1)))
    }

    @Test
    fun aTapInsideASpokenWordMeansTheWord() {
        assertEquals("いちんちじゅう", lookedUp("木はいちんちじゅう", 5, listOf(0, 1, 2, 4, 5)))
    }

    /** The text a tap at [index] of [sentence] shows, when the dictionary knows only [written], read [kana]; null: the tapped character's own. */
    private fun shown(sentence: String, index: Int, wordStart: Int, kana: String, written: String): String? = runBlocking {
        val entry = LookupEntry(
            TermEntity(dictionaryId = 1, expression = written, reading = "", definitionTags = null, rules = "", score = 0.0, glossary = Glossary.plain("[]"), sequence = null, termTags = null),
            DictionaryEntity(title = "d", revision = "1", formatVersion = 3, importedAt = 0),
            source = kana,
            inflections = emptyList(),
            matchedExpression = false,
        )
        WholeWord(wordStart = { _, _ -> wordStart }, lookup = { text, _ -> LookupResult(if (text.startsWith(kana)) listOf(entry) else emptyList()) })
            .of(TapLookup(sentence.substring(index), sentence, index))?.first?.text
    }

    @Test
    fun aTapOnTheSecondOfTwoKanjiTakesTheWordOfBoth() = runBlocking {
        fun entry(word: String) = LookupEntry(
            TermEntity(dictionaryId = 1, expression = word, reading = "", definitionTags = null, rules = "", score = 0.0, glossary = Glossary.plain("[]"), sequence = null, termTags = null),
            DictionaryEntity(title = "d", revision = "1", formatVersion = 3, importedAt = 0), source = word, inflections = emptyList(), matchedExpression = true,
        )
        val known = listOf("小鳥", "鳥", "本", "人", "人気", "本人")
        val words = WholeWord(wordStart = { _, _ -> null }, lookup = { text, _ -> LookupResult(known.filter(text::startsWith).sortedByDescending { it.length }.map(::entry)) })
        suspend fun shown(sentence: String, index: Int) = words.of(TapLookup(sentence.substring(index), sentence, index))?.first?.text
        assertEquals("小鳥は", shown("の小鳥は", 2))
        assertEquals("a longer word of its own", null, shown("の本人気は", 2))
        assertEquals("no word of both", null, shown("の大鳥は", 2))
    }

    @Test
    fun aTapOnANumberWithItsCounterTakesBoth_orTheCounterAlone() = runBlocking {
        fun entry(source: String, word: String) = LookupEntry(
            TermEntity(dictionaryId = 1, expression = word, reading = "", definitionTags = null, rules = "", score = 0.0, glossary = Glossary.plain("[]"), sequence = null, termTags = null),
            DictionaryEntity(title = "d", revision = "1", formatVersion = 3, importedAt = 0), source = source, inflections = emptyList(), matchedExpression = true,
        )
        val known = listOf("20歳" to "二十歳", "歳" to "歳", "時間" to "時間", "3時" to "三時", "1週間" to "一週間", "週間" to "週間", "時" to "時")
        val words = WholeWord(wordStart = { _, _ -> null }, lookup = { text, _ -> LookupResult(known.filter { text.startsWith(it.first) }.map { entry(it.first, it.second) }) })
        suspend fun shown(sentence: String, index: Int) = words.of(TapLookup(sentence.substring(index), sentence, index))?.let { (tap, result) -> tap.sentenceOffset to result.entries.first().term.expression }
        for (index in 1..3) assertEquals("$index", 1 to "二十歳", shown("は20歳だ", index))
        assertEquals("a digit of a number no dictionary has", 3 to "歳", shown("は37歳だ", 2))
        assertEquals("its counter is looked up as it was tapped", null, shown("は37歳だ", 3))
        assertEquals("no counter", null, shown("は37の", 1))
        for (index in 1..3) assertEquals("no 三時 with a gap: $index", 2 to "時間", shown("は3時間だ", index))
        assertEquals("a word with its number stays whole", 1 to "一週間", shown("は1週間だ", 3))
        assertEquals("three o'clock", 1 to "三時", shown("は3時に", 1))
    }

    @Test
    fun aTapInsideANameIsTheNameAndNoWordThatSoundsLikeItsEnd() {
        assertEquals("トムさんは", shown("トムさんは", 1, 0, "ム", "蒸す"))
        assertEquals("a katakana word of its own stays", null, shown("トムバスは", 2, 0, "バス", "バス"))
        assertEquals("not after hiragana", null, shown("おムは", 1, 0, "ム", "蒸す"))
    }
}

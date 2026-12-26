package app.honmani.reader.data.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EarlierMeetingTest {
    private fun lookup(sentence: String, word: String, origin: LookupOrigin = LookupOrigin.READER, at: Long = 0) = WordLookupEntity(
        wordId = 1, surface = word, sentence = sentence, surfaceStart = sentence.indexOf(word),
        surfaceEnd = sentence.indexOf(word) + word.length, bookTitle = "本", lookedUpAt = at, origin = origin,
    )

    @Test
    fun theLatestOtherSentenceIsShown() {
        val lookups = listOf(lookup("今の猫だ。", "猫", at = 3), lookup("前の猫だ。", "猫", at = 2), lookup("昔の猫だ。", "猫", at = 1))
        val met = EarlierMeeting.of(lookups, "今の猫だ。")!!
        assertEquals("前の猫だ。", met.sentence)
        assertEquals("猫", met.sentence.substring(met.start, met.end))
        assertEquals(2, met.metAt)
    }

    @Test
    fun aWordMetOnlyHereShowsNothing() {
        assertNull(EarlierMeeting.of(listOf(lookup("今の猫だ。", "猫")), " 今の猫だ。\n"))
        assertNull(EarlierMeeting.of(emptyList(), "今の猫だ。"))
    }

    @Test
    fun searchesAndSingleWordsAreNoMeetings() {
        val lookups = listOf(lookup("猫を探す。", "猫", LookupOrigin.SEARCH), lookup("猫", "猫"))
        assertNull(EarlierMeeting.of(lookups, "今の猫だ。"))
    }

    @Test
    fun aLongSentenceIsCutAroundTheWord() {
        val met = EarlierMeeting.of(listOf(lookup("あ".repeat(100) + "猫" + "い".repeat(100), "猫")), "今の猫だ。")!!
        assertEquals("猫", met.sentence.substring(met.start, met.end))
        assertTrue(met.sentence.startsWith("…") && met.sentence.endsWith("…"))
        assertEquals(EarlierMeeting.MAX_SHOWN + 2, met.sentence.length)
    }
}

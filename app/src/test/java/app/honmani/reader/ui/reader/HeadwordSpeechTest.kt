package app.honmani.reader.ui.reader

import app.honmani.reader.lookup.RubySegment
import org.junit.Assert.assertEquals
import org.junit.Test

class HeadwordSpeechTest {
    @Test
    fun theHeadwordIsSpokenWithItsReading() {
        assertEquals("食べる, たべる", headwordSpeech(listOf(RubySegment("食", "た"), RubySegment("べる"))))
        assertEquals("今日, きょう", headwordSpeech(listOf(RubySegment("今日", "きょう"))))
    }

    @Test
    fun aKanaHeadwordIsSpokenOnce() {
        assertEquals("ねこ", headwordSpeech(listOf(RubySegment("ねこ"))))
        assertEquals("", headwordSpeech(emptyList()))
    }
}

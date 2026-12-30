package app.honmani.reader.ui.reader

import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.data.library.bookFileName
import app.honmani.reader.data.sync.SectionStarts
import app.honmani.reader.data.words.WordMarksMode
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageMessagesTest {
    @Test
    fun aHighlightNamesTheTapItBelongsTo() {
        assertEquals(
            """{"type":"highlight","length":3,"color":"#112233","tap":7,"fromRubyBase":true,"learning":false,"back":0}""",
            highlightMessage(3, "#112233", tapNumber = 7, fromRubyBase = true),
        )
    }

    @Test
    fun marksWithoutAnyWordStillAnswerTheRequest() {
        val request = BridgeMessage.Marks(requestId = 5, mode = WordMarksMode.NEW, blocks = listOf(BridgeMessage.MarksBlock(1, "猫")))
        assertEquals("""{"type":"marks","requestId":5,"color":"#112233","blocks":[]}""", marksReply(request, emptyList(), "#112233"))
    }

    @Test
    fun highlightsComeWithWhereEachDocumentBegins() {
        val highlight = HighlightEntity(id = 3, contentHash = "h", start = 10, end = 14, text = "猫", color = 2, total = 40, createdAt = 0)
        assertEquals(
            """{"type":"highlights","bookId":7,"sections":[["ttu-a",0],["ttu-b",12]],"total":40,""" +
                """"items":[{"id":3,"start":10,"end":14,"color":2},{"id":4,"start":20,"end":21,"color":0,"note":true}]}""",
            highlightsMessage(7, SectionStarts(linkedMapOf("ttu-a" to 0, "ttu-b" to 12), 40), listOf(highlight, highlight.copy(id = 4, start = 20, end = 21, color = 0, note = "n"))),
        )
    }

    @Test
    fun theSentenceContextIsReadAlsoWhenItIsAJsonStringInAString() {
        val json = """{"before":["「はい」","after"],"sentence":"猫\n\"です\"。","after":["次。"]}"""
        val expected = AiSentenceContext("猫\n\"です\"。", listOf("「はい」", "after"), listOf("次。"))
        assertEquals(expected, parseAiSentenceContext(json))
        assertEquals(expected, parseAiSentenceContext(Json.encodeToString(json)))
    }

    @Test
    fun noSentenceContextWithoutASentence() {
        for (raw in listOf("null", "\"null\"", "", "{}", "[1]", "{oops")) assertNull(parseAiSentenceContext(raw))
    }

    @Test
    fun aTitleBecomesASafeFileName() {
        assertEquals("a_b_c_.epub", bookFileName("a/b:c?", BookFormat.EPUB))
        assertEquals("a_b.txt", bookFileName("a\\b", BookFormat.TXT))
        assertEquals("book.epub", bookFileName(" ", BookFormat.EPUB))
    }
}

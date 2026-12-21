package app.honmani.reader.ui.reader

import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.bookFileName
import app.honmani.reader.data.words.WordMarksMode
import org.junit.Assert.assertEquals
import org.junit.Test

class PageMessagesTest {
    @Test
    fun aHighlightNamesTheTapItBelongsTo() {
        assertEquals(
            """{"type":"highlight","length":3,"color":"#112233","tap":7,"fromRubyBase":true,"learning":false}""",
            highlightMessage(3, "#112233", tapNumber = 7, fromRubyBase = true),
        )
    }

    @Test
    fun marksWithoutAnyWordStillAnswerTheRequest() {
        val request = BridgeMessage.Marks(requestId = 5, mode = WordMarksMode.NEW, blocks = listOf(BridgeMessage.MarksBlock(1, "猫")))
        assertEquals("""{"type":"marks","requestId":5,"color":"#112233","blocks":[]}""", marksReply(request, emptyList(), "#112233"))
    }

    @Test
    fun aTitleBecomesASafeFileName() {
        assertEquals("a_b_c_.epub", bookFileName("a/b:c?", BookFormat.EPUB))
        assertEquals("a_b.txt", bookFileName("a\\b", BookFormat.TXT))
        assertEquals("book.epub", bookFileName(" ", BookFormat.EPUB))
    }
}

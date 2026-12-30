package app.honmani.reader.ui.reader

import app.honmani.reader.data.library.HIGHLIGHT_TEXT_MAX
import app.honmani.reader.data.library.HighlightEntity

/**
 * The plain text of highlights for the share sheet (Android) or the clipboard (desktop): each passage in 「」, then the book's title
 * after a dash (once at the end when several are shared, separated by blank lines). A passage
 * kept only in part (see [HIGHLIGHT_TEXT_MAX]) ends in "…"; the reader's note stands under it.
 */
object HighlightShareText {
    fun one(highlight: HighlightEntity, title: String?): String = all(listOf(highlight), title)

    fun all(highlights: List<HighlightEntity>, title: String?): String {
        val quotes = highlights.map { listOfNotNull(quote(it.text), it.note.trim().ifEmpty { null }).joinToString("\n") }
        val source = title?.trim()?.takeIf { it.isNotEmpty() }?.let { "— $it" }
        return (quotes + listOfNotNull(source)).joinToString(if (highlights.size > 1) "\n\n" else "\n")
    }

    private fun quote(text: String): String {
        val passage = text.trim()
        return if (text.length >= HIGHLIGHT_TEXT_MAX) "「$passage…」" else "「$passage」"
    }
}

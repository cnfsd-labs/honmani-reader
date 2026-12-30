package app.honmani.reader.ui.reader

import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.data.sync.SectionStarts
import app.honmani.reader.data.words.WordMark
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The page forgets its word marks and asks for them again (`word-marks.js`). */
const val MARKS_RESET_MESSAGE = """{"type":"marks.reset"}"""

/** Takes the looked-up word's mark away (`tap-bridge.js`). */
const val CLEAR_HIGHLIGHT_MESSAGE = """{"type":"clear"}"""

/** Marks [length] characters from tap [tapNumber] (from [back] characters before it) in [color] (`#RRGGBB`), as `tap-bridge.js` reads it. */
fun highlightMessage(length: Int, color: String, tapNumber: Int, fromRubyBase: Boolean = false, learning: Boolean = false, back: Int = 0): String =
    """{"type":"highlight","length":$length,"color":"$color","tap":$tapNumber,"fromRubyBase":$fromRubyBase,"learning":$learning,"back":$back}"""

/** The answer to a [BridgeMessage.Marks] request, as `word-marks.js` reads it. */
fun marksReply(request: BridgeMessage.Marks, marks: List<List<WordMark>>, color: String): String =
    buildJsonObject {
        put("type", "marks")
        put("requestId", request.requestId)
        put("color", color)
        putJsonArray("blocks") {
            request.blocks.zip(marks) { block, found ->
                addJsonObject {
                    put("id", block.id)
                    putJsonArray("marks") {
                        for (mark in found) {
                            addJsonArray {
                                add(mark.start)
                                add(mark.length)
                                add(mark.kind.ordinal)
                            }
                        }
                    }
                }
            }
        }
    }.toString()

/**
 * What the page needs to draw a book's highlights (`highlights.js`): where each of its documents
 * begins, and the highlights as positions in the book. The page ignores an answer for another book.
 */
fun highlightsMessage(bookId: Long, sections: SectionStarts, highlights: List<HighlightEntity>): String =
    buildJsonObject {
        put("type", "highlights")
        put("bookId", bookId)
        putJsonArray("sections") {
            for ((id, start) in sections.starts) addJsonArray { add(id); add(start) }
        }
        put("total", sections.total)
        putJsonArray("items") {
            for (highlight in highlights) {
                addJsonObject {
                    put("id", highlight.id)
                    put("start", highlight.start)
                    put("end", highlight.end)
                    put("color", highlight.color)
                    if (highlight.note.isNotBlank()) put("note", true)
                }
            }
        }
    }.toString()

/** The sentence around the last tap as `honmaniTapBridge.getContext` gives it; null without one. */
fun parseAiSentenceContext(raw: String): AiSentenceContext? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed == "null" || trimmed == "\"null\"") return null
    return runCatching {
        val parsed = Json.parseToJsonElement(trimmed)
        val obj: JsonObject = when (parsed) {
            is JsonObject -> parsed
            is JsonPrimitive -> Json.parseToJsonElement(parsed.content).jsonObject
            else -> return@runCatching null
        }
        val sentence = obj["sentence"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (sentence.isEmpty()) return@runCatching null
        val before = obj["before"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }.orEmpty()
        val after = obj["after"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }.orEmpty()
        AiSentenceContext(
            selectedSentence = sentence,
            beforeSentences = before,
            afterSentences = after,
        )
    }.getOrNull()
}

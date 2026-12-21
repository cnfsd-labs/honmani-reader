package app.honmani.reader.ui.reader

import app.honmani.reader.data.words.WordMark
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** The page forgets its word marks and asks for them again (`word-marks.js`). */
const val MARKS_RESET_MESSAGE = """{"type":"marks.reset"}"""

/** Takes the looked-up word's mark away (`tap-bridge.js`). */
const val CLEAR_HIGHLIGHT_MESSAGE = """{"type":"clear"}"""

/** Marks [length] characters from tap [tapNumber] in [color] (`#RRGGBB`), as `tap-bridge.js` reads it. */
fun highlightMessage(length: Int, color: String, tapNumber: Int, fromRubyBase: Boolean = false, learning: Boolean = false): String =
    """{"type":"highlight","length":$length,"color":"$color","tap":$tapNumber,"fromRubyBase":$fromRubyBase,"learning":$learning}"""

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

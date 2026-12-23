package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.OnnxTensorValue
import app.honmani.reader.data.ocr.RgbImage
import kotlin.math.ceil
import kotlin.math.round

/**
 * Reads the text of a speech bubble with CharSpot (`manga-ocr-charspot`, base, 8 bits): one model that finds every
 * character, drops furigana and puts the characters in reading order.
 *
 * Preparing the picture follows `manga_ocr_charspot/core.py` of https://github.com/muscgab/manga-ocr-charspot
 * (Apache-2.0). Safe to call from several threads at once.
 */
class MangaOcrRecognizer(
    private val session: OnnxSession,
    private val vocab: List<String> = MangaOcrModelCatalog.loadVocab(),
) {
    /** The text of a bubble and the place of each of its characters, in shares of the picture's width and height. */
    data class Reading(val text: String, val characters: List<MangaBox>)

    /** Recognizes Japanese text inside a cropped speech bubble [crop]; empty if there is none. */
    fun recognize(crop: RgbImage): String = read(crop).text

    /** As [recognize], with the places of the characters. */
    fun read(crop: RgbImage): Reading {
        val input = preprocess(crop)
        val outputs = session.run(mapOf((session.inputNames.firstOrNull() ?: "img") to input))
        val ids = (outputs["ids"] as? OnnxTensorValue.LongTensor)?.data ?: return NOTHING
        val order = (outputs["order"] as? OnnxTensorValue.LongTensor)?.data ?: return NOTHING
        val boxes = (outputs["boxes"] as? OnnxTensorValue.FloatTensor)?.data ?: FloatArray(0)
        val (width, height) = resizedSize(crop)
        return decode(ids, order, vocab) { i ->
            if (4 * i + 3 >= boxes.size) return@decode MangaBox(0f, 0f, 1f, 1f)
            MangaBox.fromPixelRect(boxes[4 * i], boxes[4 * i + 1], boxes[4 * i + 2], boxes[4 * i + 3], width, height)
        }
    }

    companion object {
        private val NOTHING = Reading("", emptyList())

        /** Sides are multiples of this many pixels. */
        const val CELL = 16

        /** The largest picture the model takes, in cells. */
        const val MAX_CELLS = 256
        private const val PATCH = 14

        /** "!?" and the like are one character for the model, listed after the vocabulary. */
        private val MARKS: List<String> = buildList {
            for (a in "!?") for (b in "!?") add("$a$b")
            for (a in "!?") for (b in "!?") for (c in "!?") add("$a$b$c")
        }

        /** The vocabulary, one entry for "nothing", then [MARKS]. */
        private const val MARKS_START = MangaOcrModelCatalog.EXPECTED_VOCAB_SIZE + 1

        /** The biggest scale at which the picture fits into [MAX_CELLS], and its size in cells: scale, rows, columns. */
        internal fun grid(height: Int, width: Int): Triple<Double, Int, Int> {
            var low = 1e-4
            var high = 1000.0
            repeat(60) {
                val middle = (low + high) / 2
                if (ceil(height * middle / PATCH) * ceil(width * middle / PATCH) <= MAX_CELLS) low = middle else high = middle
            }
            return Triple(low * CELL / PATCH, ceil(height * low / PATCH).toInt(), ceil(width * low / PATCH).toInt())
        }

        /** Width and height of [crop] in the picture the model gets, without the filling. */
        private fun resizedSize(crop: RgbImage): Pair<Int, Int> {
            val (scale, rows, columns) = grid(crop.height, crop.width)
            return round(crop.width * scale).toInt().coerceIn(1, columns * CELL) to
                round(crop.height * scale).toInt().coerceIn(1, rows * CELL)
        }

        /** Resizes [crop] with its proportions kept and fills up to whole cells with the border's colour: `[1, 3, H, W]`, 0 to 255. */
        fun preprocess(crop: RgbImage): OnnxTensorValue.FloatTensor {
            val (_, rows, columns) = grid(crop.height, crop.width)
            val height = rows * CELL
            val width = columns * CELL
            val (smallWidth, smallHeight) = resizedSize(crop)
            val small = crop.resizeBicubic(smallWidth, smallHeight)
            val background = borderColour(small)
            val plane = width * height
            val data = FloatArray(3 * plane)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val pixel = if (y < small.height && x < small.width) small.rgb[y * small.width + x] else background
                    val at = y * width + x
                    data[at] = ((pixel ushr 16) and 0xFF).toFloat()
                    data[plane + at] = ((pixel ushr 8) and 0xFF).toFloat()
                    data[2 * plane + at] = (pixel and 0xFF).toFloat()
                }
            }
            return OnnxTensorValue.FloatTensor(data, longArrayOf(1L, 3L, height.toLong(), width.toLong()))
        }

        /** The median of the outermost pixels, for each colour. */
        internal fun borderColour(image: RgbImage): Int {
            val w = image.width
            val h = image.height
            val border = IntArray(2 * (w + h))
            for (x in 0 until w) {
                border[x] = image.rgb[x]
                border[w + x] = image.rgb[(h - 1) * w + x]
            }
            for (y in 0 until h) {
                border[2 * w + y] = image.rgb[y * w]
                border[2 * w + h + y] = image.rgb[y * w + w - 1]
            }
            fun median(shift: Int): Int {
                val sorted = IntArray(border.size) { (border[it] ushr shift) and 0xFF }.apply { sort() }
                return (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
            }
            return (median(16) shl 16) or (median(8) shl 8) or median(0)
        }

        /** The characters [ids] in reading [order], each with its [boxOf]. */
        internal fun decode(ids: LongArray, order: LongArray, vocab: List<String>, boxOf: (Int) -> MangaBox): Reading {
            val raw = StringBuilder(order.size)
            val boxes = ArrayList<MangaBox>(order.size)
            for (position in order) {
                val id = ids.getOrNull(position.toInt())?.toInt() ?: continue
                val text = vocab.getOrNull(id) ?: MARKS.getOrNull(id - MARKS_START) ?: continue
                raw.append(text)
                val box = boxOf(position.toInt())
                repeat(text.length) { boxes += box }
            }
            return postProcess(raw.toString(), boxes)
        }

        /** The model writes marks narrow, whatever the page has: Japanese text gets the wide ones back, and no spaces. */
        fun postProcess(text: String, boxes: List<MangaBox>): Reading {
            val japanese = text.any(::isJapanese)
            val first = text.indexOfFirst { !it.isWhitespace() }
            val last = text.indexOfLast { !it.isWhitespace() }
            val kept = text.indices.filter { if (japanese) !text[it].isWhitespace() else it in first..last }
            return Reading(
                text = kept.map { if (japanese) WIDE[text[it]] ?: text[it] else text[it] }.joinToString(""),
                characters = kept.map { boxes[it] },
            )
        }

        private val WIDE = mapOf('!' to '！', '?' to '？', '(' to '（', ')' to '）')

        private fun isJapanese(ch: Char): Boolean = ch in '\u3040'..'\u30FF' || ch in '\u3400'..'\u9FFF' || ch in '\uF900'..'\uFAFF'
    }
}

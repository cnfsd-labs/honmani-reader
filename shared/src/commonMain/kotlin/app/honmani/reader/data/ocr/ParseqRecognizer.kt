package app.honmani.reader.data.ocr

import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * 3-tier NDLOCR-Lite v2 PARSeq text recognizer cascading across the 30-, 50-, and 100-character
 * ONNX models (`24x256`, `24x384`, `24x768`).
 */
class ParseqRecognizer(
    private val session30: OnnxSession,
    private val session50: OnnxSession,
    private val session100: OnnxSession,
    private val charset: List<String> = OcrModelCatalog.charsetLoader(),
) : AutoCloseable {

    /**
     * Recognizes a single line [crop] using DEIM's [predCharCount] tier hint:
     * - `3` -> try 30-char model, promote to 50 if length >= 25 (and 100 if >= 45)
     * - `2` -> try 50-char model, promote to 100 if length >= 45
     * - else -> run 100-char model (splitting wide horizontal lines in half if length >= 98)
     */
    fun recognizeLine(crop: RgbImage, predCharCount: Int = 100): String {
        if (crop.height > crop.width * PIECE_ASPECT) readWithNumbers(crop, predCharCount)?.let { return it }
        return recognizePlain(crop, predCharCount)
    }

    /** A column with upright numbers: these and the text between them read one by one; null if there are none. */
    private fun readWithNumbers(column: RgbImage, predCharCount: Int): String? {
        val out = StringBuilder()
        val line = UprightNumbers.find(column)
        var read = 0
        fun textUntil(end: Int) {
            val inked = line.inked(read until end) ?: return
            if (inked.count() > line.size * ONE_CHARACTER) {
                // A short piece needs only the model for short lines, which hands on what is longer than it looked.
                val tier = if (end - read < line.size * SHORT_PIECE) TIER_30 else predCharCount
                out.append(recognizePlain(column.crop(0, read, column.width, end - read), tier))
            } else {
                // A single character is read as it stands, not turned as a column is.
                val top = maxOf(read, inked.first - line.size / 4)
                val bottom = minOf(end, inked.last + 1 + line.size / 4)
                out.append(run30(column.crop(0, top, column.width, bottom - top), upright = true).text)
            }
        }
        for (place in line.places) {
            val margin = maxOf(2, place.rows.count() / 6)
            val top = maxOf(0, place.rows.first - margin)
            val bottom = minOf(column.height, place.rows.last + 1 + margin)
            val number = run30(column.crop(0, top, column.width, bottom - top), upright = true)
            val sure = number.leastSure >= SURE_NUMBER && number.text.length in place.digits..4 && number.text.all { it in '0'..'9' } &&
                // Three strokes are 川.
                !(number.text.length > 2 && number.text.all { it == '1' })
            if (!sure) continue
            textUntil(place.rows.first)
            out.append(number.text)
            read = place.rows.last + 1
        }
        if (read == 0) return null
        textUntil(column.height)
        return out.toString()
    }

    private fun recognizePlain(crop: RgbImage, predCharCount: Int): String {
        return when (predCharCount) {
            TIER_30 -> {
                val res30 = runTier(session30, WIDTH_30, crop)
                if (res30.length < PROMOTE_30_THRESHOLD) {
                    res30
                } else {
                    val res50 = runTier(session50, WIDTH_50, crop)
                    if (res50.length < PROMOTE_50_THRESHOLD) {
                        res50
                    } else {
                        recognizeLongLine(crop)
                    }
                }
            }
            TIER_50 -> {
                val res50 = runTier(session50, WIDTH_50, crop)
                if (res50.length < PROMOTE_50_THRESHOLD) {
                    res50
                } else {
                    recognizeLongLine(crop)
                }
            }
            else -> recognizeLongLine(crop)
        }
    }

    /**
     * Recognizes an arbitrary text crop without a DEIM character-count hint (e.g. manga speech
     * bubbles), picking the initial cascade tier from the crop's aspect ratio.
     */
    fun recognizeCrop(crop: RgbImage): String {
        val longSide = maxOf(crop.width, crop.height).toFloat()
        val shortSide = minOf(crop.width, crop.height).coerceAtLeast(1).toFloat()
        val aspect = longSide / shortSide
        val estimatedTier = when {
            aspect <= 8f -> TIER_30
            aspect <= 20f -> TIER_50
            else -> TIER_100
        }
        return recognizeLine(crop, estimatedTier)
    }

    private fun recognizeLongLine(crop: RgbImage): String {
        val full = runTier(session100, WIDTH_100, crop)
        if (full.length >= SPLIT_100_THRESHOLD && crop.height < crop.width && crop.width >= 8) {
            val mid = crop.width / 2
            val overlap = minOf((crop.width * 0.02f).roundToInt().coerceAtLeast(2), crop.height / 2, mid / 2)
            val leftCrop = crop.crop(0, 0, (mid + overlap).coerceAtMost(crop.width), crop.height)
            val rightStart = (mid - overlap).coerceAtLeast(0)
            val rightCrop = crop.crop(rightStart, 0, crop.width - rightStart, crop.height)
            val leftText = runTier(session100, WIDTH_100, leftCrop)
            val rightText = runTier(session100, WIDTH_100, rightCrop)
            return mergeSplitHalf(leftText, rightText)
        }
        return full
    }

    /** What was read, and how sure the model was of the sign it was least sure of (0 to 1). */
    internal class Reading(val text: String, val leastSure: Float)

    private fun run30(crop: RgbImage, upright: Boolean): Reading {
        val logits = logits(session30, WIDTH_30, crop, upright) ?: return Reading("", 0f)
        return Reading(decodeLogits(logits.data, logits.shape, charset), leastSure(logits.data, logits.shape))
    }

    private fun runTier(session: OnnxSession, inputWidth: Int, crop: RgbImage): String =
        logits(session, inputWidth, crop)?.let { decodeLogits(it.data, it.shape, charset) }.orEmpty()

    private fun logits(session: OnnxSession, inputWidth: Int, crop: RgbImage, upright: Boolean = false): OnnxTensorValue.FloatTensor? {
        val data = preprocessParseqCrop(crop, inputWidth, upright)
        val inputName = session.inputNames.firstOrNull() ?: "input"
        val outputs = session.run(
            mapOf(
                inputName to OnnxTensorValue.FloatTensor(
                    data = data,
                    shape = longArrayOf(1L, 3L, INPUT_HEIGHT.toLong(), inputWidth.toLong()),
                ),
            ),
        )
        return (session.outputNames.firstOrNull()?.let { outputs[it] } ?: outputs.values.firstOrNull())
            as? OnnxTensorValue.FloatTensor
    }

    override fun close() {
        runCatching { session30.close() }
        runCatching { session50.close() }
        runCatching { session100.close() }
    }

    companion object {
        const val INPUT_HEIGHT = 24
        const val WIDTH_30 = 256
        const val WIDTH_50 = 384
        const val WIDTH_100 = 768

        const val TIER_30 = 3
        const val TIER_50 = 2
        const val TIER_100 = 1

        private const val VERTICAL_ASPECT_THRESHOLD = 0.8f

        /** Shorter crops are no column to look for numbers in. */
        private const val PIECE_ASPECT = 1.5f

        /** What is no longer than this, in characters, is one. */
        private const val ONE_CHARACTER = 1.3f
        private const val SHORT_PIECE = 20
        private const val SURE_NUMBER = 0.6f

        private const val PROMOTE_30_THRESHOLD = 25
        private const val PROMOTE_50_THRESHOLD = 45
        private const val SPLIT_100_THRESHOLD = 98

        private val SPACE_BEFORE_PUNCT = Regex(" +([、。])")
        private val SPACE_AFTER_PUNCT = Regex("([、。]) +")

        /**
         * Preprocesses [crop] for NDLOCR-Lite PARSeq inference:
         * 1. Rotates 90° CCW when `height > width * 0.8f` (vertical line -> horizontal), unless it is [upright].
         * 2. Bilinearly resizes to `[inputWidth] x 24`.
         * 3. Swaps RGB -> BGR channel order (`c0 = B, c1 = G, c2 = R`) and normalizes
         *    `v / 127.5f - 1.0f` in NCHW `[1, 3, 24, inputWidth]` layout.
         */
        fun preprocessParseqCrop(crop: RgbImage, inputWidth: Int, upright: Boolean = false): FloatArray {
            val oriented = if (!upright && crop.height > crop.width * VERTICAL_ASPECT_THRESHOLD) {
                crop.rotate90Ccw()
            } else {
                crop
            }
            val resized = oriented.resizeBilinear(inputWidth, INPUT_HEIGHT)
            val plane = INPUT_HEIGHT * inputWidth
            val out = FloatArray(3 * plane)
            val pixels = resized.rgb
            for (i in 0 until plane) {
                val pixel = pixels[i]
                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF
                out[i] = b / 127.5f - 1.0f
                out[plane + i] = g / 127.5f - 1.0f
                out[2 * plane + i] = r / 127.5f - 1.0f
            }
            return out
        }

        /**
         * Greedy argmax decoding over PARSeq logits (`[1, seqLen, vocabSize]` or `[seqLen, vocabSize]`).
         * Stops at EOS token `0`, maps `token -> charset[token - 1]`, and removes ASCII spaces
         * immediately adjacent to `、` and `。`.
         */
        fun decodeLogits(
            logits: FloatArray,
            shape: LongArray,
            charset: List<String>,
        ): String {
            val seqLen: Int
            val vocabSize: Int
            when (shape.size) {
                3 -> {
                    seqLen = shape[1].toInt()
                    vocabSize = shape[2].toInt()
                }
                2 -> {
                    seqLen = shape[0].toInt()
                    vocabSize = shape[1].toInt()
                }
                else -> return ""
            }
            if (seqLen <= 0 || vocabSize <= 0) return ""
            val maxSteps = minOf(seqLen, logits.size / vocabSize)
            val out = StringBuilder(maxSteps)
            for (step in 0 until maxSteps) {
                val base = step * vocabSize
                var bestIdx = 0
                var bestVal = Float.NEGATIVE_INFINITY
                for (v in 0 until vocabSize) {
                    val value = logits[base + v]
                    if (value > bestVal) {
                        bestVal = value
                        bestIdx = v
                    }
                }
                if (bestIdx == 0) break
                val charIdx = bestIdx - 1
                if (charIdx in charset.indices) {
                    out.append(charset[charIdx])
                }
            }
            return cleanPunctuationSpaces(out.toString())
        }

        /** The lowest of the probabilities of the signs [decodeLogits] reads; 0 if it reads none. */
        internal fun leastSure(logits: FloatArray, shape: LongArray): Float {
            val vocabSize = shape.last().toInt()
            if (vocabSize <= 0) return 0f
            var least = 1f
            var step = 0
            while ((step + 1) * vocabSize <= logits.size) {
                val base = step * vocabSize
                val best = (0 until vocabSize).maxByOrNull { logits[base + it] } ?: break
                if (best == 0) break
                var sum = 0.0
                for (v in 0 until vocabSize) sum += exp((logits[base + v] - logits[base + best]).toDouble())
                least = minOf(least, (1 / sum).toFloat())
                step++
            }
            return if (step == 0) 0f else least
        }

        /** Strips ASCII spaces immediately adjacent to Japanese comma `、` and period `。`. */
        fun cleanPunctuationSpaces(text: String): String {
            if (' ' !in text) return text
            return text
                .replace(SPACE_BEFORE_PUNCT, "$1")
                .replace(SPACE_AFTER_PUNCT, "$1")
        }

        /** Merges two overlapping horizontal split halves without duplicating seam characters. */
        internal fun mergeSplitHalf(left: String, right: String): String {
            if (left.isEmpty()) return right
            if (right.isEmpty()) return left
            val maxOverlap = minOf(3, left.length, right.length)
            for (len in maxOverlap downTo 1) {
                if (left.endsWith(right.substring(0, len))) {
                    return cleanPunctuationSpaces(left + right.substring(len))
                }
            }
            return cleanPunctuationSpaces(left + right)
        }
    }
}

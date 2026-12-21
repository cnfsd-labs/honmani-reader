package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.OnnxTensorValue
import app.honmani.reader.data.ocr.RgbImage

/**
 * ONNX ViT encoder + BERT autoregressive decoder for Japanese manga text recognition
 * (`manga-ocr-base-ONNX`).
 */
class MangaOcrRecognizer(
    private val encoder: OnnxSession,
    private val decoder: OnnxSession,
    private val vocab: List<String> = MangaOcrModelCatalog.loadVocab(),
) {
    /** Recognizes Japanese text inside a cropped speech bubble [crop]. */
    fun recognize(crop: RgbImage, maxLength: Int = DEFAULT_MAX_LENGTH): String {
        val pixels = preprocess(crop)
        val encoderInputName = encoder.inputNames.firstOrNull { "pixel" in it }
            ?: encoder.inputNames.firstOrNull()
            ?: "pixel_values"
        val encOutputs = encoder.run(
            mapOf(
                encoderInputName to OnnxTensorValue.FloatTensor(
                    data = pixels,
                    shape = longArrayOf(1L, 3L, IMAGE_SIZE.toLong(), IMAGE_SIZE.toLong()),
                ),
            ),
        )
        val hiddenStates = (encOutputs["last_hidden_state"] as? OnnxTensorValue.FloatTensor)
            ?: encOutputs.values.filterIsInstance<OnnxTensorValue.FloatTensor>().firstOrNull()
            ?: return ""

        val encoderSeqLen = if (hiddenStates.shape.size >= 2) hiddenStates.shape[1] else 1L
        val decInputs = decoder.inputNames
        val inputIdsName = decInputs.firstOrNull { "input_ids" in it } ?: "input_ids"
        val encHiddenName = decInputs.firstOrNull { "encoder_hidden" in it } ?: "encoder_hidden_states"
        val encMaskName = decInputs.firstOrNull { "encoder_attention_mask" in it }
        val decMaskName = decInputs.firstOrNull { it == "attention_mask" || it == "decoder_attention_mask" }
        val encMaskTensor = encMaskName?.let {
            OnnxTensorValue.LongTensor(
                data = LongArray(encoderSeqLen.toInt().coerceAtLeast(1)) { 1L },
                shape = longArrayOf(1L, encoderSeqLen.coerceAtLeast(1L)),
            )
        }

        val tokenIds = ArrayList<Long>(32).apply { add(START_TOKEN_ID) }
        val steps = maxLength.coerceAtLeast(1)

        for (step in 0 until steps) {
            val seqLen = tokenIds.size.toLong()
            val feed = LinkedHashMap<String, OnnxTensorValue>(4)
            feed[inputIdsName] = OnnxTensorValue.LongTensor(
                data = tokenIds.toLongArray(),
                shape = longArrayOf(1L, seqLen),
            )
            feed[encHiddenName] = hiddenStates
            if (encMaskName != null && encMaskTensor != null) {
                feed[encMaskName] = encMaskTensor
            }
            if (decMaskName != null) {
                feed[decMaskName] = OnnxTensorValue.LongTensor(
                    data = LongArray(tokenIds.size) { 1L },
                    shape = longArrayOf(1L, seqLen),
                )
            }

            val decOutputs = decoder.run(feed)
            val logits = (decOutputs["logits"] as? OnnxTensorValue.FloatTensor)
                ?: decOutputs.values.filterIsInstance<OnnxTensorValue.FloatTensor>().firstOrNull()
                ?: break

            val nextToken = argmaxLastPosition(logits) ?: break
            tokenIds.add(nextToken)
            if (nextToken == EOS_TOKEN_ID) break
        }

        return decodeTokens(tokenIds, vocab)
    }

    companion object {
        const val IMAGE_SIZE = 224
        const val PAD_TOKEN_ID = 0L
        const val START_TOKEN_ID = 2L
        const val EOS_TOKEN_ID = 3L
        const val SPECIAL_TOKEN_CUTOFF = 5L
        const val DEFAULT_MAX_LENGTH = 300

        private val ELLIPSIS_RUN = Regex("[・.]{2,}")

        /**
         * Preprocesses a bubble crop for the manga-ocr ViT encoder:
         * `toGrayscaleRgb()` -> bilinear resize to `224x224` -> `v / 127.5f - 1.0f` NCHW `[1, 3, 224, 224]`.
         */
        fun preprocess(crop: RgbImage): FloatArray {
            val resized = crop.toGrayscaleRgb().resizeBilinear(IMAGE_SIZE, IMAGE_SIZE)
            val planeSize = IMAGE_SIZE * IMAGE_SIZE
            val out = FloatArray(3 * planeSize)
            val gOffset = planeSize
            val bOffset = 2 * planeSize
            for (i in 0 until planeSize) {
                val gray = (resized.rgb[i] ushr 16) and 0xFF
                val norm = gray / 127.5f - 1.0f
                out[i] = norm
                out[gOffset + i] = norm
                out[bOffset + i] = norm
            }
            return out
        }

        /**
         * Decodes generated token IDs with [vocab] and applies manga-ocr post-processing:
         * stops at [EOS_TOKEN_ID], skips special tokens (`< 5`), strips WordPiece `##` prefixes,
         * removes whitespace, and normalizes `…` / `・` ellipsis runs.
         */
        fun decodeTokens(tokenIds: List<Long>, vocab: List<String>): String {
            val raw = StringBuilder()
            for (id in tokenIds) {
                if (id == EOS_TOKEN_ID) break
                if (id < SPECIAL_TOKEN_CUTOFF || id >= vocab.size) continue
                raw.append(vocab[id.toInt()].removePrefix("##"))
            }
            return postProcess(raw.toString())
        }

        /** Normalizes whitespace and manga ellipsis runs to match `manga_ocr` output conventions. */
        fun postProcess(text: String): String {
            if (text.isEmpty()) return ""
            val noSpaces = buildString(text.length) {
                for (ch in text) {
                    if (!ch.isWhitespace()) append(ch)
                }
            }
            val expandedEllipses = noSpaces.replace("…", "...")
            return ELLIPSIS_RUN.replace(expandedEllipses) { match ->
                ".".repeat(match.value.length)
            }
        }

        internal fun argmaxLastPosition(logits: OnnxTensorValue.FloatTensor): Long? {
            val shape = logits.shape
            val data = logits.data
            if (data.isEmpty() || shape.isEmpty()) return null
            val vocabSize = shape.last().toInt()
            if (vocabSize <= 0 || data.size < vocabSize) return null
            val offset = data.size - vocabSize
            var bestIdx = 0
            var bestVal = Float.NEGATIVE_INFINITY
            for (i in 0 until vocabSize) {
                val v = data[offset + i]
                if (v > bestVal) {
                    bestVal = v
                    bestIdx = i
                }
            }
            return bestIdx.toLong()
        }
    }
}

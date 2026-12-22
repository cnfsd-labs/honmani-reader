package app.honmani.reader.data.ocr

import kotlin.math.floor
import kotlin.math.roundToInt

/** The 17 layout classes predicted by the NDLOCR-Lite v2 DEIM detector. */
enum class NdlLayoutClass(val classIndex: Int, val label: String) {
    TEXT_BLOCK(0, "text_block"),
    LINE_MAIN(1, "line_main"),
    LINE_CAPTION(2, "line_caption"),
    LINE_AD(3, "line_ad"),
    LINE_NOTE(4, "line_note"),
    LINE_NOTE_TOCHU(5, "line_note_tochu"),
    BLOCK_FIG(6, "block_fig"),
    BLOCK_AD(7, "block_ad"),
    BLOCK_PILLAR(8, "block_pillar"),
    BLOCK_FOLIO(9, "block_folio"),
    BLOCK_RUBI(10, "block_rubi"),
    BLOCK_CHART(11, "block_chart"),
    BLOCK_EQN(12, "block_eqn"),
    BLOCK_CFM(13, "block_cfm"),
    BLOCK_ENG(14, "block_eng"),
    BLOCK_TABLE(15, "block_table"),
    LINE_TITLE(16, "line_title"),
    ;

    /** Whether this class represents a body/title/caption/note text line to send through PARSeq. */
    val isTextLine: Boolean
        get() = this == LINE_MAIN ||
            this == LINE_TITLE ||
            this == LINE_CAPTION ||
            this == LINE_NOTE ||
            this == LINE_NOTE_TOCHU ||
            this == LINE_AD

    /** Whether this class represents an illustration or chart to crop into the EPUB. */
    val isFigure: Boolean
        get() = this == BLOCK_FIG || this == BLOCK_CHART

    /** Whether this class is a running header/pillar or folio/page-number block. */
    val isHeaderFooterBlock: Boolean
        get() = this == BLOCK_PILLAR || this == BLOCK_FOLIO

    companion object {
        private val byIndex = entries.associateBy { it.classIndex }

        fun fromIndex(index: Int): NdlLayoutClass? = byIndex[index]
    }
}

/** A single layout bounding box detected on a page, in original page pixel coordinates. */
data class LayoutDetection(
    val layoutClass: NdlLayoutClass,
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    val score: Float,
    /** DEIM character-count tier hint (3 = <=30 chars, 2 = <=50 chars, else 100). */
    val predCharCount: Int = 100,
    val markdownStyle: Int? = null,
) {
    val width: Int get() = (x2 - x1).coerceAtLeast(0)
    val height: Int get() = (y2 - y1).coerceAtLeast(0)
    val area: Long get() = width.toLong() * height.toLong()
    val centerX: Float get() = (x1 + x2) * 0.5f
    val centerY: Float get() = (y1 + y2) * 0.5f
}

/**
 * Runs NDLOCR-Lite v2 DEIM layout detection on a page image using an [OnnxSession].
 */
class DeimLayoutDetector(
    private val session: OnnxSession,
    private val scoreThreshold: Float = DEFAULT_SCORE_THRESHOLD,
    private val overlapThreshold: Float = DEFAULT_OVERLAP_THRESHOLD,
) {
    fun detect(image: RgbImage): List<LayoutDetection> {
        val inputNames = session.inputNames
        val imageInputName = inputNames.firstOrNull {
            it.equals("images", ignoreCase = true) || it.contains("image", ignoreCase = true)
        } ?: inputNames.firstOrNull() ?: "images"
        val sizeInputName = inputNames.firstOrNull {
            it != imageInputName && (it.equals("orig_target_sizes", ignoreCase = true) || it.contains("size", ignoreCase = true))
        } ?: inputNames.firstOrNull { it != imageInputName }

        val inputSize = session.inputShape(imageInputName)?.lastOrNull()?.toInt()?.takeIf { it > 0 } ?: INPUT_SIZE
        val inputs = LinkedHashMap<String, OnnxTensorValue>(2)
        inputs[imageInputName] = OnnxTensorValue.FloatTensor(
            data = preprocessImage(image, inputSize),
            shape = longArrayOf(1L, 3L, inputSize.toLong(), inputSize.toLong()),
        )
        if (sizeInputName != null) {
            inputs[sizeInputName] = OnnxTensorValue.LongTensor(
                data = longArrayOf(inputSize.toLong(), inputSize.toLong()),
                shape = longArrayOf(1L, 2L),
            )
        }

        val outputMap = session.run(inputs)
        val orderedOutputs = if (session.outputNames.isNotEmpty()) {
            session.outputNames.mapNotNull { outputMap[it] }
        } else {
            outputMap.values.toList()
        }
        return detectFromOutputs(
            outputs = orderedOutputs,
            imageWidth = image.width,
            imageHeight = image.height,
            scoreThreshold = scoreThreshold,
            overlapThreshold = overlapThreshold,
            inputSize = inputSize,
        )
    }

    companion object {
        /** The pinned model's side: 800, although its file name says 1024x1024. The model itself is asked first. */
        const val INPUT_SIZE = 800
        const val DEFAULT_SCORE_THRESHOLD = 0.25f
        const val DEFAULT_OVERLAP_THRESHOLD = 0.9f

        private const val MEAN_R = 0.485f
        private const val MEAN_G = 0.456f
        private const val MEAN_B = 0.406f
        private const val STD_R = 0.229f
        private const val STD_G = 0.224f
        private const val STD_B = 0.225f

        /**
         * Zero-pads [image] top-left to a square of `max(width, height)`, bilinearly resizes to
         * `[inputSize] x [inputSize]`, and applies ImageNet normalization in NCHW `[1, 3, inputSize, inputSize]` RGB order.
         */
        fun preprocessImage(image: RgbImage, inputSize: Int = INPUT_SIZE): FloatArray {
            val srcW = image.width
            val srcH = image.height
            val rgb = image.rgb
            val side = maxOf(srcW, srcH)
            val scale = if (side > 1) (side - 1).toFloat() / (inputSize - 1).toFloat() else 0f

            val plane = inputSize * inputSize
            val out = FloatArray(3 * plane)

            for (dy in 0 until inputSize) {
                val sy = dy * scale
                val y0 = floor(sy).toInt().coerceIn(0, side - 1)
                val y1 = (y0 + 1).coerceAtMost(side - 1)
                val fy = sy - y0
                val oneMinusFy = 1f - fy
                val dstRow = dy * inputSize

                for (dx in 0 until inputSize) {
                    val sx = dx * scale
                    val x0 = floor(sx).toInt().coerceIn(0, side - 1)
                    val x1 = (x0 + 1).coerceAtMost(side - 1)
                    val fx = sx - x0
                    val oneMinusFx = 1f - fx

                    val c00 = if (x0 < srcW && y0 < srcH) rgb[y0 * srcW + x0] else 0
                    val c10 = if (x1 < srcW && y0 < srcH) rgb[y0 * srcW + x1] else 0
                    val c01 = if (x0 < srcW && y1 < srcH) rgb[y1 * srcW + x0] else 0
                    val c11 = if (x1 < srcW && y1 < srcH) rgb[y1 * srcW + x1] else 0

                    val w00 = oneMinusFx * oneMinusFy
                    val w10 = fx * oneMinusFy
                    val w01 = oneMinusFx * fy
                    val w11 = fx * fy

                    val r = (
                        ((c00 ushr 16) and 0xFF) * w00 +
                            ((c10 ushr 16) and 0xFF) * w10 +
                            ((c01 ushr 16) and 0xFF) * w01 +
                            ((c11 ushr 16) and 0xFF) * w11
                        ).roundToInt().coerceIn(0, 255)
                    val g = (
                        ((c00 ushr 8) and 0xFF) * w00 +
                            ((c10 ushr 8) and 0xFF) * w10 +
                            ((c01 ushr 8) and 0xFF) * w01 +
                            ((c11 ushr 8) and 0xFF) * w11
                        ).roundToInt().coerceIn(0, 255)
                    val b = (
                        (c00 and 0xFF) * w00 +
                            (c10 and 0xFF) * w10 +
                            (c01 and 0xFF) * w01 +
                            (c11 and 0xFF) * w11
                        ).roundToInt().coerceIn(0, 255)

                    val idx = dstRow + dx
                    out[idx] = (r / 255f - MEAN_R) / STD_R
                    out[plane + idx] = (g / 255f - MEAN_G) / STD_G
                    out[2 * plane + idx] = (b / 255f - MEAN_B) / STD_B
                }
            }
            return out
        }

        /**
         * Decodes raw DEIM ONNX output tensors (3, 4, or 6 outputs: `classIds, bboxes, scores,
         * charCounts?, markdownStyle?, _`), maps `classIndex = label - 1`, rescales boxes back to
         * `[imageWidth] x [imageHeight]`, and applies same-class overlap suppression preferring
         * larger boxes.
         */
        fun detectFromOutputs(
            outputs: List<OnnxTensorValue>,
            imageWidth: Int,
            imageHeight: Int,
            scoreThreshold: Float = DEFAULT_SCORE_THRESHOLD,
            overlapThreshold: Float = DEFAULT_OVERLAP_THRESHOLD,
            inputSize: Int = INPUT_SIZE,
        ): List<LayoutDetection> {
            if (outputs.size < 3 || imageWidth <= 0 || imageHeight <= 0) return emptyList()

            val classIds = toIntArray(outputs[0])
            val bboxes = (outputs[1] as? OnnxTensorValue.FloatTensor)?.data ?: return emptyList()
            val scores = toFloatArray(outputs[2])
            val charCounts = if (outputs.size >= 4) toIntArray(outputs[3]) else null
            val markdownStyles = if (outputs.size >= 5) toIntArray(outputs[4]) else null

            val count = minOf(classIds.size, scores.size, bboxes.size / 4)
            if (count <= 0) return emptyList()

            val side = maxOf(imageWidth, imageHeight)
            val scale = side.toFloat() / inputSize.toFloat()
            val raw = ArrayList<LayoutDetection>(count)

            for (i in 0 until count) {
                val score = scores[i]
                if (!score.isFinite() || score < scoreThreshold) continue

                val classIndex = classIds[i] - 1
                val layoutClass = NdlLayoutClass.fromIndex(classIndex) ?: continue

                val base = i * 4
                val bx1 = bboxes[base]
                val by1 = bboxes[base + 1]
                val bx2 = bboxes[base + 2]
                val by2 = bboxes[base + 3]
                if (!bx1.isFinite() || !by1.isFinite() || !bx2.isFinite() || !by2.isFinite()) continue

                val x1 = (minOf(bx1, bx2) * scale).roundToInt().coerceIn(0, imageWidth)
                val y1 = (minOf(by1, by2) * scale).roundToInt().coerceIn(0, imageHeight)
                val x2 = (maxOf(bx1, bx2) * scale).roundToInt().coerceIn(0, imageWidth)
                val y2 = (maxOf(by1, by2) * scale).roundToInt().coerceIn(0, imageHeight)
                if (x2 <= x1 || y2 <= y1) continue

                val predChar = charCounts?.getOrNull(i) ?: 100
                val mdStyle = markdownStyles?.getOrNull(i)
                raw.add(
                    LayoutDetection(
                        layoutClass = layoutClass,
                        x1 = x1,
                        y1 = y1,
                        x2 = x2,
                        y2 = y2,
                        score = score,
                        predCharCount = predChar,
                        markdownStyle = mdStyle,
                    ),
                )
            }

            return suppressSameClassOverlaps(raw, overlapThreshold)
        }

        /**
         * Suppresses smaller boxes that overlap by at least [overlapThreshold] (relative to the
         * smaller box's area) with a larger box of the exact same [NdlLayoutClass].
         */
        fun suppressSameClassOverlaps(
            detections: List<LayoutDetection>,
            overlapThreshold: Float = DEFAULT_OVERLAP_THRESHOLD,
        ): List<LayoutDetection> {
            if (detections.size <= 1) return detections
            val kept = ArrayList<LayoutDetection>(detections.size)
            val byClass = detections.groupBy { it.layoutClass }
            for ((_, group) in byClass) {
                val sorted = group.sortedWith(
                    compareByDescending<LayoutDetection> { it.area }
                        .thenByDescending { it.score },
                )
                val classKept = ArrayList<LayoutDetection>(sorted.size)
                for (candidate in sorted) {
                    val candArea = candidate.area
                    if (candArea <= 0L) continue
                    val suppressed = classKept.any { existing ->
                        val ix1 = maxOf(candidate.x1, existing.x1)
                        val iy1 = maxOf(candidate.y1, existing.y1)
                        val ix2 = minOf(candidate.x2, existing.x2)
                        val iy2 = minOf(candidate.y2, existing.y2)
                        if (ix2 <= ix1 || iy2 <= iy1) {
                            false
                        } else {
                            val interArea = (ix2 - ix1).toLong() * (iy2 - iy1).toLong()
                            val minArea = minOf(candArea, existing.area)
                            minArea > 0L && (interArea.toFloat() / minArea.toFloat()) >= overlapThreshold
                        }
                    }
                    if (!suppressed) {
                        classKept.add(candidate)
                    }
                }
                kept.addAll(classKept)
            }
            return kept
        }

        private fun toIntArray(tensor: OnnxTensorValue): IntArray = when (tensor) {
            is OnnxTensorValue.IntTensor -> tensor.data
            is OnnxTensorValue.LongTensor -> IntArray(tensor.data.size) { i -> tensor.data[i].toInt() }
            is OnnxTensorValue.FloatTensor -> IntArray(tensor.data.size) { i -> tensor.data[i].roundToInt() }
        }

        private fun toFloatArray(tensor: OnnxTensorValue): FloatArray = when (tensor) {
            is OnnxTensorValue.FloatTensor -> tensor.data
            is OnnxTensorValue.IntTensor -> FloatArray(tensor.data.size) { i -> tensor.data[i].toFloat() }
            is OnnxTensorValue.LongTensor -> FloatArray(tensor.data.size) { i -> tensor.data[i].toFloat() }
        }
    }
}

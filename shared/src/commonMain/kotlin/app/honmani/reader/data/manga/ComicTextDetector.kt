package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.OnnxSession
import app.honmani.reader.data.ocr.OnnxTensorValue
import app.honmani.reader.data.ocr.RgbImage
import kotlin.math.roundToInt

/**
 * ONNX wrapper around `comictextdetector.pt.onnx` (YOLO-based manga text-block detector).
 *
 * Preprocesses pages with top-left letterboxing to `1024x1024` float32 RGB `[0, 1]` NCHW, decodes
 * the `blks` `[1, N, 7]` output tensor with confidence filtering and class-agnostic NMS, rescales
 * boxes back to original page coordinates, and sorts them into manga reading order.
 */
class ComicTextDetector(
    private val session: OnnxSession,
) {
    /** Result of top-left letterboxing an image into a square NCHW float32 tensor. */
    data class LetterboxResult(
        val tensor: FloatArray,
        val shape: LongArray,
        val origWidth: Int,
        val origHeight: Int,
        val resizedWidth: Int,
        val resizedHeight: Int,
        val padRight: Int,
        val padBottom: Int,
        val scale: Float,
    )

    /** One detected text block in original image pixel coordinates. */
    data class DetectedBox(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val confidence: Float,
        val classId: Int = 0,
    ) {
        val width: Float get() = (x2 - x1).coerceAtLeast(0f)
        val height: Float get() = (y2 - y1).coerceAtLeast(0f)
        val centerX: Float get() = (x1 + x2) * 0.5f
        val centerY: Float get() = (y1 + y2) * 0.5f

        fun toNormalizedBox(imageWidth: Int, imageHeight: Int): MangaBox =
            MangaBox.fromPixelRect(x1, y1, x2, y2, imageWidth, imageHeight)
    }

    /** Detects text bubbles on [image] and returns them sorted in reading order. */
    fun detect(
        image: RgbImage,
        confThreshold: Float = DEFAULT_CONF_THRESHOLD,
        nmsThreshold: Float = DEFAULT_NMS_THRESHOLD,
        rightToLeft: Boolean = true,
        unsureThreshold: Float = minOf(UNSURE_CONF_THRESHOLD, confThreshold),
    ): List<DetectedBox> {
        val lb = preprocess(image)
        val inputName = session.inputNames.firstOrNull() ?: "input"
        val outputs = session.run(
            mapOf(inputName to OnnxTensorValue.FloatTensor(lb.tensor, lb.shape)),
        )
        val blks = (outputs["blks"] as? OnnxTensorValue.FloatTensor)
            ?: outputs.values.filterIsInstance<OnnxTensorValue.FloatTensor>()
                .firstOrNull { it.shape.size >= 2 && it.shape.last() >= 5L }
            ?: return emptyList()

        return decodeBlks(
            data = blks.data,
            shape = blks.shape,
            origWidth = lb.origWidth,
            origHeight = lb.origHeight,
            resizedWidth = lb.resizedWidth,
            resizedHeight = lb.resizedHeight,
            confThreshold = confThreshold,
            nmsThreshold = nmsThreshold,
            rightToLeft = rightToLeft,
            unsureThreshold = unsureThreshold,
        )
    }

    companion object {
        const val INPUT_SIZE = 1024
        const val DEFAULT_CONF_THRESHOLD = 0.4f
        const val DEFAULT_NMS_THRESHOLD = 0.35f

        /**
         * Where nothing surer is, this is enough: the model is unsure of large signs and lone lines. Below it, on 39
         * pages, came noises and drawings.
         */
        const val UNSURE_CONF_THRESHOLD = 0.2f

        /**
         * Where the reader taps, even this is enough: painted and slanted signs reach 0.08 to 0.3. Of 57 taps on
         * drawings none found a text that was not there.
         */
        const val TAPPED_CONF_THRESHOLD = 0.07f

        /** An unsure box sharing this much with a sure one, of the smaller of the two, is the same text. */
        private const val SAME_SHARE = 0.3f

        /** This much of a box inside another makes it nested; this much of the outer one's sides must be covered to replace it. */
        private const val NESTED_SHARE = 0.8f
        private const val NESTED_SPAN = 0.9f

        /**
         * Top-left letterbox to [inputSize]x[inputSize] with right/bottom zero padding, normalized
         * to float32 RGB `[0, 1]` in NCHW `[1, 3, inputSize, inputSize]`.
         */
        fun preprocess(image: RgbImage, inputSize: Int = INPUT_SIZE): LetterboxResult {
            require(inputSize > 0) { "inputSize must be positive: $inputSize" }
            val imW = image.width
            val imH = image.height
            val scale = minOf(inputSize.toFloat() / imH.toFloat(), inputSize.toFloat() / imW.toFloat())
            val nw = (imW * scale).roundToInt().coerceIn(1, inputSize)
            val nh = (imH * scale).roundToInt().coerceIn(1, inputSize)
            val dw = inputSize - nw
            val dh = inputSize - nh

            val resized = image.resizeBilinear(nw, nh)
            val planeSize = inputSize * inputSize
            val tensor = FloatArray(3 * planeSize)
            val rOffset = 0
            val gOffset = planeSize
            val bOffset = 2 * planeSize

            for (y in 0 until nh) {
                val srcRow = y * nw
                val dstRow = y * inputSize
                for (x in 0 until nw) {
                    val pixel = resized.rgb[srcRow + x]
                    val dstIdx = dstRow + x
                    tensor[rOffset + dstIdx] = ((pixel ushr 16) and 0xFF) / 255f
                    tensor[gOffset + dstIdx] = ((pixel ushr 8) and 0xFF) / 255f
                    tensor[bOffset + dstIdx] = (pixel and 0xFF) / 255f
                }
            }

            return LetterboxResult(
                tensor = tensor,
                shape = longArrayOf(1L, 3L, inputSize.toLong(), inputSize.toLong()),
                origWidth = imW,
                origHeight = imH,
                resizedWidth = nw,
                resizedHeight = nh,
                padRight = dw,
                padBottom = dh,
                scale = scale,
            )
        }

        /**
         * Decodes YOLO `blks` `[1, N, 7]` (or `[N, 7]`) output into rescaled, NMS-filtered,
         * reading-order-sorted bounding boxes clamped to `[0, origWidth] x [0, origHeight]`.
         */
        fun decodeBlks(
            data: FloatArray,
            shape: LongArray,
            origWidth: Int,
            origHeight: Int,
            resizedWidth: Int,
            resizedHeight: Int,
            confThreshold: Float = DEFAULT_CONF_THRESHOLD,
            nmsThreshold: Float = DEFAULT_NMS_THRESHOLD,
            rightToLeft: Boolean = true,
            unsureThreshold: Float = minOf(UNSURE_CONF_THRESHOLD, confThreshold),
        ): List<DetectedBox> {
            if (data.isEmpty() || origWidth <= 0 || origHeight <= 0 || resizedWidth <= 0 || resizedHeight <= 0) {
                return emptyList()
            }
            val stride = shape.lastOrNull()?.toInt()?.takeIf { it >= 5 } ?: 7
            val count = data.size / stride
            if (count <= 0) return emptyList()

            val scaleX = origWidth.toFloat() / resizedWidth.toFloat()
            val scaleY = origHeight.toFloat() / resizedHeight.toFloat()
            val maxW = origWidth.toFloat()
            val maxH = origHeight.toFloat()

            val candidates = ArrayList<DetectedBox>()
            for (i in 0 until count) {
                val base = i * stride
                val objConf = data[base + 4]
                if (!objConf.isFinite() || objConf < unsureThreshold) continue

                var bestClass = 0
                var bestScore = objConf
                if (stride > 5) {
                    var maxCls = Float.NEGATIVE_INFINITY
                    for (c in 5 until stride) {
                        val clsVal = data[base + c]
                        if (clsVal.isFinite() && clsVal > maxCls) {
                            maxCls = clsVal
                            bestClass = c - 5
                        }
                    }
                    if (!maxCls.isFinite()) continue
                    bestScore = objConf * maxCls
                    if (!bestScore.isFinite() || bestScore < unsureThreshold) continue
                }

                val cx = data[base]
                val cy = data[base + 1]
                val w = data[base + 2]
                val h = data[base + 3]
                if (!cx.isFinite() || !cy.isFinite() || !w.isFinite() || !h.isFinite() || w <= 0f || h <= 0f) {
                    continue
                }

                val lx1 = cx - w * 0.5f
                val ly1 = cy - h * 0.5f
                val lx2 = cx + w * 0.5f
                val ly2 = cy + h * 0.5f

                val x1 = (lx1 * scaleX).coerceIn(0f, maxW)
                val y1 = (ly1 * scaleY).coerceIn(0f, maxH)
                val x2 = (lx2 * scaleX).coerceIn(x1, maxW)
                val y2 = (ly2 * scaleY).coerceIn(y1, maxH)
                if (x2 - x1 < 1f || y2 - y1 < 1f) continue

                candidates.add(DetectedBox(x1 = x1, y1 = y1, x2 = x2, y2 = y2, confidence = bestScore, classId = bestClass))
            }

            if (candidates.isEmpty()) return emptyList()
            val (sure, unsure) = candidates.partition { it.confidence >= confThreshold }
            val kept = dropNested(classAgnosticNms(sure, nmsThreshold))
            val more = dropNested(classAgnosticNms(unsure, nmsThreshold)).filter { box -> kept.none { share(box, it) > SAME_SHARE } }
            return sortReadingOrder(kept + more, rightToLeft = rightToLeft)
        }

        /** How much of the smaller box the two have in common. */
        private fun share(a: DetectedBox, b: DetectedBox): Float {
            val w = (minOf(a.x2, b.x2) - maxOf(a.x1, b.x1)).coerceAtLeast(0f)
            val h = (minOf(a.y2, b.y2) - maxOf(a.y1, b.y1)).coerceAtLeast(0f)
            return w * h / minOf(a.width * a.height, b.width * b.height)
        }

        /** Class-agnostic greedy Non-Maximum Suppression. */
        fun classAgnosticNms(boxes: List<DetectedBox>, iouThreshold: Float): List<DetectedBox> {
            if (boxes.size <= 1) return boxes
            val sorted = boxes.sortedByDescending { it.confidence }
            val kept = ArrayList<DetectedBox>(sorted.size)
            for (candidate in sorted) {
                var suppressed = false
                for (existing in kept) {
                    if (iou(candidate, existing) > iouThreshold) {
                        suppressed = true
                        break
                    }
                }
                if (!suppressed) kept.add(candidate)
            }
            return kept
        }

        /**
         * Reads no text twice: the model sometimes gives two bubbles that touch a box each and one around both. The big
         * box goes if the ones inside reach as far as it does; otherwise they miss some of its text, and they go.
         */
        fun dropNested(boxes: List<DetectedBox>): List<DetectedBox> {
            val dropped = HashSet<DetectedBox>()
            for (outer in boxes.sortedByDescending { it.width * it.height }) {
                if (outer in dropped) continue
                val inside = boxes.filter { it !== outer && it !in dropped && isInside(it, outer) }
                if (inside.isEmpty()) continue
                val coversWidth = inside.maxOf { it.x2 } - inside.minOf { it.x1 } >= outer.width * NESTED_SPAN
                val coversHeight = inside.maxOf { it.y2 } - inside.minOf { it.y1 } >= outer.height * NESTED_SPAN
                if (inside.size >= 2 && coversWidth && coversHeight) dropped += outer else dropped += inside
            }
            return boxes.filter { it !in dropped }
        }

        private fun isInside(inner: DetectedBox, outer: DetectedBox): Boolean {
            if (inner.width * inner.height >= outer.width * outer.height) return false
            val w = (minOf(inner.x2, outer.x2) - maxOf(inner.x1, outer.x1)).coerceAtLeast(0f)
            val h = (minOf(inner.y2, outer.y2) - maxOf(inner.y1, outer.y1)).coerceAtLeast(0f)
            return w * h >= inner.width * inner.height * NESTED_SHARE
        }

        /** Intersection-over-Union of two pixel bounding boxes. */
        fun iou(a: DetectedBox, b: DetectedBox): Float {
            val interX1 = maxOf(a.x1, b.x1)
            val interY1 = maxOf(a.y1, b.y1)
            val interX2 = minOf(a.x2, b.x2)
            val interY2 = minOf(a.y2, b.y2)
            val interW = (interX2 - interX1).coerceAtLeast(0f)
            val interH = (interY2 - interY1).coerceAtLeast(0f)
            val interArea = interW * interH
            if (interArea <= 0f) return 0f
            val unionArea = a.width * a.height + b.width * b.height - interArea
            return if (unionArea <= 0f) 0f else interArea / unionArea
        }

        /**
         * Sorts detected boxes into natural panel/bubble reading order:
         * partitions boxes into horizontal bands top-to-bottom, groups horizontally overlapping
         * columns within each band, orders columns RTL (right-to-left) or LTR (left-to-right),
         * and orders stacked bubbles within each column top-to-bottom.
         */
        fun sortReadingOrder(boxes: List<DetectedBox>, rightToLeft: Boolean = true): List<DetectedBox> {
            if (boxes.size <= 1) return boxes

            // 1. Group into vertical bands (rows) top-to-bottom.
            val byTop = boxes.sortedWith(compareBy<DetectedBox> { it.y1 }.thenBy { it.x1 })
            val bands = ArrayList<MutableList<DetectedBox>>()
            var currentBand = mutableListOf(byTop[0])
            var bandBottom = byTop[0].y2
            for (i in 1 until byTop.size) {
                val box = byTop[i]
                if (box.y1 < bandBottom) {
                    currentBand.add(box)
                    if (box.y2 > bandBottom) bandBottom = box.y2
                } else {
                    bands.add(currentBand)
                    currentBand = mutableListOf(box)
                    bandBottom = box.y2
                }
            }
            bands.add(currentBand)

            // 2. Within each band, group overlapping horizontal columns and order RTL or LTR.
            val result = ArrayList<DetectedBox>(boxes.size)
            for (band in bands) {
                if (band.size == 1) {
                    result.add(band[0])
                    continue
                }
                val byX = if (rightToLeft) {
                    band.sortedWith(compareByDescending<DetectedBox> { it.x2 }.thenBy { it.y1 })
                } else {
                    band.sortedWith(compareBy<DetectedBox> { it.x1 }.thenBy { it.y1 })
                }
                val columns = ArrayList<MutableList<DetectedBox>>()
                var currentCol = mutableListOf(byX[0])
                var colMinX = byX[0].x1
                var colMaxX = byX[0].x2
                for (i in 1 until byX.size) {
                    val box = byX[i]
                    val overlapsX = box.x1 < colMaxX && box.x2 > colMinX
                    if (overlapsX) {
                        currentCol.add(box)
                        colMinX = minOf(colMinX, box.x1)
                        colMaxX = maxOf(colMaxX, box.x2)
                    } else {
                        columns.add(currentCol)
                        currentCol = mutableListOf(box)
                        colMinX = box.x1
                        colMaxX = box.x2
                    }
                }
                columns.add(currentCol)

                val orderedColumns = if (rightToLeft) {
                    columns.sortedByDescending { col -> col.map { it.centerX }.average() }
                } else {
                    columns.sortedBy { col -> col.map { it.centerX }.average() }
                }
                for (col in orderedColumns) {
                    result.addAll(col.sortedWith(compareBy<DetectedBox> { it.centerY }.thenByDescending { it.centerX }))
                }
            }
            return result
        }
    }
}

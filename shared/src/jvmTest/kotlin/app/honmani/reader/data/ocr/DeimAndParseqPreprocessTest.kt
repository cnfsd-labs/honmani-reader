package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeimAndParseqPreprocessTest {
    @Test
    fun deimPreprocessZeroPadsTopLeftToSquareAndAppliesImageNetNorm() {
        // 40x20 solid pure-red image -> padded to 40x40 (bottom half y >= 20 is black 0x000000).
        val red = 0xFF0000
        val img = RgbImage(40, 20, IntArray(40 * 20) { red })
        val tensor = DeimLayoutDetector.preprocessImage(img)

        val plane = DeimLayoutDetector.INPUT_SIZE * DeimLayoutDetector.INPUT_SIZE
        assertEquals(3 * plane, tensor.size)

        // Top-left pixel (0, 0) is pure red (R=255, G=0, B=0).
        assertEquals((1.0f - 0.485f) / 0.229f, tensor[0], 1e-3f)
        assertEquals((0.0f - 0.456f) / 0.224f, tensor[plane], 1e-3f)
        assertEquals((0.0f - 0.406f) / 0.225f, tensor[2 * plane], 1e-3f)

        // The bottom-right pixel lies in zero-padded black region (R=0, G=0, B=0).
        val lastIdx = plane - 1
        assertEquals((0.0f - 0.485f) / 0.229f, tensor[lastIdx], 1e-3f)
        assertEquals((0.0f - 0.456f) / 0.224f, tensor[plane + lastIdx], 1e-3f)
        assertEquals((0.0f - 0.406f) / 0.225f, tensor[2 * plane + lastIdx], 1e-3f)
    }

    @Test
    fun deimFeedsTheModelTheSizeItAsksFor() {
        for (side in listOf(800, 640)) {
            var fed = longArrayOf()
            val session = object : OnnxSession {
                override val inputNames = listOf("images", "orig_target_sizes")
                override val outputNames = listOf("labels", "boxes", "scores", "char_count")
                override fun inputShape(name: String) = longArrayOf(-1L, 3L, side.toLong(), side.toLong()).takeIf { name == "images" }
                override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> {
                    val images = inputs.getValue("images") as OnnxTensorValue.FloatTensor
                    assertEquals(3 * side * side, images.data.size)
                    fed = images.shape
                    assertEquals(listOf(side.toLong(), side.toLong()), (inputs.getValue("orig_target_sizes") as OnnxTensorValue.LongTensor).data.toList())
                    return mapOf(
                        "labels" to OnnxTensorValue.LongTensor(longArrayOf(2L), longArrayOf(1L, 1L)),
                        // The right half of the model's square.
                        "boxes" to OnnxTensorValue.FloatTensor(floatArrayOf(side / 2f, 0f, side.toFloat(), side.toFloat()), longArrayOf(1L, 1L, 4L)),
                        "scores" to OnnxTensorValue.FloatTensor(floatArrayOf(0.9f), longArrayOf(1L, 1L)),
                        "char_count" to OnnxTensorValue.LongTensor(longArrayOf(3L), longArrayOf(1L, 1L)),
                    )
                }
                override fun close() = Unit
            }

            val found = DeimLayoutDetector(session).detect(RgbImage(100, 100, IntArray(100 * 100) { 0xFFFFFF })).single()

            assertEquals(listOf(1L, 3L, side.toLong(), side.toLong()), fed.toList())
            assertEquals(listOf(50, 0, 100, 100), listOf(found.x1, found.y1, found.x2, found.y2))
        }
    }

    @Test
    fun deimDecodeMapsClassIndexRescalesAndSuppressesSameClassOverlaps() {
        // Image 1000x2000 -> side = 2000 -> scale = 2000 / 800f.
        // Labels are 1-based: label 2 -> classIndex 1 (LINE_MAIN), label 17 -> classIndex 16 (LINE_TITLE).
        val outputs = listOf(
            OnnxTensorValue.LongTensor(longArrayOf(2L, 2L, 17L, 2L), longArrayOf(1L, 4L)),
            OnnxTensorValue.FloatTensor(
                floatArrayOf(
                    // Box 0: large LINE_MAIN
                    100f, 100f, 300f, 500f,
                    // Box 1: smaller LINE_MAIN 100% inside Box 0 -> must be suppressed
                    110f, 110f, 290f, 490f,
                    // Box 2: LINE_TITLE overlapping Box 0 -> different class, must be kept
                    110f, 110f, 290f, 490f,
                    // Box 3: low score -> filtered out
                    10f, 10f, 50f, 50f,
                ),
                longArrayOf(1L, 4L, 4L),
            ),
            OnnxTensorValue.FloatTensor(floatArrayOf(0.85f, 0.99f, 0.80f, 0.10f), longArrayOf(1L, 4L)),
            OnnxTensorValue.IntTensor(intArrayOf(3, 2, 3, 1), longArrayOf(1L, 4L)),
        )

        val detections = DeimLayoutDetector.detectFromOutputs(
            outputs = outputs,
            imageWidth = 1000,
            imageHeight = 2000,
            scoreThreshold = 0.25f,
            overlapThreshold = 0.9f,
        )

        assertEquals(2, detections.size)
        val lineMain = detections.first { it.layoutClass == NdlLayoutClass.LINE_MAIN }
        val lineTitle = detections.first { it.layoutClass == NdlLayoutClass.LINE_TITLE }

        // Larger LINE_MAIN kept despite lower score than the nested smaller box.
        val scale = 2000f / 800f
        assertEquals(100f * scale, lineMain.x1.toFloat(), 1f)
        assertEquals(300f * scale, lineMain.x2.toFloat(), 1f)
        assertEquals(3, lineMain.predCharCount)
        assertEquals(NdlLayoutClass.LINE_TITLE, lineTitle.layoutClass)
    }

    @Test
    fun parseqPreprocessSwapsRgbToBgrAndRotatesVerticalCrops90Ccw() {
        // Horizontal crop (60x20): NOT rotated. Pure red (0xFF0000) -> BGR order puts +1.0 in channel 2 (R), -1.0 in channel 0 (B).
        val redHorizontal = RgbImage(60, 20, IntArray(60 * 20) { 0xFF0000 })
        val hTensor = ParseqRecognizer.preprocessParseqCrop(redHorizontal, ParseqRecognizer.WIDTH_30)
        val plane = ParseqRecognizer.INPUT_HEIGHT * ParseqRecognizer.WIDTH_30
        assertEquals(3 * plane, hTensor.size)
        assertEquals(-1.0f, hTensor[0], 1e-4f) // B = 0 -> -1.0
        assertEquals(-1.0f, hTensor[plane], 1e-4f) // G = 0 -> -1.0
        assertEquals(1.0f, hTensor[2 * plane], 1e-4f) // R = 255 -> +1.0

        // Vertical crop (20x60, h > w * 0.8f): rotated 90° CCW so top half (y < 30, RED) becomes LEFT half (dx < 128)
        // and bottom half (y >= 30, BLUE) becomes RIGHT half (dx >= 128).
        val vPixels = IntArray(20 * 60) { idx ->
            val y = idx / 20
            if (y < 30) 0xFF0000 else 0x0000FF
        }
        val vTensor = ParseqRecognizer.preprocessParseqCrop(RgbImage(20, 60, vPixels), ParseqRecognizer.WIDTH_30)
        val midRow = (ParseqRecognizer.INPUT_HEIGHT / 2) * ParseqRecognizer.WIDTH_30
        val leftPx = midRow + 10
        val rightPx = midRow + ParseqRecognizer.WIDTH_30 - 10

        // Left side is RED -> B=-1, G=-1, R=+1
        assertEquals(-1.0f, vTensor[leftPx], 1e-3f)
        assertEquals(-1.0f, vTensor[plane + leftPx], 1e-3f)
        assertEquals(1.0f, vTensor[2 * plane + leftPx], 1e-3f)

        // Right side is BLUE -> B=+1, G=-1, R=-1
        assertEquals(1.0f, vTensor[rightPx], 1e-3f)
        assertEquals(-1.0f, vTensor[plane + rightPx], 1e-3f)
        assertEquals(-1.0f, vTensor[2 * plane + rightPx], 1e-3f)
    }

    @Test
    fun parseqDecodeLogitsStopsAtEosAndStripsSpacesAroundJapanesePunctuation() {
        val charset = listOf(" ", "あ", "い", "、", "。", "a", "b")
        // Sequence: "あ", " ", "、", " ", "い", " ", "。", " ", "a", " ", "b", EOS(0), "あ" (ignored after EOS)
        val tokens = intArrayOf(2, 1, 4, 1, 3, 1, 5, 1, 6, 1, 7, 0, 2)
        val vocab = charset.size + 1
        val logits = FloatArray(tokens.size * vocab) { -5f }
        for (t in tokens.indices) {
            logits[t * vocab + tokens[t]] = 5f
        }

        val decoded = ParseqRecognizer.decodeLogits(
            logits = logits,
            shape = longArrayOf(1L, tokens.size.toLong(), vocab.toLong()),
            charset = charset,
        )
        assertEquals("あ、い。a b", decoded)
    }

    @Test
    fun parseqCascadePromotesAcross30To50To100AndSplitsLongHorizontalLines() {
        val charset = listOf("あ", "い", "う")
        fun fixedSession(outputChars: String, calls: MutableList<String>, tag: String): OnnxSession =
            object : OnnxSession {
                override val inputNames = listOf("input")
                override val outputNames = listOf("logits")
                override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> {
                    calls.add(tag)
                    val seqLen = outputChars.length + 1
                    val vocab = charset.size + 1
                    val logits = FloatArray(seqLen * vocab) { -5f }
                    for (t in outputChars.indices) {
                        val tok = charset.indexOf(outputChars[t].toString()) + 1
                        logits[t * vocab + tok] = 5f
                    }
                    logits[outputChars.length * vocab + 0] = 5f // EOS
                    return mapOf("logits" to OnnxTensorValue.FloatTensor(logits, longArrayOf(1L, seqLen.toLong(), vocab.toLong())))
                }
                override fun close() {}
            }

        val calls = mutableListOf<String>()
        val recognizer = ParseqRecognizer(
            session30 = fixedSession("あ".repeat(26), calls, "30"), // >= 25 -> promotes to 50
            session50 = fixedSession("い".repeat(46), calls, "50"), // >= 45 -> promotes to 100
            session100 = fixedSession("う".repeat(60), calls, "100"),
            charset = charset,
        )

        val crop = RgbImage(200, 30, IntArray(200 * 30) { 0xFFFFFF })
        val text = recognizer.recognizeLine(crop, predCharCount = ParseqRecognizer.TIER_30)
        assertEquals(listOf("30", "50", "100"), calls)
        assertEquals("う".repeat(60), text)

        // Verify seam dedup helper for horizontal split lines
        assertTrue(ParseqRecognizer.mergeSplitHalf("あいうえ", "うえおか") == "あいうえおか")
    }
}

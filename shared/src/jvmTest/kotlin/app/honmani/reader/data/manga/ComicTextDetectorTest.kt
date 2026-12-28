package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.RgbImage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicTextDetectorTest {
    @Test
    fun preprocessAppliesTopLeftLetterboxWithRightAndBottomZeroPadding() {
        // Portrait 512x1024 -> scale = 1.0, resized = 512x1024, padRight = 512, padBottom = 0
        val w = 512
        val h = 1024
        val solidColor = (255 shl 16) or (128 shl 8) or 0
        val img = RgbImage(w, h, IntArray(w * h) { solidColor })

        val lb = ComicTextDetector.preprocess(img, inputSize = 1024)
        assertArrayEquals(longArrayOf(1L, 3L, 1024L, 1024L), lb.shape)
        assertEquals(512, lb.resizedWidth)
        assertEquals(1024, lb.resizedHeight)
        assertEquals(512, lb.padRight)
        assertEquals(0, lb.padBottom)
        assertEquals(1f, lb.scale, 1e-5f)

        val plane = 1024 * 1024
        // Top-left region carries normalized RGB in [0, 1].
        assertEquals(1.0f, lb.tensor[0], 1e-4f)
        assertEquals(128f / 255f, lb.tensor[plane], 1e-4f)
        assertEquals(0.0f, lb.tensor[2 * plane], 1e-4f)

        // Right-padded region (x >= 512) is zero across all 3 channels.
        val paddedIdx = 10 * 1024 + 600
        assertEquals(0.0f, lb.tensor[paddedIdx], 1e-6f)
        assertEquals(0.0f, lb.tensor[plane + paddedIdx], 1e-6f)
        assertEquals(0.0f, lb.tensor[2 * plane + paddedIdx], 1e-6f)
    }

    @Test
    fun preprocessLandscapePadsBottomOnly() {
        val w = 2000
        val h = 1000
        val img = RgbImage(w, h, IntArray(w * h) { 0xFFFFFF })
        val lb = ComicTextDetector.preprocess(img, inputSize = 1024)

        assertEquals(1024, lb.resizedWidth)
        assertEquals(512, lb.resizedHeight)
        assertEquals(0, lb.padRight)
        assertEquals(512, lb.padBottom)

        val paddedRowIdx = 700 * 1024 + 100
        assertEquals(0.0f, lb.tensor[paddedRowIdx], 1e-6f)
    }

    @Test
    fun decodeBlksFiltersLowConfidenceAppliesClassAgnosticNmsAndRescalesClamped() {
        // Original image 800x1600 letterboxed into 512x1024 (scaleX = 800/512 = 1.5625, scaleY = 1600/1024 = 1.5625)
        val blks = floatArrayOf(
            // High-conf box A (class 0): cx=400, cy=200, w=100, h=100, obj=0.9, cls0=0.9, cls1=0.1 -> score 0.81
            400f, 200f, 100f, 100f, 0.9f, 0.9f, 0.1f,
            // Overlapping lower-conf box A_dup (class 1): should be suppressed by class-agnostic NMS
            405f, 205f, 100f, 100f, 0.7f, 0.1f, 0.9f,
            // Low-conf box B: obj=0.4, cls0=0.4 -> score 0.16 -> filtered
            100f, 200f, 80f, 80f, 0.4f, 0.4f, 0.2f,
            // Box C extending past image edge -> clamped cleanly
            500f, 1010f, 100f, 100f, 0.85f, 0.95f, 0.05f,
        )

        val boxes = ComicTextDetector.decodeBlks(
            data = blks,
            shape = longArrayOf(1L, 4L, 7L),
            origWidth = 800,
            origHeight = 1600,
            resizedWidth = 512,
            resizedHeight = 1024,
            confThreshold = 0.4f,
            nmsThreshold = 0.35f,
            rightToLeft = true,
        )

        assertEquals(2, boxes.size)
        // First box (top band): A rescaled from [350..450, 150..250] * 1.5625
        val a = boxes[0]
        assertEquals(350f * (800f / 512f), a.x1, 0.01f)
        assertEquals(150f * (1600f / 1024f), a.y1, 0.01f)
        assertEquals(450f * (800f / 512f), a.x2, 0.01f)
        assertEquals(250f * (1600f / 1024f), a.y2, 0.01f)

        // Second box (bottom band): C clamped to image bounds [0..800, 0..1600]
        val c = boxes[1]
        assertTrue(c.x2 <= 800f)
        assertTrue(c.y2 <= 1600f)
        assertEquals(800f, c.x2, 0.01f)
        assertEquals(1600f, c.y2, 0.01f)
    }

    @Test
    fun anUnsureBox_countsOnlyWhereNothingSurerIs() {
        fun row(x1: Float, y1: Float, x2: Float, y2: Float, sure: Float) =
            floatArrayOf((x1 + x2) / 2, (y1 + y2) / 2, x2 - x1, y2 - y1, sure, 1f, 0f)
        val blks = row(100f, 100f, 200f, 300f, 0.9f) + // a bubble
            row(90f, 90f, 500f, 320f, 0.3f) + // unsure and around it: the bubble stays
            row(110f, 120f, 150f, 200f, 0.3f) + // unsure and within it
            row(600f, 100f, 900f, 180f, 0.25f) + // a sign by itself
            row(600f, 500f, 900f, 580f, 0.1f) // a drawing
        val boxes = ComicTextDetector.decodeBlks(blks, longArrayOf(1L, 5L, 7L), 1000, 1000, 1000, 1000)
        assertEquals(listOf(600f to 0.25f, 100f to 0.9f), boxes.map { it.x1 to it.confidence })
    }

    @Test
    fun readingOrderSortsRtlVersusLtrAcrossBandsAndColumns() {
        val topRight = ComicTextDetector.DetectedBox(700f, 50f, 900f, 250f, 0.9f)
        val topLeft = ComicTextDetector.DetectedBox(100f, 60f, 300f, 240f, 0.9f)
        val bottomRight = ComicTextDetector.DetectedBox(680f, 500f, 880f, 700f, 0.9f)
        val bottomLeft = ComicTextDetector.DetectedBox(120f, 520f, 320f, 720f, 0.9f)
        val input = listOf(bottomLeft, topLeft, bottomRight, topRight)

        val rtl = ComicTextDetector.sortReadingOrder(input, rightToLeft = true)
        assertEquals(listOf(topRight, topLeft, bottomRight, bottomLeft), rtl)

        val ltr = ComicTextDetector.sortReadingOrder(input, rightToLeft = false)
        assertEquals(listOf(topLeft, topRight, bottomLeft, bottomRight), ltr)
    }

    /** Boxes of real pages where two bubbles touch (pixels of a 1414 x 2000 page). */
    @Test
    fun twoTouchingBubblesAreNotReadASecondTimeTogether() {
        val left = ComicTextDetector.DetectedBox(232f, 1100f, 300f, 1342f, 0.7f)
        val right = ComicTextDetector.DetectedBox(410f, 1034f, 491f, 1240f, 0.77f)
        val both = ComicTextDetector.DetectedBox(230f, 1028f, 487f, 1342f, 0.75f)
        val elsewhere = ComicTextDetector.DetectedBox(1100f, 1012f, 1190f, 1162f, 0.97f)
        assertEquals(listOf(right, left, elsewhere), ComicTextDetector.dropNested(listOf(right, both, left, elsewhere)))
    }

    @Test
    fun aBoxAroundTextTheInnerOneMissesStays() {
        val part = ComicTextDetector.DetectedBox(680f, 70f, 742f, 184f, 0.46f)
        val all = ComicTextDetector.DetectedBox(490f, 60f, 750f, 360f, 0.93f)
        assertEquals(listOf(all), ComicTextDetector.dropNested(listOf(all, part)))
    }
}

/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaPageFit
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaOcrSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaGestureMathTest {

    private val container = Size(1000f, 1600f)
    private val portraitImage = Size(800f, 1200f)

    @Test
    fun aBubbleBehindThePanelMovesAboveIt() {
        fun shift(top: Float, bottom: Float, panel: Float = 600f) = MangaGestureMath.shiftAbovePanel(top, bottom, 1600f, panel, topSpace = 100f, gap = 20f)
        // Already in view, no panel, half behind it, wholly behind it, and too tall to fit.
        assertEquals(0f, shift(200f, 900f), 1e-3f)
        assertEquals(0f, shift(1200f, 1500f, panel = 0f), 1e-3f)
        assertEquals(-120f, shift(800f, 1100f), 1e-3f)
        assertEquals(-520f, shift(1300f, 1500f), 1e-3f)
        assertEquals(-200f, shift(300f, 1400f), 1e-3f)
        assertEquals(0f, shift(50f, 1400f), 1e-3f)
    }

    @Test
    fun fitImageRectCentersAspectFittedImage() {
        val rect = MangaGestureMath.fitImageRect(container, portraitImage)
        // Image aspect is 800/1200 = 2/3; container is 1000x1600 -> width-limited to 1000x1500.
        assertEquals(0f, rect.left, 1e-3f)
        assertEquals(50f, rect.top, 1e-3f)
        assertEquals(1000f, rect.width, 1e-3f)
        assertEquals(1500f, rect.height, 1e-3f)
    }

    @Test
    fun coordinateTransformsRoundTripAcrossScalesAndOffsets() {
        val cases = listOf(
            Triple(1f, Offset.Zero, Offset(0.25f, 0.75f)),
            Triple(2.5f, Offset(180f, -240f), Offset(0.62f, 0.31f)),
            Triple(4f, Offset(-650f, 920f), Offset(0.12f, 0.88f)),
            Triple(4f, Offset(500f, -400f), Offset(0.5f, 0.5f)),
        )
        for ((scale, pan, normPoint) in cases) {
            val vp = MangaGestureMath.imageToViewport(
                normalizedPoint = normPoint,
                scale = scale,
                panOffset = pan,
                containerSize = container,
                imageSize = portraitImage,
            )
            val roundTrip = MangaGestureMath.viewportToImage(
                viewportPoint = vp,
                scale = scale,
                panOffset = pan,
                containerSize = container,
                imageSize = portraitImage,
            )
            assertEquals("x mismatch at scale=$scale", normPoint.x, roundTrip.x, 1e-4f)
            assertEquals("y mismatch at scale=$scale", normPoint.y, roundTrip.y, 1e-4f)
        }
    }

    @Test
    fun clampOffsetStaysZeroWhenUnzoomedAndBoundsWhenZoomed() {
        val unzoomed = MangaGestureMath.clampOffset(
            offset = Offset(200f, -300f),
            scale = 1f,
            containerSize = container,
            imageSize = portraitImage,
        )
        assertEquals(0f, unzoomed.x, 1e-4f)
        assertEquals(0f, unzoomed.y, 1e-4f)

        // At scale 2f: fitted 1000x1500 -> 2000x3000 inside 1000x1600 -> maxPan = (500, 700).
        val zoomed = MangaGestureMath.clampOffset(
            offset = Offset(999f, -999f),
            scale = 2f,
            containerSize = container,
            imageSize = portraitImage,
        )
        assertEquals(500f, zoomed.x, 1e-3f)
        assertEquals(-700f, zoomed.y, 1e-3f)
    }

    @Test
    fun normalizedRectFromPointsOrdersCornersAndClamps() {
        val p1 = MangaGestureMath.imageToViewport(
            normalizedPoint = Offset(0.7f, 0.8f),
            scale = 2.5f,
            panOffset = Offset(100f, -150f),
            containerSize = container,
            imageSize = portraitImage,
        )
        val p2 = MangaGestureMath.imageToViewport(
            normalizedPoint = Offset(0.3f, 0.2f),
            scale = 2.5f,
            panOffset = Offset(100f, -150f),
            containerSize = container,
            imageSize = portraitImage,
        )
        val box = MangaGestureMath.normalizedRectFromPoints(
            start = p1,
            end = p2,
            scale = 2.5f,
            panOffset = Offset(100f, -150f),
            containerSize = container,
            imageSize = portraitImage,
        )
        assertEquals(0.3f, box.x, 1e-4f)
        assertEquals(0.2f, box.y, 1e-4f)
        assertEquals(0.4f, box.width, 1e-4f)
        assertEquals(0.6f, box.height, 1e-4f)
    }

    @Test
    fun doubleTapTargetCentersOnBubbleAndResetsWhenAlreadyZoomed() {
        val bubble = MangaBox(x = 0.42f, y = 0.35f, width = 0.16f, height = 0.22f)
        val bubbleCenterVp = MangaGestureMath.imageToViewport(
            normalizedPoint = Offset(bubble.x + bubble.width / 2f, bubble.y + bubble.height / 2f),
            scale = 1f,
            panOffset = Offset.Zero,
            containerSize = container,
            imageSize = portraitImage,
        )

        val zoomed = MangaGestureMath.doubleTapTarget(
            tapPoint = bubbleCenterVp,
            currentScale = 1f,
            currentPan = Offset.Zero,
            containerSize = container,
            imageSize = portraitImage,
            tappedBubble = bubble,
        )
        assertTrue(
            "Expected bubble zoom in [2.2, 3.5], got ${zoomed.scale}",
            zoomed.scale in MangaGestureMath.DEFAULT_DOUBLE_TAP_ZOOM..MangaGestureMath.MAX_BUBBLE_ZOOM,
        )
        // Bubble center should map right onto the viewport center (500, 800).
        val mappedCenter = MangaGestureMath.imageToViewport(
            normalizedPoint = Offset(bubble.x + bubble.width / 2f, bubble.y + bubble.height / 2f),
            scale = zoomed.scale,
            panOffset = zoomed.panOffset,
            containerSize = container,
            imageSize = portraitImage,
        )
        assertEquals(container.width / 2f, mappedCenter.x, 1f)
        assertEquals(container.height / 2f, mappedCenter.y, 1f)

        // Second double-tap while zoomed resets cleanly back to 1f at Offset.Zero.
        val reset = MangaGestureMath.doubleTapTarget(
            tapPoint = bubbleCenterVp,
            currentScale = zoomed.scale,
            currentPan = zoomed.panOffset,
            containerSize = container,
            imageSize = portraitImage,
            tappedBubble = bubble,
        )
        assertEquals(1f, reset.scale, 1e-4f)
        assertEquals(Offset.Zero, reset.panOffset)
    }

    @Test
    fun doubleTapTargetWithoutBubbleZoomsToDefaultScaleAndClampsEdgeTap() {
        val edgeTap = Offset(10f, 60f)
        val target = MangaGestureMath.doubleTapTarget(
            tapPoint = edgeTap,
            currentScale = 1f,
            currentPan = Offset.Zero,
            containerSize = container,
            imageSize = portraitImage,
            tappedBubble = null,
        )
        assertEquals(MangaGestureMath.DEFAULT_DOUBLE_TAP_ZOOM, target.scale, 1e-4f)
        val clamped = MangaGestureMath.clampOffset(
            offset = target.panOffset,
            scale = target.scale,
            containerSize = container,
            imageSize = portraitImage,
        )
        assertEquals(clamped.x, target.panOffset.x, 1e-3f)
        assertEquals(clamped.y, target.panOffset.y, 1e-3f)
    }

    @Test
    fun shouldTurnPageAtEdgeRespectsZoomAndPinning() {
        // Below threshold -> no turn.
        assertNull(
            MangaGestureMath.shouldTurnPageAtEdge(
                dragDelta = 40f,
                scale = 1f,
                currentOffsetAxis = 0f,
                maxOffsetAxis = 0f,
                invertDirection = true,
            ),
        )

        // Unzoomed RTL: dragging right (+100) pulls next page from left -> NEXT.
        assertEquals(
            PageTurnDirection.NEXT,
            MangaGestureMath.shouldTurnPageAtEdge(
                dragDelta = 100f,
                scale = 1f,
                currentOffsetAxis = 0f,
                maxOffsetAxis = 0f,
                invertDirection = true,
            ),
        )
        // Unzoomed LTR: dragging right (+100) pulls previous page -> PREVIOUS.
        assertEquals(
            PageTurnDirection.PREVIOUS,
            MangaGestureMath.shouldTurnPageAtEdge(
                dragDelta = 100f,
                scale = 1f,
                currentOffsetAxis = 0f,
                maxOffsetAxis = 0f,
                invertDirection = false,
            ),
        )

        // Zoomed in the middle -> suppressed.
        assertNull(
            MangaGestureMath.shouldTurnPageAtEdge(
                dragDelta = 120f,
                scale = 2.5f,
                currentOffsetAxis = 0f,
                maxOffsetAxis = 500f,
                invertDirection = true,
            ),
        )

        // Zoomed and firmly pinned at positive edge -> fires handoff.
        val edgeTurn = MangaGestureMath.shouldTurnPageAtEdge(
            dragDelta = 120f,
            scale = 2.5f,
            currentOffsetAxis = 498f,
            maxOffsetAxis = 500f,
            invertDirection = true,
        )
        assertNotNull(edgeTurn)
        assertEquals(PageTurnDirection.NEXT, edgeTurn)

        // Zoomed and pinned at negative edge, dragging negative -> PREVIOUS in RTL.
        assertEquals(
            PageTurnDirection.PREVIOUS,
            MangaGestureMath.shouldTurnPageAtEdge(
                dragDelta = -120f,
                scale = 2.5f,
                currentOffsetAxis = -499f,
                maxOffsetAxis = 500f,
                invertDirection = true,
            ),
        )
    }

    @Test
    fun buildSpreadsKeepsCoverSoloAndPairsInRtlOrder() {
        val oddSpreads = MangaGestureMath.buildSpreads(pageCount = 5, coverSingle = true)
        assertEquals(
            listOf(
                MangaSpread(rightPageIndex = 0, leftPageIndex = null),
                MangaSpread(rightPageIndex = 1, leftPageIndex = 2),
                MangaSpread(rightPageIndex = 3, leftPageIndex = 4),
            ),
            oddSpreads,
        )
        assertEquals(0, MangaGestureMath.spreadIndexForPage(oddSpreads, 0))
        assertEquals(1, MangaGestureMath.spreadIndexForPage(oddSpreads, 1))
        assertEquals(1, MangaGestureMath.spreadIndexForPage(oddSpreads, 2))
        assertEquals(2, MangaGestureMath.spreadIndexForPage(oddSpreads, 4))
        assertEquals(3, MangaGestureMath.pageIndexForSpread(oddSpreads, 2))

        val evenSpreads = MangaGestureMath.buildSpreads(pageCount = 4, coverSingle = true)
        assertEquals(
            listOf(
                MangaSpread(rightPageIndex = 0, leftPageIndex = null),
                MangaSpread(rightPageIndex = 1, leftPageIndex = 2),
                MangaSpread(rightPageIndex = 3, leftPageIndex = null),
            ),
            evenSpreads,
        )

        val pairedFromStart = MangaGestureMath.buildSpreads(pageCount = 4, coverSingle = false)
        assertEquals(
            listOf(
                MangaSpread(rightPageIndex = 0, leftPageIndex = 1),
                MangaSpread(rightPageIndex = 2, leftPageIndex = 3),
            ),
            pairedFromStart,
        )
    }

    private val bubble = MangaBubble(
        id = "a",
        box = MangaBox(0f, 0f, 1f, 1f),
        text = "大学",
        characters = MangaBubble.packCharacters(listOf(MangaBox(0f, 0f, 1f, 0.5f), MangaBox(0f, 0.5f, 1f, 0.5f))),
    )

    @Test
    fun hoverLooksUpEachWordOnce() {
        assertTrue(isNewHover(bubble, 0, last = null, selectedBubbleId = null, selectedCharacters = null))
        assertFalse(isNewHover(bubble, 0, last = "a" to 0, selectedBubbleId = null, selectedCharacters = null))
        assertFalse(isNewHover(bubble, 1, last = "a" to 0, selectedBubbleId = "a", selectedCharacters = 0..1))
        assertTrue(isNewHover(bubble, 2, last = "a" to 0, selectedBubbleId = "a", selectedCharacters = 0..1))
        assertFalse(isNewHover(bubble, null, last = null, selectedBubbleId = "a", selectedCharacters = null))
    }

    @Test
    fun aBubbleReadDifferentlyLosesThePlacesOfItsCharacters() {
        assertEquals(bubble.characters, bubble.withNewText("大学", MangaOcrSource.LOCAL_NDL_OCR).characters)
        assertTrue(bubble.withNewText("大字の", MangaOcrSource.LOCAL_NDL_OCR).characters.isEmpty())
    }

    @Test
    fun aZoomedPageMovedToItsEdgeStopsThereAndTheNextSwipeTurns() {
        fun turn(start: Float) = MangaGestureMath.shouldTurnPageAtEdge(
            dragDelta = 200f, scale = 2.5f, currentOffsetAxis = 500f, maxOffsetAxis = 500f, invertDirection = true, startOffsetAxis = start,
        )
        assertNull(turn(start = 0f))
        assertEquals(PageTurnDirection.NEXT, turn(start = 500f))
    }

    @Test
    fun aPanelAsWideAsThePageComesInTwoHalves_onAnUprightScreen() {
        val wide = MangaBox(0.05f, 0.05f, 0.9f, 0.3f)
        val small = MangaBox(0.05f, 0.4f, 0.4f, 0.3f)
        val steps = MangaGestureMath.panelSteps(listOf(wide, small), pageAspect = 0.7f, viewAspect = 0.46f, rightToLeft = true)
        assertEquals(3, steps.size)
        assertEquals("the right half first", 0.95f, steps[0].right, 0.001f)
        assertEquals(0.05f, steps[1].x, 0.001f)
        assertTrue("they overlap", steps[1].right > steps[0].x)
        assertEquals(small, steps[2])
        assertEquals(0.05f, MangaGestureMath.panelSteps(listOf(wide, small), 0.7f, 0.46f, rightToLeft = false)[0].x, 0.001f)
        assertEquals("sideways it is large anyway", listOf(wide, small), MangaGestureMath.panelSteps(listOf(wide, small), 0.7f, 2.1f, rightToLeft = true))
        val high = MangaBox(0.05f, 0.05f, 0.9f, 0.6f)
        assertEquals("too high to be small", listOf(high, small), MangaGestureMath.panelSteps(listOf(high, small), 0.7f, 0.46f, rightToLeft = true))
        assertEquals("the page is one picture", listOf(wide), MangaGestureMath.panelSteps(listOf(wide), 0.7f, 0.46f, rightToLeft = true))
    }

    @Test
    fun aDoublePageStandsAloneAndThePairsGoOnAfterIt() {
        val spreads = MangaGestureMath.buildSpreads(pageCount = 8, coverSingle = true, wide = setOf(4))
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4), listOf(5, 6), listOf(7)), spreads.map { it.pageIndices })
    }

    @Test
    fun aPageAsWideAsTheScreenComesInAtItsTopAndIsReadDownByTaps() {
        val window = Size(2000f, 1000f)
        val content = Size(700f, 1000f)
        val rest = MangaGestureMath.restTarget(MangaPageFit.WIDTH, window, content, startRight = true)
        assertEquals(2000f / 700f, rest.scale, 1e-3f)
        val max = MangaGestureMath.maxPanOffset(rest.scale, window, content)
        assertEquals(max.y, rest.panOffset.y, 1e-3f)

        fun step(forward: Boolean, pan: Offset) = MangaGestureMath.panStep(forward, rightToLeft = true, alsoDown = true, rest.scale, pan, window, content)
        assertEquals(null, step(forward = false, rest.panOffset))
        var pan = rest.panOffset
        var steps = 0
        while (true) pan = step(forward = true, pan)?.also { steps++ } ?: break
        assertEquals(-max.y, pan.y, 1e-3f)
        assertEquals(3, steps)
    }

    @Test
    fun aPageAsHighAsTheScreenIsReadFromItsRight() {
        val window = Size(1000f, 2000f)
        val content = Size(1000f, 1400f)
        val rest = MangaGestureMath.restTarget(MangaPageFit.HEIGHT, window, content, startRight = true)
        assertTrue(rest.panOffset.x < 0f)
        val on = MangaGestureMath.panStep(true, rightToLeft = true, alsoDown = false, rest.scale, rest.panOffset, window, content)!!
        assertEquals(-rest.panOffset.x, on.x, 1e-3f)
        assertEquals(null, MangaGestureMath.panStep(true, rightToLeft = true, alsoDown = false, rest.scale, on, window, content))
        assertEquals(1f, MangaGestureMath.restTarget(MangaPageFit.WIDTH, window, content, startRight = true).scale, 0f)
    }

    @Test
    fun zoomingOutGoesBackToHowThePageCameIn() {
        val rest = ZoomTarget(1.5f, Offset(-10f, 0f))
        val page = Size(1000f, 1400f)
        val window = Size(1000f, 2000f)
        assertEquals(rest, MangaGestureMath.doubleTapTarget(Offset(10f, 10f), 2.5f, Offset.Zero, window, page, rest = rest))
        assertTrue(MangaGestureMath.doubleTapTarget(Offset(10f, 10f), 1.5f, rest.panOffset, window, page, defaultZoom = 2.4f, rest = rest).scale > 2f)
    }
}

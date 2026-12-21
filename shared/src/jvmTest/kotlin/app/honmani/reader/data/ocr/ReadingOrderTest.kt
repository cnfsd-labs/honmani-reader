package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingOrderTest {
    @Test
    fun verticalRlMultiColumnOrdersRightToLeftAndTopToBottom() {
        // Three vertical columns (right x=800, mid x=500, left x=200), each with top & bottom segment.
        val boxes = listOf(
            ReadingBox(index = 0, x1 = 180, y1 = 500, x2 = 220, y2 = 900), // left bottom
            ReadingBox(index = 1, x1 = 480, y1 = 100, x2 = 520, y2 = 450), // mid top
            ReadingBox(index = 2, x1 = 780, y1 = 500, x2 = 820, y2 = 900), // right bottom
            ReadingBox(index = 3, x1 = 180, y1 = 100, x2 = 220, y2 = 450), // left top
            ReadingBox(index = 4, x1 = 780, y1 = 100, x2 = 820, y2 = 450), // right top
            ReadingBox(index = 5, x1 = 480, y1 = 500, x2 = 520, y2 = 900), // mid bottom
        )

        val order = ReadingOrder.reorder(boxes, WritingDirection.VERTICAL_RL)
        assertEquals(listOf(4, 2, 1, 5, 3, 0), order)
    }

    @Test
    fun verticalRlTwoTierLayoutOrdersUpperTierBeforeLowerTier() {
        // Upper tier y=50..420, lower tier y=600..970 (wide 180px Y gap vs 30px column gaps).
        val boxes = listOf(
            ReadingBox(index = 0, x1 = 700, y1 = 600, x2 = 740, y2 = 970), // lower right
            ReadingBox(index = 1, x1 = 630, y1 = 600, x2 = 670, y2 = 970), // lower left
            ReadingBox(index = 2, x1 = 630, y1 = 50, x2 = 670, y2 = 420), // upper left
            ReadingBox(index = 3, x1 = 700, y1 = 50, x2 = 740, y2 = 420), // upper right
        )

        val order = ReadingOrder.reorder(boxes, WritingDirection.VERTICAL_RL)
        assertEquals(listOf(3, 2, 0, 1), order)
    }

    @Test
    fun horizontalTbOrdersTopToBottomAndLeftToRightAcrossColumns() {
        // Two horizontal columns: left col x=50..400, right col x=550..900 (150px X gap vs 20px row gaps).
        val boxes = listOf(
            ReadingBox(index = 0, x1 = 550, y1 = 160, x2 = 900, y2 = 190), // right row 2
            ReadingBox(index = 1, x1 = 50, y1 = 160, x2 = 400, y2 = 190), // left row 2
            ReadingBox(index = 2, x1 = 550, y1 = 100, x2 = 900, y2 = 130), // right row 1
            ReadingBox(index = 3, x1 = 50, y1 = 100, x2 = 400, y2 = 130), // left row 1
        )

        val order = ReadingOrder.reorder(boxes, WritingDirection.HORIZONTAL_TB)
        assertEquals(listOf(3, 1, 2, 0), order)
    }

    @Test
    fun smoothOrderFixesLocalInversions() {
        val boxes = listOf(
            ReadingBox(index = 0, x1 = 700, y1 = 100, x2 = 740, y2 = 300), // top in column
            ReadingBox(index = 1, x1 = 700, y1 = 320, x2 = 740, y2 = 520), // bottom in same column
            ReadingBox(index = 2, x1 = 500, y1 = 100, x2 = 540, y2 = 520), // next column to the left
        )

        // Deliberately inverted within the right column: bottom (1) before top (0).
        val smoothed = ReadingOrder.smoothOrder(listOf(1, 0, 2), boxes, WritingDirection.VERTICAL_RL)
        assertEquals(listOf(0, 1, 2), smoothed)

        // Horizontal same-row inversion: right before left.
        val hBoxes = listOf(
            ReadingBox(index = 0, x1 = 50, y1 = 100, x2 = 200, y2 = 130),
            ReadingBox(index = 1, x1 = 240, y1 = 100, x2 = 400, y2 = 130),
        )
        val hSmoothed = ReadingOrder.smoothOrder(listOf(1, 0), hBoxes, WritingDirection.HORIZONTAL_TB)
        assertEquals(listOf(0, 1), hSmoothed)
    }
}

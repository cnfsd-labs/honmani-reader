package app.honmani.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalTextTest {
    private fun columns(text: String, perColumn: Int) = VerticalText.columns(text, perColumn).map { column -> column.joinToString("") { it.glyph } }

    @Test
    fun closingPunctuationHangsBelowItsColumn() {
        assertEquals(listOf("吾輩は猫︒", "名前"), columns("吾輩は猫。名前", 4))
        // Only one character hangs; the next starts a column like any other.
        assertEquals(listOf("吾輩は猫︒", "﹂と言う"), columns("吾輩は猫。」と言う", 4))
    }

    @Test
    fun aLineBreakStartsAColumn() {
        assertEquals(listOf("一二", "三"), columns("一二\n\n　三", 4))
    }

    @Test
    fun smallKanaAreTold() {
        assertEquals(listOf(false, true, false), VerticalText.columns("待って", 8).single().map { it.small })
    }

    @Test
    fun aLongerPassageIsSetSmaller() {
        val sizes = listOf(30f, 20f, 10f)
        val short = VerticalText.fit("猫".repeat(10), 300f, 400f, sizes)
        val long = VerticalText.fit("猫".repeat(200), 300f, 400f, sizes)
        assertEquals(30f, short.size)
        assertTrue(long.size < short.size)
        assertTrue(long.columns.size * long.size * VerticalText.COLUMN_PITCH <= 300f)
    }
}

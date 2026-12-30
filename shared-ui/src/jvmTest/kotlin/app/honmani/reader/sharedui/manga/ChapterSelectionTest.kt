package app.honmani.reader.sharedui.manga

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterSelectionTest {
    private val listed = listOf("1", "2", "3", "4", "5", "6")

    @Test
    fun aSecondLongPressTakesThoseInBetween() {
        assertEquals(setOf("2"), selectedUpTo(listed, emptySet(), "2"))
        assertEquals(setOf("2", "3", "4", "5"), selectedUpTo(listed, setOf("2"), "5"))
        assertEquals(setOf("1", "2", "3", "6"), selectedUpTo(listed, setOf("3", "6"), "1"))
    }

    @Test
    fun aSelectedOneIsLetGoAlone() = assertEquals(setOf("2", "4"), selectedUpTo(listed, setOf("2", "3", "4"), "3"))
}

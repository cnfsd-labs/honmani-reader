package app.honmani.reader.widget

import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.stats.GoalProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetModelTest {
    private fun book(id: Long, openedAt: Long?, progress: Float = 0f, hidden: Boolean = false, cover: String? = null) = BookEntity(
        id = id,
        contentHash = "hash$id",
        title = "本$id",
        format = BookFormat.EPUB,
        fileName = "$id.epub",
        coverFileName = cover,
        addedAt = 0,
        lastOpenedAt = openedAt,
        progress = progress,
        hidden = hidden,
    )

    private val noCover: (BookEntity) -> String? = { null }

    @Test
    fun continuesTheBookOpenedLast() {
        val model = WidgetModel.assemble(
            listOf(book(1, 100), book(2, 300, progress = 0.426f, cover = "c.jpg"), book(3, null), book(4, 500, hidden = true)),
            { it.coverFileName?.let { name -> "/covers/$name" } },
            due = 0,
            goal = null,
        )
        assertEquals(WidgetBook(2, "本2", 43, "/covers/c.jpg"), model.book)
    }

    @Test
    fun noBookWhenNoneWasOpened() {
        assertNull(WidgetModel.assemble(listOf(book(1, null)), noCover, due = 0, goal = null).book)
    }

    @Test
    fun percentStaysWithinZeroToHundred() {
        assertEquals(100, WidgetModel.assemble(listOf(book(1, 1, progress = 1.2f)), noCover, 0, null).book?.percent)
    }

    @Test
    fun dueCountIsPassedOnAndNeverNegative() {
        assertEquals(7, WidgetModel.assemble(emptyList(), noCover, due = 7, goal = null).due)
        assertEquals(0, WidgetModel.assemble(emptyList(), noCover, due = -1, goal = null).due)
    }

    @Test
    fun goalShowsMinutesTodayAgainstTheGoal() {
        val goal = WidgetModel.assemble(emptyList(), noCover, 0, GoalProgress(goalMinutes = 20, secondsToday = 10 * 60 + 30, streak = 0)).goal!!
        assertEquals(10, goal.minutesToday)
        assertEquals(20, goal.goalMinutes)
        assertFalse(goal.met)
        assertEquals(0.525f, goal.fraction, 0.001f)
    }

    @Test
    fun goalMet() {
        val goal = WidgetModel.assemble(emptyList(), noCover, 0, GoalProgress(goalMinutes = 10, secondsToday = 15 * 60, streak = 3)).goal!!
        assertTrue(goal.met)
        assertEquals(1f, goal.fraction, 0f)
    }

    @Test
    fun noGoalWhileItIsOff() {
        assertNull(WidgetModel.assemble(emptyList(), noCover, 0, null).goal)
    }

    @Test
    fun hourlyRefreshOnlyWithTheSwitchOnAndAWidgetPlaced() {
        assertTrue(HourlyRefreshRule.shouldSchedule(switchOn = true, widgetCount = 1))
        assertTrue(HourlyRefreshRule.shouldSchedule(switchOn = true, widgetCount = 3))
        assertFalse(HourlyRefreshRule.shouldSchedule(switchOn = true, widgetCount = 0))
        assertFalse(HourlyRefreshRule.shouldSchedule(switchOn = false, widgetCount = 2))
        assertFalse(HourlyRefreshRule.shouldSchedule(switchOn = false, widgetCount = 0))
    }
}

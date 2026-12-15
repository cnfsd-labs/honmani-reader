package app.honmani.reader.ui.stats

import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.WeekSpeed
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartSummaryTest {
    private val start = LocalDate.of(2026, 10, 12)

    private fun bars(vararg minutes: Long) =
        minutes.mapIndexed { i, m -> DayTotal(start.plusDays(i.toLong()), m * 60, m * 100) }

    @Test
    fun totalAndHighestBar() {
        val summary = barSummary(bars(10, 45, 0, 30))

        assertEquals(85 * 60L, summary.totalSeconds)
        assertEquals(start.plusDays(1), summary.highest?.day)
    }

    @Test
    fun equalBars_theLatestIsTheHighest() {
        assertEquals(start.plusDays(3), barSummary(bars(45, 10, 0, 45)).highest?.day)
    }

    @Test
    fun withoutAnyTime_thereIsNoHighest() {
        val summary = barSummary(bars(0, 0, 0))

        assertEquals(0L, summary.totalSeconds)
        assertNull(summary.highest)
        assertNull(barSummary(emptyList()).highest)
    }

    private fun weeks(vararg speeds: Long?) = speeds.mapIndexed { i, speed -> WeekSpeed(start.plusWeeks(i.toLong()), speed) }

    @Test
    fun theFastestWeek_skipsWeeksWithoutASpeed() {
        assertEquals(start.plusWeeks(2), fastestWeek(weeks(800, null, 1_200, 900, null))?.start)
    }

    @Test
    fun equalWeeks_theLatestIsTheFastest() {
        assertEquals(start.plusWeeks(2), fastestWeek(weeks(1_200, null, 1_200))?.start)
    }

    @Test
    fun noWeekMeasured_noFastest() {
        assertNull(fastestWeek(weeks(null, null)))
        assertNull(fastestWeek(emptyList()))
    }
}

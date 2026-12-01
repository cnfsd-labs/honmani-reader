package app.honmani.reader.ui.progress

import app.honmani.reader.data.stats.ReadingSummary
import app.honmani.reader.data.stats.SummaryPeriod
import app.honmani.reader.data.stats.SummarySpan
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SummaryScreenTest {
    private val november = SummaryPeriod.of(SummarySpan.MONTH, LocalDate.of(2026, 11, 5))
    private val december = SummaryPeriod.of(SummarySpan.MONTH, LocalDate.of(2026, 12, 5))

    private fun summary(period: SummaryPeriod, seconds: Long = 600) = ReadingSummary(
        period = period, seconds = seconds, characters = 0, booksFinished = 0, newWords = 0, topLookup = null,
        bestStreak = 0, levelBefore = 0, levelAfter = 0, busiestDay = null, busiestSeconds = 0,
    )

    @Test
    fun shareOnlyTheSummaryOfThePeriodShown() {
        assertTrue(canShare(summary(december), december))
        // The previous month's summary while December's loads.
        assertFalse(canShare(summary(november), december))
        assertFalse(canShare(null, december))
        assertFalse(canShare(summary(december, seconds = 0), december))
    }

    @Test
    fun theMonthNameFollowsThePhonesLocale() {
        val day = LocalDate.of(2026, 12, 1)
        assertEquals("December 2026", monthName(day, Locale.ENGLISH))
        assertEquals("2026年12月", monthName(day, Locale.JAPANESE))
    }
}

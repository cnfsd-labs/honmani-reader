package app.honmani.reader.review

import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewReminderTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test
    fun laterTodayOrTomorrow() {
        val now = ZonedDateTime.of(2026, 12, 28, 17, 30, 0, 0, berlin)
        assertEquals(Duration.ofMinutes(30), untilReminder(now, 18))
        assertEquals(Duration.ofHours(13).plusMinutes(30), untilReminder(now, 7))
        assertEquals(Duration.ofDays(1), untilReminder(now.withHour(18).withMinute(0), 18))
    }

    @Test
    fun itStaysAtItsHourWhenTheClockChanges() {
        // The night to 29 March 2026 has 23 hours in Berlin.
        assertEquals(Duration.ofHours(23), untilReminder(ZonedDateTime.of(2026, 3, 28, 18, 0, 0, 0, berlin), 18))
    }
}

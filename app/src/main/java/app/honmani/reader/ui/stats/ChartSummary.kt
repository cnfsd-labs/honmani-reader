package app.honmani.reader.ui.stats

import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.WeekSpeed

/** What a bar chart's total and its tallest bar say, for the line under the chart. */
internal data class BarSummary(val totalSeconds: Long, val highest: DayTotal?)

/** The time over all [bars] and the bar with the most time (the latest of equal ones); no highest without any time. */
internal fun barSummary(bars: List<DayTotal>): BarSummary {
    var highest: DayTotal? = null
    for (bar in bars) {
        if (bar.seconds > 0 && (highest == null || bar.seconds >= highest.seconds)) highest = bar
    }
    return BarSummary(bars.sumOf { it.seconds }, highest)
}

/** The week with the highest speed (the latest of equal ones); null when no week has a speed. */
internal fun fastestWeek(weeks: List<WeekSpeed>): WeekSpeed? {
    var fastest: WeekSpeed? = null
    for (week in weeks) {
        val speed = week.charactersPerHour ?: continue
        if (fastest == null || speed >= (fastest.charactersPerHour ?: 0L)) fastest = week
    }
    return fastest
}

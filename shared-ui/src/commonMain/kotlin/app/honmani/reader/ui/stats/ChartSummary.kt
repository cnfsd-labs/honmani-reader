package app.honmani.reader.ui.stats

import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.WeekValue

/** What a bar chart's total and its tallest bar say, for the line under the chart. */
data class BarSummary(val totalSeconds: Long, val highest: DayTotal?)

/** The time over all [bars] and the bar with the most time (the latest of equal ones); no highest without any time. */
fun barSummary(bars: List<DayTotal>): BarSummary {
    var highest: DayTotal? = null
    for (bar in bars) {
        if (bar.seconds > 0 && (highest == null || bar.seconds >= highest.seconds)) highest = bar
    }
    return BarSummary(bars.sumOf { it.seconds }, highest)
}

/** The week with the highest value (the latest of equal ones); null when no week has one. */
fun highestWeek(weeks: List<WeekValue>): WeekValue? = weeks.filter { it.value != null }.let { all -> all.lastOrNull { week -> all.all { it.value!! <= week.value!! } } }

/** The week with the lowest value (the latest of equal ones); null when no week has one. */
fun lowestWeek(weeks: List<WeekValue>): WeekValue? = weeks.filter { it.value != null }.let { all -> all.lastOrNull { week -> all.all { it.value!! >= week.value!! } } }

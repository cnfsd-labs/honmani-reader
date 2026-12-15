package app.honmani.reader.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.data.stats.PersonalRecords
import app.honmani.reader.data.stats.Trend
import app.honmani.reader.data.stats.WeekRecap
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import kotlin.math.abs

/**
 * What changed in the last 7 days: time, characters and days read, each against the 7 days before. Plain
 * counts, never a verdict: reading less is not coloured as bad.
 */
@Composable
internal fun RecapCard(recap: WeekRecap) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                stringResource(R.string.progress_recap_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            if (recap.seconds == 0L && recap.characters == 0L) {
                Text(stringResource(R.string.progress_recap_nothing), style = MaterialTheme.typography.bodyMedium)
            }
            val compare = recap.hasEarlier
            InsightRow(
                label = stringResource(R.string.progress_recap_time),
                value = duration(recap.seconds),
                trend = recap.timeTrend.takeIf { compare },
                change = { changeText(recap.timeTrend, duration(abs(recap.secondsChange))) },
            )
            InsightRow(
                label = stringResource(R.string.progress_recap_characters),
                value = characters(recap.characters),
                trend = recap.charactersTrend.takeIf { compare },
                change = { changeText(recap.charactersTrend, characters(abs(recap.charactersChange))) },
            )
            InsightRow(
                label = stringResource(R.string.progress_recap_days),
                value = stringResource(R.string.stats_days_of_week, recap.daysRead),
                trend = recap.daysTrend.takeIf { compare },
                change = {
                    val days = abs(recap.daysChange)
                    changeText(recap.daysTrend, pluralStringResource(R.plurals.stats_days, days, days))
                },
            )
        }
    }
}

/** "3 h more than the 7 days before"; [amount] is the size of the change, without a sign. */
@Composable
private fun changeText(trend: Trend, amount: String): String = when (trend) {
    Trend.UP -> stringResource(R.string.progress_recap_more, amount)
    Trend.DOWN -> stringResource(R.string.progress_recap_less, amount)
    Trend.SAME -> stringResource(R.string.progress_recap_same)
}

/** A label and its value on one line, the change (if any) under them; one stop for a screen reader, without the arrow. */
@Composable
private fun InsightRow(label: String, value: String, trend: Trend?, change: @Composable () -> String) {
    val changeLine = if (trend != null) change() else null
    val arrow = when (trend) {
        Trend.UP -> "▲ "
        Trend.DOWN -> "▼ "
        else -> ""
    }
    val description = listOfNotNull(label, value, changeLine).joinToString(", ")
    Column(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        if (changeLine != null) {
            Text(arrow + changeLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The reader's bests over every recorded day: the longest streak, the day with the most time and the day
 * with the most characters. A record that is today's, or a streak that is still going, is marked.
 */
@Composable
internal fun RecordsCard(records: PersonalRecords?) {
    if (records == null) return
    val dateFormat = remember { mediumDateFormat() }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                stringResource(R.string.progress_records_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            val start = records.longestStreakStart
            val end = records.longestStreakEnd
            if (start != null && end != null) {
                RecordRow(
                    label = stringResource(R.string.progress_record_streak),
                    value = pluralStringResource(R.plurals.stats_days, records.longestStreak, records.longestStreak),
                    detail = when {
                        records.onStreakRecord -> stringResource(R.string.progress_record_now)
                        start == end -> end.format(dateFormat)
                        else -> stringResource(R.string.progress_record_range, start.format(dateFormat), end.format(dateFormat))
                    },
                    marked = records.onStreakRecord,
                )
            }
            records.busiestDay?.let { day ->
                RecordRow(
                    label = stringResource(R.string.progress_record_busiest),
                    value = duration(records.busiestSeconds),
                    detail = if (records.busiestIsToday) stringResource(R.string.progress_record_today) else day.format(dateFormat),
                    marked = records.busiestIsToday,
                )
            }
            records.mostCharactersDay?.let { day ->
                RecordRow(
                    label = stringResource(R.string.progress_record_characters),
                    value = characters(records.mostCharacters),
                    detail = if (records.mostCharactersIsToday) stringResource(R.string.progress_record_today) else day.format(dateFormat),
                    marked = records.mostCharactersIsToday,
                )
            }
        }
    }
}

/** A record: its label and value on a line, when it was set below; [marked] stresses a record that is on now. */
@Composable
private fun RecordRow(label: String, value: String, detail: String, marked: Boolean) {
    val description = "$label, $value, $detail"
    Column(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleMedium)
        }
        Text(
            detail,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (marked) FontWeight.SemiBold else null,
            color = if (marked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

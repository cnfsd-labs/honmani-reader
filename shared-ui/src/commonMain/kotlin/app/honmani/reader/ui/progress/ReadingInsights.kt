package app.honmani.reader.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.stats.PersonalRecords
import app.honmani.reader.data.stats.Trend
import app.honmani.reader.data.stats.WeekRecap
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.progress_recap_characters
import app.honmani.reader.sharedui.resources.progress_recap_compared
import app.honmani.reader.sharedui.resources.progress_recap_days
import app.honmani.reader.sharedui.resources.progress_recap_less
import app.honmani.reader.sharedui.resources.progress_recap_more
import app.honmani.reader.sharedui.resources.progress_recap_nothing
import app.honmani.reader.sharedui.resources.progress_recap_same
import app.honmani.reader.sharedui.resources.progress_recap_time
import app.honmani.reader.sharedui.resources.progress_recap_title
import app.honmani.reader.sharedui.resources.progress_record_busiest
import app.honmani.reader.sharedui.resources.progress_record_characters
import app.honmani.reader.sharedui.resources.progress_record_now
import app.honmani.reader.sharedui.resources.progress_record_range
import app.honmani.reader.sharedui.resources.progress_record_streak
import app.honmani.reader.sharedui.resources.progress_record_today
import app.honmani.reader.sharedui.resources.progress_records_title
import app.honmani.reader.sharedui.resources.stats_days
import app.honmani.reader.sharedui.resources.stats_days_of_week
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * What changed in the last 7 days: time, characters and days read, each against the 7 days before. Plain
 * counts, never a verdict: reading less is not coloured as bad.
 */
@Composable
fun RecapCard(recap: WeekRecap) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            val compare = recap.hasEarlier
            FlowRow(itemVerticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(Res.string.progress_recap_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { heading() },
                )
                // Said once here, so each line needs only its arrow and number.
                if (compare) {
                    Text(
                        stringResource(Res.string.progress_recap_compared),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (recap.seconds == 0L && recap.characters == 0L) {
                Text(stringResource(Res.string.progress_recap_nothing), style = MaterialTheme.typography.bodyMedium)
            }
            InsightRow(
                label = stringResource(Res.string.progress_recap_time),
                value = duration(recap.seconds),
                trend = recap.timeTrend.takeIf { compare },
                amount = duration(abs(recap.secondsChange)),
            )
            InsightRow(
                label = stringResource(Res.string.progress_recap_characters),
                value = characters(recap.characters),
                trend = recap.charactersTrend.takeIf { compare },
                amount = number(abs(recap.charactersChange)),
            )
            InsightRow(
                label = stringResource(Res.string.progress_recap_days),
                value = stringResource(Res.string.stats_days_of_week, recap.daysRead),
                trend = recap.daysTrend.takeIf { compare },
                amount = number(abs(recap.daysChange).toLong()),
            )
        }
    }
}

/** "3 h more"; [amount] is the size of the change, without a sign. */
@Composable
private fun changeText(trend: Trend, amount: String): String = when (trend) {
    Trend.UP -> stringResource(Res.string.progress_recap_more, amount)
    Trend.DOWN -> stringResource(Res.string.progress_recap_less, amount)
    Trend.SAME -> stringResource(Res.string.progress_recap_same)
}

/** A label, how it changed ("▲ 1 h 2 min") and its value on one line; one stop for a screen reader, in words. */
@Composable
private fun InsightRow(label: String, value: String, trend: Trend?, amount: String) {
    val description = listOfNotNull(label, value, trend?.let { changeText(it, amount) }).joinToString(", ")
    val change = when (trend) {
        Trend.UP -> "▲ $amount"
        Trend.DOWN -> "▼ $amount"
        Trend.SAME -> "="
        null -> null
    }
    FlowRow(
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        if (change != null) {
            Text(
                change,
                style = MaterialTheme.typography.labelMedium,
                color = if (trend == Trend.UP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

/**
 * The reader's bests over every recorded day: the longest streak, the day with the most time and the day
 * with the most characters. A record that is today's, or a streak that is still going, is marked.
 */
@Composable
fun RecordsCard(records: PersonalRecords?) {
    if (records == null) return
    val dateFormat = remember { mediumDateFormat() }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                stringResource(Res.string.progress_records_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            val start = records.longestStreakStart
            val end = records.longestStreakEnd
            if (start != null && end != null) {
                RecordRow(
                    label = stringResource(Res.string.progress_record_streak),
                    value = pluralStringResource(Res.plurals.stats_days, records.longestStreak, records.longestStreak),
                    detail = when {
                        records.onStreakRecord -> stringResource(Res.string.progress_record_now)
                        start == end -> end.format(dateFormat)
                        else -> stringResource(Res.string.progress_record_range, start.format(dateFormat), end.format(dateFormat))
                    },
                    marked = records.onStreakRecord,
                )
            }
            records.busiestDay?.let { day ->
                RecordRow(
                    label = stringResource(Res.string.progress_record_busiest),
                    value = duration(records.busiestSeconds),
                    detail = if (records.busiestIsToday) stringResource(Res.string.progress_record_today) else day.format(dateFormat),
                    marked = records.busiestIsToday,
                )
            }
            records.mostCharactersDay?.let { day ->
                RecordRow(
                    label = stringResource(Res.string.progress_record_characters),
                    value = characters(records.mostCharacters),
                    detail = if (records.mostCharactersIsToday) stringResource(Res.string.progress_record_today) else day.format(dateFormat),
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

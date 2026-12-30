package app.honmani.reader.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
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
import app.honmani.reader.sharedui.resources.progress_recap_less
import app.honmani.reader.sharedui.resources.progress_recap_line
import app.honmani.reader.sharedui.resources.progress_recap_more
import app.honmani.reader.sharedui.resources.progress_recap_nothing
import app.honmani.reader.sharedui.resources.progress_recap_same
import app.honmani.reader.sharedui.resources.progress_recap_title
import app.honmani.reader.sharedui.resources.progress_record_busiest
import app.honmani.reader.sharedui.resources.progress_record_characters
import app.honmani.reader.sharedui.resources.progress_record_now
import app.honmani.reader.sharedui.resources.progress_record_range
import app.honmani.reader.sharedui.resources.progress_record_streak
import app.honmani.reader.sharedui.resources.progress_record_today
import app.honmani.reader.sharedui.resources.progress_records_title
import app.honmani.reader.sharedui.resources.stats_days
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.stats.WeekStampRow
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The last 7 days in a line, with how the time compares to the 7 days before; opens the statistics.
 * Plain counts, never a verdict: reading less is not coloured as bad.
 */
@Composable
fun RecapCard(recap: WeekRecap, onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(Res.string.progress_recap_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        if (recap.seconds == 0L && recap.characters == 0L) {
                            stringResource(Res.string.progress_recap_nothing)
                        } else {
                            pluralStringResource(Res.plurals.progress_recap_line, recap.daysRead, duration(recap.seconds), recap.daysRead)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (recap.hasEarlier) {
                        val amount = duration(abs(recap.secondsChange))
                        Text(
                            when (recap.timeTrend) {
                                Trend.UP -> stringResource(Res.string.progress_recap_more, amount)
                                Trend.DOWN -> stringResource(Res.string.progress_recap_less, amount)
                                Trend.SAME -> stringResource(Res.string.progress_recap_same)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (recap.timeTrend == Trend.UP) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Every day with reading, where the reader sees it each time: the next empty place asks to be filled.
            val locale = LocalLocale.current.platformLocale
            Row(Modifier.clearAndSetSemantics {}) {
                WeekStampRow(recap.days, remember(locale) { DateTimeFormatter.ofPattern("EEE", locale) }, fresh = false)
            }
        }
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

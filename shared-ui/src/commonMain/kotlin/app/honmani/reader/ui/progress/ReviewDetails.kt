package app.honmani.reader.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.review.ReviewSummary
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.progress_retention_value
import app.honmani.reader.sharedui.resources.progress_review_coming
import app.honmani.reader.sharedui.resources.progress_review_coming_note
import app.honmani.reader.sharedui.resources.progress_review_day
import app.honmani.reader.sharedui.resources.progress_review_in_review_note
import app.honmani.reader.sharedui.resources.progress_review_month
import app.honmani.reader.sharedui.resources.progress_review_per_day
import app.honmani.reader.sharedui.resources.progress_review_remembered_firm
import app.honmani.reader.sharedui.resources.progress_review_remembered_note
import app.honmani.reader.sharedui.resources.progress_review_remembered_nothing
import app.honmani.reader.sharedui.resources.progress_review_remembered_of
import app.honmani.reader.sharedui.resources.progress_review_remembered_title
import app.honmani.reader.sharedui.resources.progress_review_remembered_young
import app.honmani.reader.sharedui.resources.progress_reviews
import app.honmani.reader.sharedui.resources.review_start
import app.honmani.reader.sharedui.resources.stats_today
import app.honmani.reader.ui.PullDownSheet
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val BARS_HEIGHT = 96.dp

/** Behind the review card: the cards of the coming days, what its figures count, and Start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReviewDetails(reviews: ReviewSummary, onReview: () -> Unit, onDismiss: () -> Unit) {
    PullDownSheet(onDismiss = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(stringResource(Res.string.progress_reviews), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (reviews.forecast.isNotEmpty()) {
                Text(stringResource(Res.string.progress_review_coming), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Forecast(reviews.forecast)
                Note(stringResource(Res.string.progress_review_coming_note))
            }
            // Beyond the week only once something waits there.
            if (reviews.month.drop(reviews.forecast.size).any { it > 0 }) {
                Text(pluralStringResource(Res.plurals.progress_review_month, reviews.month.size, reviews.month.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Month(reviews.month)
            }
            if (reviews.retention != null) {
                Text(stringResource(Res.string.progress_review_remembered_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Remembered(stringResource(Res.string.progress_review_remembered_young), reviews.retentionYoung)
                Remembered(stringResource(Res.string.progress_review_remembered_firm), reviews.retentionFirm)
            }
            if (reviews.retention != null) Note(pluralStringResource(Res.plurals.progress_review_remembered_note, reviews.retentionReviews, reviews.retentionReviews))
            Note(stringResource(Res.string.progress_review_in_review_note))
            if (reviews.due > 0) {
                Button(onClick = onReview, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(Res.string.review_start)) }
            }
        }
    }
}

/** The share remembered of one group of words, with how many reviews it rests on. */
@Composable
private fun Remembered(label: String, share: Pair<Double, Int>?) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.weight(1f)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Note(share?.let { pluralStringResource(Res.plurals.progress_review_remembered_of, it.second, it.second) } ?: stringResource(Res.string.progress_review_remembered_nothing))
    }
    if (share != null) Text(stringResource(Res.string.progress_retention_value, (share.first * 100).roundToInt()), style = MaterialTheme.typography.titleLarge)
}

/** A thin bar per day, with the days at both ends named and how many cards that makes a day. */
@Composable
private fun Month(days: List<Int>) {
    val locale = LocalLocale.current.platformLocale
    val date = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    val clock = LocalHonmaniContainer.current.dayClock
    val last = remember(days.size) { clock.today().plusDays(days.size - 1L) }
    val most = days.max().coerceAtLeast(1)
    val perDay = (days.sum().toDouble() / days.size).roundToInt()
    val spoken = pluralStringResource(Res.plurals.progress_review_per_day, perDay, perDay)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) {
            for (cards in days) Box(
                Modifier
                    .weight(1f)
                    .height((BARS_HEIGHT * 0.6f * (cards.toFloat() / most)).coerceAtLeast(2.dp))
                    .background(if (cards > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)),
            )
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.stats_today), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(last.format(date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Note(spoken)
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** One bar per day with its number of cards above and its weekday below, today first. */
@Composable
internal fun Forecast(days: List<Int>) {
    val locale = LocalLocale.current.platformLocale
    // Two weeks: one letter a day.
    val narrow = days.size > 7
    val weekday = remember(locale, narrow) { DateTimeFormatter.ofPattern(if (narrow) "EEEEE" else "EEE", locale) }
    // Until the hour the day starts at, "today" is still the evening before.
    val today = LocalHonmaniContainer.current.dayClock.today()
    val most = days.max().coerceAtLeast(1)
    Row(horizontalArrangement = Arrangement.spacedBy(if (narrow) 4.dp else 8.dp), verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
        days.forEachIndexed { index, cards ->
            val name = if (index == 0 && !narrow) stringResource(Res.string.stats_today) else today.plusDays(index.toLong()).format(weekday)
            val spoken = pluralStringResource(Res.plurals.progress_review_day, cards, name, cards)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken },
            ) {
                // A row of zeros says less than the empty lines under it.
                Text(if (cards > 0) cards.toString() else "", style = if (narrow) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge, maxLines = 1)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(((if (narrow) BARS_HEIGHT * 0.7f else BARS_HEIGHT) * (cards.toFloat() / most)).coerceAtLeast(2.dp))
                        .background(if (cards > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)),
                )
                Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, textAlign = TextAlign.Center)
            }
        }
    }
}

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
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.progress_review_coming
import app.honmani.reader.sharedui.resources.progress_review_coming_note
import app.honmani.reader.sharedui.resources.progress_review_day
import app.honmani.reader.sharedui.resources.progress_review_in_review_note
import app.honmani.reader.sharedui.resources.progress_review_remembered_note
import app.honmani.reader.sharedui.resources.progress_reviews
import app.honmani.reader.sharedui.resources.review_start
import app.honmani.reader.sharedui.resources.stats_today
import app.honmani.reader.ui.PullDownSheet
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
            if (reviews.retention != null) Note(pluralStringResource(Res.plurals.progress_review_remembered_note, reviews.retentionReviews, reviews.retentionReviews))
            Note(stringResource(Res.string.progress_review_in_review_note))
            if (reviews.due > 0) {
                Button(onClick = onReview, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(Res.string.review_start)) }
            }
        }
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
    val today = remember { LocalDate.now() }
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
                Text(cards.toString(), style = if (narrow) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge, maxLines = 1)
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

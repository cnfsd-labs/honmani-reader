package app.honmani.reader.ui.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReviewHistory
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.review_forgot
import app.honmani.reader.sharedui.resources.review_got_it
import app.honmani.reader.sharedui.resources.word_history_after
import app.honmani.reader.sharedui.resources.word_history_chance
import app.honmani.reader.sharedui.resources.word_history_first
import app.honmani.reader.sharedui.resources.word_history_forgotten
import app.honmani.reader.sharedui.resources.word_history_lasts
import app.honmani.reader.sharedui.resources.word_history_lasts_days
import app.honmani.reader.sharedui.resources.word_history_none
import app.honmani.reader.sharedui.resources.word_history_once
import app.honmani.reader.sharedui.resources.word_history_reviews
import app.honmani.reader.sharedui.resources.word_history_spread
import app.honmani.reader.sharedui.resources.word_history_title
import app.honmani.reader.sharedui.resources.word_history_twice
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.theme.gotItColors
import app.honmani.reader.ui.theme.ja
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How the reviews of a word went: how firmly it sits by now, and every answer with its day. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WordHistorySheet(wordId: Long, expression: String, onDismiss: () -> Unit) {
    val repository = LocalHonmaniContainer.current.reviewRepository
    val history by produceState<ReviewHistory?>(null, wordId) { value = repository.history(wordId) }
    val locale = LocalLocale.current.platformLocale
    val date = remember(locale) { DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale) }
    PullDownSheet(onDismiss = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title") {
                Text(stringResource(Res.string.word_history_title, expression), style = MaterialTheme.typography.titleLarge.ja(), modifier = Modifier.semantics { heading() })
            }
            val shown = history ?: return@LazyColumn
            if (shown.reviews.isEmpty()) {
                item(key = "none") { Text(stringResource(if (wordId in repository.passedOnce()) Res.string.word_history_once else Res.string.word_history_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            item(key = "figures") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (shown.reviews.isNotEmpty()) {
                        Figure(stringResource(Res.string.word_history_reviews), shown.reviews.size.toString())
                        Figure(stringResource(Res.string.word_history_forgotten), shown.forgotten.toString())
                    }
                    shown.days?.let { Figure(stringResource(Res.string.word_history_lasts), pluralStringResource(Res.plurals.word_history_lasts_days, it, it)) }
                    if (shown.days != null) {
                        Text(stringResource(Res.string.word_history_spread), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    shown.chance?.let { Figure(stringResource(Res.string.word_history_chance), "${(it * 100).roundToInt()}%") }
                }
            }
            // The day a new word was asked twice: only the second answer is in the list.
            if (shown.reviews.isNotEmpty() && wordId in repository.passedOnce()) {
                item(key = "twice") { Text(stringResource(Res.string.word_history_twice), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(shown.reviews, key = { it.id }) { review ->
                val forgot = review.grade == Grade.AGAIN.value
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(date.format(Instant.ofEpochMilli(review.at).atZone(ZoneId.systemDefault())), style = MaterialTheme.typography.bodyMedium)
                        val days = review.elapsedDays.roundToInt()
                        val after = when {
                            review.elapsedDays <= 0.0 -> stringResource(Res.string.word_history_first)
                            days > 0 -> pluralStringResource(Res.plurals.word_history_after, days, days)
                            else -> null
                        }
                        if (after != null) Text(after, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        stringResource(if (forgot) Res.string.review_forgot else Res.string.review_got_it),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (forgot) MaterialTheme.colorScheme.error else gotItColors().primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

package app.honmani.reader.ui.progress

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.NowReadable
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordProgress
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.now_readable_check
import app.honmani.reader.sharedui.resources.now_readable_then
import app.honmani.reader.sharedui.resources.now_readable_title
import app.honmani.reader.sharedui.resources.review_open_in_book
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A sentence of the day with several words the reader once looked up and knows by now; a tap shows which. Nothing without one. */
@Composable
internal fun NowReadableCard(onOpenPlace: (bookId: Long, position: Long) -> Unit) {
    val container = LocalHonmaniContainer.current
    val shown by produceState<Pair<NowReadable, List<WordEntity>>?>(null, container) {
        val today = container.dayClock.today()
        val progress = container.wordKnowledge.first().progress
        val known = progress.filterValues { it.steps >= WordProgress.KNOWN }.keys
        value = container.wordRepository.nowReadable(known, settled = container.dayClock.start(today.minusDays(SETTLED_DAYS)), today)
    }
    val (sentence, words) = shown ?: return
    var checking by rememberSaveable(sentence.sentence) { mutableStateOf(false) }
    val mark = MaterialTheme.colorScheme.primary
    val text = remember(sentence, checking, mark) {
        buildAnnotatedString {
            append(sentence.sentence)
            if (checking) {
                for (lookup in sentence.lookups) {
                    val end = lookup.surfaceEnd.coerceAtMost(sentence.sentence.length)
                    if (lookup.surfaceStart in 0 until end) addStyle(SpanStyle(color = mark), lookup.surfaceStart, end)
                }
            }
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)
                .then(if (LocalMotionEnabled.current) Modifier.animateContentSize() else Modifier),
        ) {
            Text(
                stringResource(Res.string.now_readable_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Text(text, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif).ja())
            Text(
                pluralStringResource(
                    Res.plurals.now_readable_then,
                    words.size,
                    container.dayClock.date(sentence.readAt).format(mediumDateFormat()),
                    words.size,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (checking) {
                for (word in words) {
                    Column {
                        Text(
                            if (word.reading.isEmpty() || word.reading == word.expression) word.expression else "${word.expression}　${word.reading}",
                            style = MaterialTheme.typography.titleMedium.ja(),
                        )
                        Text(
                            word.gloss,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                val place = sentence.lookups.firstNotNullOfOrNull { lookup -> lookup.bookId?.let { book -> lookup.position?.let { book to it } } }
                if (checking && place != null) {
                    TextButton(onClick = { onOpenPlace(place.first, place.second) }) { Text(stringResource(Res.string.review_open_in_book)) }
                }
                if (!checking) TextButton(onClick = { checking = true }) { Text(stringResource(Res.string.now_readable_check)) }
            }
        }
    }
}

/** What was looked up in the last two weeks may be remembered from then. */
private const val SETTLED_DAYS = 14L

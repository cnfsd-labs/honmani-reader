package app.honmani.reader.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.EarlierMeeting
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.lookup_met_before
import app.honmani.reader.sharedui.resources.lookup_met_before_in
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.theme.ja
import java.time.Instant
import java.time.ZoneId
import org.jetbrains.compose.resources.stringResource

/**
 * The sentence a word was last looked up in, when that was another one than [sentence] (the one on
 * screen): remembering where a word was met is half of remembering the word. Nothing for a word
 * met for the first time.
 */
@Composable
internal fun MetBefore(expression: String, reading: String, sentence: String) {
    val words = LocalHonmaniContainer.current.wordRepository
    val meeting by produceState<EarlierMeeting?>(null, expression, reading, sentence) {
        value = words.metBefore(expression, reading, sentence)
    }
    val met = meeting ?: return
    val date = remember(met.metAt) {
        mediumDateFormat().format(Instant.ofEpochMilli(met.metAt).atZone(ZoneId.systemDefault()).toLocalDate())
    }
    QuotedPassage(
        met.bookTitle?.let { stringResource(Res.string.lookup_met_before_in, date, it) } ?: stringResource(Res.string.lookup_met_before, date),
        Modifier.semantics(mergeDescendants = true) {},
    ) {
        Text(
            wordInSentence(met.sentence, met.start, met.end),
            style = MaterialTheme.typography.bodyMedium.ja(),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [sentence] with the word at [start] until [end] in the accent colour. */
@Composable
internal fun wordInSentence(sentence: String, start: Int, end: Int): AnnotatedString {
    val accent = MaterialTheme.colorScheme.primary
    return remember(sentence, start, end, accent) {
        buildAnnotatedString {
            append(sentence.substring(0, start))
            withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(sentence.substring(start, end)) }
            append(sentence.substring(end))
        }
    }
}

/** A passage of a book in the lookup panel: a quote's rule at the side, and below it [source], where it stands. */
@Composable
internal fun QuotedPassage(source: String, modifier: Modifier = Modifier, passage: @Composable () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .drawBehind { drawRoundRect(accent.copy(alpha = 0.6f), Offset.Zero, Size(3.dp.toPx(), size.height), CornerRadius(1.5.dp.toPx())) }
            .padding(start = 12.dp),
    ) {
        passage()
        Text(
            source,
            style = MaterialTheme.typography.labelMedium.ja(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

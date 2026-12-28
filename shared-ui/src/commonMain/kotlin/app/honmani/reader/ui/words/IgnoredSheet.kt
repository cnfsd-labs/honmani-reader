package app.honmani.reader.ui.words

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_review_again
import app.honmani.reader.sharedui.resources.action_unignore_word
import app.honmani.reader.sharedui.resources.ignored_words_empty
import app.honmani.reader.sharedui.resources.ignored_words_hint
import app.honmani.reader.sharedui.resources.ignored_words_title
import app.honmani.reader.sharedui.resources.paused_words_hint
import app.honmani.reader.sharedui.resources.paused_words_title
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The words out of the reviews: those taken out with "Don't review" ([paused]) and the ignored ones
 * ([WordEntity.ignored]), each with the way back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IgnoredSheet(words: List<WordEntity>, onUnignore: (id: Long) -> Unit, onDismiss: () -> Unit, paused: List<WordEntity> = emptyList(), onReviewAgain: (id: Long) -> Unit = {}) {
    PullDownSheet(onDismiss = onDismiss) {
        LazyColumn(overscrollEffect = null, modifier = Modifier.navigationBarsPadding()) {
            if (paused.isNotEmpty()) {
                item(key = "paused") { Heading(Res.string.paused_words_title, Res.string.paused_words_hint) }
                items(paused, key = { it.id }) { Word(it, Res.string.action_review_again, onReviewAgain) }
            }
            item(key = "ignored") { Heading(Res.string.ignored_words_title, Res.string.ignored_words_hint) }
            if (words.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(Res.string.ignored_words_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
            items(words, key = { it.id }) { Word(it, Res.string.action_unignore_word, onUnignore) }
        }
    }
}

@Composable
private fun Heading(title: StringResource, hint: StringResource) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).semantics { heading() },
    )
    Text(
        text = stringResource(hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun Word(word: WordEntity, action: StringResource, onAction: (id: Long) -> Unit) {
    val reading = FuriganaOverride.reading(word.expression, word.reading, word.furigana)
    val title = if (reading.isNotEmpty() && reading != word.expression) "${word.expression}  $reading" else word.expression
    ListItem(
        headlineContent = { Text(title, style = LocalTextStyle.current.ja()) },
        supportingContent = if (word.gloss.isNotBlank()) {
            { Text(word.gloss, style = LocalTextStyle.current.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis) }
        } else {
            null
        },
        trailingContent = { TextButton(onClick = { onAction(word.id) }) { Text(stringResource(action)) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    HorizontalDivider()
}

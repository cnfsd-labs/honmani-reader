package app.honmani.reader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.examples.BookWithWord
import app.honmani.reader.data.examples.Example
import app.honmani.reader.data.examples.ExampleSentences
import app.honmani.reader.data.examples.ReadSentences
import app.honmani.reader.data.review.FoundSentence
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.lookup_examples
import app.honmani.reader.sharedui.resources.lookup_examples_collapsed
import app.honmani.reader.sharedui.resources.lookup_examples_expanded
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.stringResource

/** Where the lookup panel finds example sentences; null (previews, tests) shows none. */
val LocalExampleSentences = staticCompositionLocalOf<ExampleSentences?> { null }

/**
 * "Examples (n)" below a word's meanings: collapsed to one row, a tap shows the sentences and
 * another tap collapses them. First those from books the reader has read ([ReadSentences]), then
 * the downloaded ones (Japanese, then English smaller and dimmer). Nothing at all for a word
 * without any.
 */
@Composable
internal fun ExamplesRow(expression: String, reading: String, usuallyKana: Boolean = false, onLookup: (String) -> Unit = {}) {
    val sentences = LocalExampleSentences.current ?: return
    val examples by produceState<List<Example>>(emptyList(), sentences, expression, reading) {
        value = sentences.find(expression, reading)
    }
    val own = LocalHonmaniContainer.current.readSentences
    val books by produceState<List<BookWithWord>>(emptyList(), own, expression, reading) {
        value = own.booksWith(expression, reading, usuallyKana)
    }
    if (examples.isEmpty() && books.isEmpty()) return
    var expanded by rememberSaveable(expression, reading) { mutableStateOf(false) }
    val title = stringResource(Res.string.lookup_examples, books.size + examples.size)
    val state = stringResource(if (expanded) Res.string.lookup_examples_expanded else Res.string.lookup_examples_collapsed)
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable(role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = state }
                .heightIn(min = 48.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                books.forEach { ReadSentence(it, own, onLookup) }
                examples.forEach { example ->
                    Column {
                        ScanText(AnnotatedString(example.japanese), MaterialTheme.typography.bodyLarge.ja(), onScan = onLookup)
                        Text(
                            example.english,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** One sentence of a book read before; the book's title is there at once, the sentence as soon as it is found. */
@Composable
private fun ReadSentence(word: BookWithWord, sentences: ReadSentences, onLookup: (String) -> Unit) {
    var looked by remember(word) { mutableStateOf(false) }
    val sentence by produceState<FoundSentence?>(null, word) {
        value = sentences.sentence(word)
        looked = true
    }
    val found = sentence
    if (looked && found == null) return
    QuotedPassage(word.book.title) {
        if (found == null) {
            Text("…", style = MaterialTheme.typography.bodyLarge)
        } else {
            ScanText(wordInSentence(found.text, found.start, found.end), MaterialTheme.typography.bodyLarge.ja(), onScan = onLookup)
        }
    }
}

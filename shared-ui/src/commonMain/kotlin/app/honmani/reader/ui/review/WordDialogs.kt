package app.honmani.reader.ui.review

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import androidx.compose.runtime.produceState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.review.ReviewSentences
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.review_edit_label
import app.honmani.reader.sharedui.resources.review_edit_senses
import app.honmani.reader.sharedui.resources.review_edit_title
import app.honmani.reader.sharedui.resources.review_note_label
import app.honmani.reader.sharedui.resources.review_note_title
import app.honmani.reader.sharedui.resources.review_sentence_label
import app.honmani.reader.sharedui.resources.review_sentence_note
import app.honmani.reader.sharedui.resources.review_sentence_title
import app.honmani.reader.sharedui.resources.review_sentence_without
import app.honmani.reader.sharedui.resources.word_wrong_none
import app.honmani.reader.sharedui.resources.word_wrong_note
import app.honmani.reader.sharedui.resources.word_wrong_title
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.stringResource

/** Changes the meaning kept for a word: another sense of the dictionary, or the reader's own words. */
@Composable
internal fun MeaningDialog(expression: String, reading: String, meaning: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val senses = rememberSenses(expression, reading)
    TextDialog(stringResource(Res.string.review_edit_title, expression), meaning, onSave = { onSave(it.trim()) }, onDismiss = onDismiss) { text, onChange, onDone ->
        OutlinedTextField(
            value = text,
            onValueChange = onChange,
            textStyle = LocalTextStyle.current.ja(),
            label = { Text(stringResource(Res.string.review_edit_label)) },
            maxLines = 6,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (senses.isNotEmpty()) {
            Text(
                stringResource(Res.string.review_edit_senses),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
            )
            Column(Modifier.selectableGroup()) {
                for (sense in senses) {
                    val chosen = text.text.trim() == sense
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected = chosen, role = Role.RadioButton) { onChange(TextFieldValue(sense, TextRange(sense.length))) }
                            .padding(vertical = 4.dp),
                    ) {
                        RadioButton(selected = chosen, onClick = null)
                        Text(sense, style = MaterialTheme.typography.bodyMedium.ja())
                    }
                }
            }
        }
    }
}

/** [MeaningDialog] over a lookup: starts with the meaning the word was saved with, else [first], the dictionary's first one. */
@Composable
internal fun PanelMeaningDialog(expression: String, reading: String, first: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val words = LocalHonmaniContainer.current.wordRepository
    val meaning by produceState<String?>(null, expression, reading) {
        value = withContext(Dispatchers.IO) { words.find(expression, reading)?.gloss }.orEmpty().ifBlank { first }
    }
    meaning?.let { MeaningDialog(expression, reading, it, onSave, onDismiss) }
}

/** "Wrong word?": the words that can stand in [sentence] where [expression] was saved; a tap puts one in its place. */
@Composable
internal fun WordChoiceDialog(expression: String, reading: String, sentence: ReviewSentence, onPick: (OtherWord) -> Unit, onDismiss: () -> Unit) {
    val others = rememberOtherWords(expression, reading, sentence)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.word_wrong_title, expression), style = LocalTextStyle.current.ja()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (others?.isEmpty() == true) Res.string.word_wrong_none else Res.string.word_wrong_note), style = MaterialTheme.typography.bodyMedium)
                for (other in others.orEmpty()) {
                    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onPick(other) }.heightIn(min = 48.dp).padding(vertical = 8.dp)) {
                        Text(
                            listOf(other.expression, other.reading).filter { it.isNotEmpty() }.distinct().joinToString("  "),
                            style = MaterialTheme.typography.titleMedium.ja(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(other.meaning, style = MaterialTheme.typography.bodyMedium.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

/** Writes the reader's note on a word; an empty one removes it. */
@Composable
internal fun NoteDialog(expression: String, note: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    TextDialog(stringResource(Res.string.review_note_title, expression), note, onSave = onSave, onDismiss = onDismiss) { text, onChange, _ ->
        OutlinedTextField(
            value = text,
            onValueChange = { onChange(if (it.text.length <= WordRepository.MAX_NOTE_LENGTH) it else TextFieldValue(it.text.take(WordRepository.MAX_NOTE_LENGTH), it.selection)) },
            textStyle = LocalTextStyle.current.ja(),
            label = { Text(stringResource(Res.string.review_note_label)) },
            supportingText = { Text("${text.text.length}/${WordRepository.MAX_NOTE_LENGTH}") },
            minLines = 3,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Shortens or corrects the sentence kept with a word; it can only be saved with the word still in it. */
@Composable
internal fun SentenceDialog(expression: String, sentence: ReviewSentence, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    TextDialog(
        title = stringResource(Res.string.review_sentence_title, expression),
        initial = sentence.text,
        fits = { ReviewSentences.edited(sentence, it) != null },
        onSave = onSave,
        onDismiss = onDismiss,
    ) { text, onChange, _ ->
        val fits = ReviewSentences.edited(sentence, text.text) != null
        OutlinedTextField(
            value = text,
            onValueChange = { typed ->
                val plain = typed.text.replace("\n", "").take(WordRepository.MAX_SENTENCE_LENGTH)
                onChange(if (plain == typed.text) typed else TextFieldValue(plain, typed.selection))
            },
            textStyle = LocalTextStyle.current.ja(),
            label = { Text(stringResource(Res.string.review_sentence_label)) },
            isError = !fits,
            supportingText = {
                val written = sentence.text.substring(sentence.start, sentence.end)
                Text(if (fits) stringResource(Res.string.review_sentence_note) else stringResource(Res.string.review_sentence_without, written))
            },
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A dialog around one text field, the cursor behind [initial]; a tap beside it only closes it while nothing changed. */
@Composable
private fun TextDialog(
    title: String,
    initial: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    fits: (String) -> Boolean = { true },
    field: @Composable (text: TextFieldValue, onChange: (TextFieldValue) -> Unit, onDone: () -> Unit) -> Unit,
) {
    var text by rememberSaveable(initial, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val save = { if (fits(text.text)) onSave(text.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = text.text == initial),
        title = { Text(title, style = LocalTextStyle.current.ja()) },
        text = { Column(modifier = Modifier.verticalScroll(rememberScrollState())) { field(text, { text = it }, save) } },
        confirmButton = { TextButton(enabled = fits(text.text), onClick = save) { Text(stringResource(Res.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

package app.honmani.reader.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.HIGHLIGHT_NOTE_MAX
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.highlight_note_add
import app.honmani.reader.sharedui.resources.highlight_note_hint
import app.honmani.reader.sharedui.resources.review_edit_note
import app.honmani.reader.sharedui.resources.review_note_label
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.stringResource

/** What the reader wrote about a highlighted passage. */
@Composable
internal fun HighlightNote(note: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    Text(
        note,
        style = MaterialTheme.typography.bodyMedium.ja(),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Asks for the note on [passage], [initial] filled in; saving an emptied one removes it. */
@Composable
internal fun HighlightNoteDialog(passage: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var note by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.isBlank()) Res.string.highlight_note_add else Res.string.review_edit_note)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(passage, style = MaterialTheme.typography.bodyMedium.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.text.length <= HIGHLIGHT_NOTE_MAX) note = it },
                    label = { Text(stringResource(Res.string.review_note_label)) },
                    supportingText = if (initial.isBlank()) null else { { Text(stringResource(Res.string.highlight_note_hint)) } },
                    textStyle = MaterialTheme.typography.bodyLarge.ja(),
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(note.text.trim()) }, enabled = note.text.isNotBlank() || initial.isNotBlank()) {
                Text(stringResource(Res.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

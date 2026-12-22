package app.honmani.reader.ui.library

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.sync_question_go
import app.honmani.reader.sharedui.resources.sync_question_message
import app.honmani.reader.sharedui.resources.sync_question_stay
import app.honmani.reader.sharedui.resources.sync_question_title
import org.jetbrains.compose.resources.stringResource

/** Progress sync asks before going back to another device's earlier place in the book being opened. */
@Composable
fun SyncQuestionDialog(library: LibraryViewModel) {
    val syncQuestion by library.syncQuestion.collectAsStateWithLifecycle()
    val question = syncQuestion ?: return
    AlertDialog(
        onDismissRequest = { library.answerSync(false) },
        title = { Text(stringResource(Res.string.sync_question_title)) },
        text = { Text(stringResource(Res.string.sync_question_message, question.device, question.theirs, question.ours)) },
        confirmButton = {
            TextButton(onClick = { library.answerSync(false) }) {
                Text(stringResource(Res.string.sync_question_stay, question.ours))
            }
        },
        dismissButton = {
            TextButton(onClick = { library.answerSync(true) }) {
                Text(stringResource(Res.string.sync_question_go, question.theirs))
            }
        },
    )
}

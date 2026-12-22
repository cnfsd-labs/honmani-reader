package app.honmani.reader.ui.anki

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.honmani.reader.anki.AnkiCheck
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.CustomProblem
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.anki_custom_missing
import app.honmani.reader.sharedui.resources.anki_custom_no_word
import app.honmani.reader.sharedui.resources.anki_custom_not_chosen
import app.honmani.reader.sharedui.resources.anki_custom_problem_title
import app.honmani.reader.sharedui.resources.anki_open_card_settings
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The reader's own ("My own") note type [name] can't take cards: [problem] says why. */
data class AnkiProblemNotice(val name: String, val problem: CustomProblem) {
    val message: StringResource
        get() = when (problem) {
            CustomProblem.NOT_CHOSEN -> Res.string.anki_custom_not_chosen
            CustomProblem.MISSING -> Res.string.anki_custom_missing
            CustomProblem.NO_WORD_FIELD -> Res.string.anki_custom_no_word
        }
}

/** The dialog for a result that the card settings fix, or null. */
fun AnkiResult.problemNotice(): AnkiProblemNotice? = (this as? AnkiResult.CustomUnusable)?.let { AnkiProblemNotice(it.name, it.problem) }

/** The dialog for a check that the card settings fix, or null. */
fun AnkiCheck.problemNotice(): AnkiProblemNotice? = (this as? AnkiCheck.CustomUnusable)?.let { AnkiProblemNotice(it.name, it.problem) }

/** Says why "My own" note type can't take cards, with the way to its settings. */
@Composable
fun AnkiProblemDialog(onOpenCardSettings: () -> Unit) {
    val problem = LocalPlatformActions.current.ankiProblem
    val notice = problem.value ?: return
    AlertDialog(
        onDismissRequest = { problem.value = null },
        title = { Text(stringResource(Res.string.anki_custom_problem_title)) },
        text = { Text(stringResource(notice.message, notice.name)) },
        confirmButton = {
            TextButton(onClick = {
                problem.value = null
                onOpenCardSettings()
            }) { Text(stringResource(Res.string.anki_open_card_settings)) }
        },
        dismissButton = {
            TextButton(onClick = { problem.value = null }) { Text(stringResource(Res.string.action_close)) }
        },
    )
}

package app.honmani.reader.ui.reader

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.anki_added
import app.honmani.reader.sharedui.resources.lookup_not_counted
import app.honmani.reader.sharedui.resources.panel_review_next_in_days
import app.honmani.reader.sharedui.resources.panel_review_next_tomorrow
import app.honmani.reader.sharedui.resources.word_moved_to_learned
import app.honmani.reader.sharedui.resources.word_removed_from_words

/**
 * Shows each change made from [viewModel]'s lookup panel ("Mark as learned", "Remove from Words", a review, "Don't save this lookup")
 * in [hostState] with an undo, as the word list does; the next waits until it is gone.
 */
@Composable
fun PanelUndo(viewModel: ReaderViewModel, hostState: SnackbarHostState) {
    LaunchedEffect(viewModel, hostState) {
        viewModel.changes.collect { change ->
            val message = when (change) {
                is PanelChange.Learned -> textOf(Res.string.word_moved_to_learned, change.expression)
                is PanelChange.Removed -> textOf(Res.string.word_removed_from_words, change.expression)
                is PanelChange.NotCounted -> textOf(Res.string.lookup_not_counted, change.expression)
                is PanelChange.SentToAnki -> textOf(Res.string.anki_added, change.expression)
                is PanelChange.Reviewed -> if (change.undo.markedLearned) {
                    textOf(Res.string.word_moved_to_learned, change.expression)
                } else if (change.undo.nextInDays <= 1) {
                    textOf(Res.string.panel_review_next_tomorrow, change.expression)
                } else {
                    textOf(Res.string.panel_review_next_in_days, change.expression, change.undo.nextInDays)
                }
            }
            val result = hostState.showSnackbar(message, textOf(Res.string.action_undo), duration = if (change is PanelChange.SentToAnki) SnackbarDuration.Long else SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(change)
        }
    }
}

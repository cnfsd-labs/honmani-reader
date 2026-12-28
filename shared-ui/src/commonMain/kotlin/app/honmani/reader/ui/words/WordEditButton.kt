package app.honmani.reader.ui.words

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.honmani.reader.data.review.ReviewSentences
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordScheduler
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.furigana_correct
import app.honmani.reader.sharedui.resources.review_add_note
import app.honmani.reader.sharedui.resources.review_edit_meaning
import app.honmani.reader.sharedui.resources.review_edit_note
import app.honmani.reader.sharedui.resources.review_edit_sentence
import app.honmani.reader.sharedui.resources.word_edit
import app.honmani.reader.sharedui.resources.word_history
import app.honmani.reader.sharedui.resources.word_wrong
import app.honmani.reader.ui.reader.FuriganaDialog
import app.honmani.reader.ui.review.MeaningDialog
import app.honmani.reader.ui.review.MenuItem
import app.honmani.reader.ui.review.NoteDialog
import app.honmani.reader.ui.review.SentenceDialog
import app.honmani.reader.ui.review.WordChoiceDialog
import app.honmani.reader.ui.review.WordHistorySheet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private enum class WordEdit { WORD, MEANING, SENTENCE, NOTE, FURIGANA }

/** "Edit" of a word in the list: what a review card's menu can change, without waiting for its review. */
@Composable
internal fun WordEditButton(word: WordEntity, lookups: List<WordLookupEntity>) {
    var open by remember { mutableStateOf(false) }
    var edit by rememberSaveable(word.id) { mutableStateOf<WordEdit?>(null) }
    // The latest sentence, the one the list shows first.
    val sentence = lookups.firstNotNullOfOrNull(ReviewSentences::shown)
    Box {
        TextButton(onClick = { open = true }) { Text(stringResource(Res.string.word_edit)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val close = { open = false }
            if (sentence != null) MenuItem(Res.string.word_wrong, close) { edit = WordEdit.WORD }
            MenuItem(Res.string.review_edit_meaning, close) { edit = WordEdit.MEANING }
            if (sentence != null) MenuItem(Res.string.review_edit_sentence, close) { edit = WordEdit.SENTENCE }
            MenuItem(if (word.note.isEmpty()) Res.string.review_add_note else Res.string.review_edit_note, close) { edit = WordEdit.NOTE }
            if (FuriganaOverride.canCorrect(word.expression)) MenuItem(Res.string.furigana_correct, close) { edit = WordEdit.FURIGANA }
        }
    }
    val words = LocalHonmaniContainer.current.wordRepository
    val scope = rememberCoroutineScope()
    val dismiss = { edit = null }
    fun save(change: suspend () -> Unit) {
        edit = null
        scope.launch { change() }
    }
    when (edit) {
        null -> Unit
        WordEdit.WORD -> if (sentence != null) {
            WordChoiceDialog(word.expression, word.reading, sentence, onPick = { save { words.replace(word.id, it.expression, it.reading, it.meaning, it.length) } }, onDismiss = dismiss)
        }
        WordEdit.MEANING -> MeaningDialog(word.expression, word.reading, word.gloss, onSave = { save { words.setGloss(word.id, it) } }, onDismiss = dismiss)
        WordEdit.SENTENCE -> if (sentence != null) {
            SentenceDialog(word.expression, sentence, onSave = { save { words.setSentence(word.id, sentence, it) } }, onDismiss = dismiss)
        }
        WordEdit.NOTE -> NoteDialog(word.expression, word.note, onSave = { save { words.setNote(word.id, it) } }, onDismiss = dismiss)
        WordEdit.FURIGANA -> FuriganaDialog(word.expression, word.reading, word.furigana, onSave = { save { words.setFurigana(word.id, it) } }, onDismiss = dismiss)
    }
}

/** "History" of a word in Honmani's reviews. */
@Composable
internal fun WordHistoryButton(word: WordEntity) {
    if (word.scheduler != WordScheduler.HONMANI) return
    var open by rememberSaveable(word.id) { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(stringResource(Res.string.word_history)) }
    if (open) WordHistorySheet(word.id, word.expression, onDismiss = { open = false })
}

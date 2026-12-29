package app.honmani.reader.ui.decks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.decks.DeckCard
import app.honmani.reader.data.decks.StudyDeck
import app.honmani.reader.data.review.DeckStanding
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.deck_new_per_day
import app.honmani.reader.sharedui.resources.deck_new_per_day_any
import app.honmani.reader.sharedui.resources.deck_new_per_day_note
import app.honmani.reader.sharedui.resources.deck_new_words
import app.honmani.reader.sharedui.resources.deck_new_words_note
import app.honmani.reader.sharedui.resources.deck_remove
import app.honmani.reader.sharedui.resources.deck_remove_text
import app.honmani.reader.sharedui.resources.deck_remove_title
import app.honmani.reader.sharedui.resources.deck_standing_known
import app.honmani.reader.sharedui.resources.deck_standing_learning
import app.honmani.reader.sharedui.resources.deck_standing_total
import app.honmani.reader.sharedui.resources.deck_standing_waiting
import app.honmani.reader.sharedui.resources.deck_words_show
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The Anki decks on the Review page and what can be done with them; [onAdd] null: none can be added here. */
class ReviewDecks(
    val decks: List<StudyDeck> = emptyList(),
    val standing: (StudyDeck) -> Flow<DeckStanding>? = { null },
    val onAdd: (() -> Unit)? = null,
    val onRemove: (StudyDeck) -> Unit = {},
    /** Stops or takes new words from a deck. */
    val onPause: (StudyDeck, Boolean) -> Unit = { _, _ -> },
    /** Sets how many new words a day come from a deck at most; null: no number of its own. */
    val onNewPerDay: (StudyDeck, Int?) -> Unit = { _, _ -> },
    /** What became of each word of a deck, by its key ([app.honmani.reader.data.review.ReviewRepository.observeDeckWords]). */
    val words: (StudyDeck) -> Flow<Map<String, WordStatus>>? = { null },
    /** The reader knows a word of the deck already. */
    val onKnow: (StudyDeck, DeckCard) -> Unit = { _, _ -> },
)

/** How far the reader is with [deck], and removing it. */
@Composable
internal fun DeckDialog(deck: StudyDeck, decks: ReviewDecks, onDismiss: () -> Unit) {
    var removing by rememberSaveable { mutableStateOf(false) }
    var listing by rememberSaveable { mutableStateOf(false) }
    if (listing) {
        DeckWordsSheet(deck, decks, onDismiss = { listing = false })
        return
    }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(Res.string.deck_remove_title, deck.name)) },
            text = { Text(stringResource(Res.string.deck_remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    decks.onRemove(deck)
                    onDismiss()
                }, colors = removeColors()) { Text(stringResource(Res.string.deck_remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = false }) { Text(stringResource(Res.string.action_cancel)) } },
        )
        return
    }
    val flow = remember(deck) { decks.standing(deck) }
    val standing = flow?.collectAsStateWithLifecycle(null)?.value
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(deck.name, style = MaterialTheme.typography.headlineSmall.ja()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pluralStringResource(Res.plurals.deck_standing_total, deck.cards.size, number(deck.cards.size.toLong())))
                if (standing != null) {
                    ProgressBar(progress = { standing.known.toFloat() / standing.total.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    Figure(standing.known, stringResource(Res.string.deck_standing_known))
                    Figure(standing.learning, stringResource(Res.string.deck_standing_learning))
                    Figure(standing.waiting, stringResource(Res.string.deck_standing_waiting))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth().toggleable(!deck.paused, role = Role.Switch) { decks.onPause(deck, !it) }.heightIn(min = 56.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.deck_new_words), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(Res.string.deck_new_words_note), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = !deck.paused, onCheckedChange = null)
                }
                if (!deck.paused) NewPerDayRow(deck.options.newPerDay) { decks.onNewPerDay(deck, it) }
                OutlinedButton(onClick = { listing = true }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(Res.string.deck_words_show)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_close)) } },
        dismissButton = { TextButton(onClick = { removing = true }, colors = removeColors()) { Text(stringResource(Res.string.deck_remove)) } },
    )
}

/** At most so many new words a day from this deck. */
@Composable
private fun NewPerDayRow(count: Int?, onChange: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.heightIn(min = 56.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.deck_new_per_day), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(Res.string.deck_new_per_day_note), style = MaterialTheme.typography.bodySmall)
        }
        Box {
            Text(
                count?.toString() ?: stringResource(Res.string.deck_new_per_day_any),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (choice in listOf(null, 1, 2, 3, 5, 8, 10, 15, 20, 30, 50)) {
                    DropdownMenuItem(
                        text = { Text(choice?.toString() ?: stringResource(Res.string.deck_new_per_day_any)) },
                        onClick = {
                            open = false
                            onChange(choice)
                        },
                    )
                }
            }
        }
    }
}

/** Red: it takes something away. */
@Composable
private fun removeColors() = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)

@Composable
private fun Figure(number: Int, label: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(label, modifier = Modifier.weight(1f))
        Text("%,d".format(number), style = MaterialTheme.typography.titleMedium)
    }
}

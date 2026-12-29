package app.honmani.reader.ui.anki

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.anki.AnkiProgress
import app.honmani.reader.anki.DeckWords
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.known.KnownPlan
import app.honmani.reader.known.WantedWord
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.anki_known_become
import app.honmani.reader.sharedui.resources.anki_known_bring
import app.honmani.reader.sharedui.resources.anki_known_done
import app.honmani.reader.sharedui.resources.anki_known_done_learning
import app.honmani.reader.sharedui.resources.anki_known_every
import app.honmani.reader.sharedui.resources.anki_known_failed
import app.honmani.reader.sharedui.resources.anki_known_in_anki
import app.honmani.reader.sharedui.resources.anki_known_in_honmani
import app.honmani.reader.sharedui.resources.anki_known_learning
import app.honmani.reader.sharedui.resources.anki_known_left_out
import app.honmani.reader.sharedui.resources.anki_known_mark
import app.honmani.reader.sharedui.resources.anki_known_no_decks
import app.honmani.reader.sharedui.resources.anki_known_none
import app.honmani.reader.sharedui.resources.anki_known_not_told
import app.honmani.reader.sharedui.resources.anki_known_pick_deck
import app.honmani.reader.sharedui.resources.anki_known_saved
import app.honmani.reader.sharedui.resources.anki_known_from_deck
import app.honmani.reader.sharedui.resources.anki_known_studied
import app.honmani.reader.sharedui.resources.anki_known_undo
import app.honmani.reader.sharedui.resources.anki_known_unmatched
import app.honmani.reader.sharedui.resources.anki_known_where
import app.honmani.reader.sharedui.resources.anki_no_permission
import app.honmani.reader.ui.theme.MotionSpinner
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Mark words from an Anki deck as known": pick one of AnkiDroid's decks, see how many saved
 * words it holds and confirm. Used from the Anki settings and from the offer in the Words list;
 * show its dialogs with [KnownFromAnkiDialogs].
 */
class KnownFromAnki internal constructor(
    private val scope: CoroutineScope,
    private val container: HonmaniContainer,
) {
    /** Attached from the active composition so permission prompts use the current launcher without leaking it. */
    var access: AnkiAccess? = null

    sealed interface Step {
        data object ListingDecks : Step

        data class Decks(val names: List<String>) : Step

        data class Reading(val deck: String) : Step

        /** [studied]: only what the reader learned, with its progress (nothing for a deck never studied); null if Anki did not tell. */
        data class Confirm(val everyWord: KnownPlan, val studied: KnownPlan?) : Step
    }

    var step by mutableStateOf<Step?>(null)
        private set

    /** Lists AnkiDroid's decks, once AnkiDroid is ready (installed and allowed). */
    fun start() {
        if (step != null || reading?.isActive == true) return
        val currentAccess = access ?: return
        currentAccess.whenReady {
            if (step != null || reading?.isActive == true) return@whenReady
            step = Step.ListingDecks
            reading = scope.launch {
                val names = withContext(Dispatchers.IO) {
                    try {
                        Result.success(container.ankiApi.deckNames())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logWarning("Honmani.anki", "Could not list the AnkiDroid decks", e)
                        Result.failure(e)
                    }
                }
                names.fold(
                    onSuccess = { list ->
                        if (list.isEmpty()) finish(textOf(Res.string.anki_known_no_decks))
                        else step = Step.Decks(list.sorted())
                    },
                    onFailure = { finish(textOf(Res.string.anki_known_failed)) },
                )
            }
        }
    }

    private var reading: Job? = null

    fun pick(deck: String) {
        // A second tap on a deck name must not start a second read.
        if (step !is Step.Decks) return
        step = Step.Reading(deck)
        reading = scope.launch {
            when (val result = container.ankiSync.deckWords(deck, container.reviewSettings.knownAfterDays.value)) {
                is DeckWords.Found -> {
                    val (plan, studied) = try {
                        val wanted = result.words.map { WantedWord(it.form, it.reading) }.distinct()
                        val every = container.knownWords.planDeck(deck, wanted, result.skipped)
                        every to result.progress?.let { container.knownWords.planStudied(every, result.words, it) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logWarning("Honmani.known", "Planning known words from Anki deck failed", e)
                        finish(textOf(Res.string.anki_known_failed))
                        return@launch
                    }
                    if (plan.change.changed == 0 && (studied?.change?.learning ?: 0) == 0) {
                        step = null
                        toast(pluralOf(Res.plurals.anki_known_none, result.notes, result.notes, deck))
                    } else {
                        step = Step.Confirm(plan, studied)
                    }
                }
                DeckWords.NotInstalled -> finish(textOf(ankiMissing))
                DeckWords.NoPermission -> finish(textOf(Res.string.anki_no_permission))
                is DeckWords.Failed -> finish(textOf(Res.string.anki_known_failed))
            }
        }
    }

    /** [reviewHere]: the words still being learned go on in Honmani's review instead of Anki's. */
    fun confirm(plan: KnownPlan, reviewHere: Boolean) {
        step = null
        val card = { progress: AnkiProgress -> container.reviewRepository.carriedOver(progress.stability, progress.dueInDays) }
        scope.launch {
            // Not cancelled with the screen: a half-marked deck would offer itself again.
            val (_, change) = withContext(NonCancellable) {
                container.knownWords.confirm(plan, card.takeIf { reviewHere }).also { container.ankiSync.deckImported() }
            }
            val known = pluralOf(Res.plurals.anki_known_done, change.changed, change.changed)
            val learning = pluralOf(Res.plurals.anki_known_done_learning, change.learning, change.learning)
            toast(
                when {
                    change.learning == 0 -> known
                    change.changed == 0 -> learning
                    else -> "$known, $learning"
                },
            )
        }
    }

    /** Closes the flow; while reading AnkiDroid it also stops the read. Nothing is changed before [confirm]. */
    fun cancel() {
        reading?.cancel()
        reading = null
        step = null
    }

    private fun finish(message: String) {
        step = null
        toast(message)
    }

    private fun toast(message: String) = container.showMessage(message)
}

/** Keeps [KnownFromAnki] deck listing, reading, and confirmation alive across configuration changes. */
internal class KnownFromAnkiViewModel(container: HonmaniContainer) : ViewModel() {
    val state = KnownFromAnki(
        scope = viewModelScope,
        container = container,
    )

    override fun onCleared() {
        state.cancel()
        state.access = null
    }

    companion object {
        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                KnownFromAnkiViewModel(container)
            }
        }
    }
}

@Composable
fun rememberKnownFromAnki(key: String = "default"): KnownFromAnki {
    val access = rememberAnkiAccess(reads = true)
    val viewModel: KnownFromAnkiViewModel = viewModel(key = "known-from-anki-$key", factory = KnownFromAnkiViewModel.factory(LocalHonmaniContainer.current))
    DisposableEffect(viewModel, access) {
        viewModel.state.access = access
        onDispose {
            if (viewModel.state.access === access) viewModel.state.access = null
        }
    }
    return viewModel.state
}

@Composable
fun KnownFromAnkiDialogs(state: KnownFromAnki) {
    when (val step = state.step) {
        null -> Unit
        KnownFromAnki.Step.ListingDecks -> AlertDialog(
            onDismissRequest = state::cancel,
            title = { Text(stringResource(Res.string.anki_known_pick_deck)) },
            text = { MotionSpinner() },
            confirmButton = {},
            dismissButton = { TextButton(onClick = state::cancel) { Text(stringResource(Res.string.action_cancel)) } },
        )
        is KnownFromAnki.Step.Decks -> AlertDialog(
            onDismissRequest = state::cancel,
            title = { Text(stringResource(Res.string.anki_known_pick_deck)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    for (name in step.names) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { state.pick(name) }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = state::cancel) { Text(stringResource(Res.string.action_cancel)) } },
        )
        is KnownFromAnki.Step.Reading -> AlertDialog(
            onDismissRequest = state::cancel,
            title = { Text(stringResource(Res.string.anki_known_from_deck, step.deck.substringAfterLast("::"))) },
            text = { MotionSpinner() },
            confirmButton = {},
            dismissButton = { TextButton(onClick = state::cancel) { Text(stringResource(Res.string.action_cancel)) } },
        )
        is KnownFromAnki.Step.Confirm -> ConfirmDialog(step, state)
    }
}

/** What would come over: only what was studied (with the choice where to review it), or every word. */
@Composable
private fun ConfirmDialog(step: KnownFromAnki.Step.Confirm, state: KnownFromAnki) {
    var every by rememberSaveable(step) { mutableStateOf(step.studied == null) }
    var reviewHere by rememberSaveable(step) { mutableStateOf(false) }
    val plan = step.studied?.takeUnless { every } ?: step.everyWord
    AlertDialog(
        onDismissRequest = state::cancel,
        title = { Text(stringResource(Res.string.anki_known_from_deck, plan.detail.substringAfterLast("::")), maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (step.studied != null) {
                    Column(Modifier.selectableGroup()) {
                        Choice(stringResource(Res.string.anki_known_studied), !every) { every = false }
                        Choice(stringResource(Res.string.anki_known_every), every) { every = true }
                    }
                    Spacer(Modifier.height(12.dp))
                } else {
                    Text(stringResource(Res.string.anki_known_not_told), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))
                }
                Amount(plan.change.changed, stringResource(Res.string.anki_known_become))
                if (plan.change.learning > 0) Amount(plan.change.learning, stringResource(Res.string.anki_known_learning))
                val saved = plan.resolved.words.size + plan.learning.size - plan.change.changed - plan.change.learning
                if (saved > 0) Amount(saved, stringResource(Res.string.anki_known_saved), quiet = true)
                if (plan.leftOut > 0) Amount(plan.leftOut, stringResource(Res.string.anki_known_left_out), quiet = true)
                val unmatched = plan.resolved.unmatched.size
                if (unmatched > 0) Amount(unmatched, stringResource(Res.string.anki_known_unmatched), quiet = true)
                if (plan.change.learning > 0) {
                    Text(
                        text = stringResource(Res.string.anki_known_where),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    Column(Modifier.selectableGroup()) {
                        Choice(stringResource(Res.string.anki_known_in_anki), !reviewHere) { reviewHere = false }
                        Choice(stringResource(Res.string.anki_known_in_honmani), reviewHere) { reviewHere = true }
                    }
                }
                Text(
                    text = stringResource(Res.string.anki_known_undo),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = plan.change.changed + plan.change.learning > 0,
                onClick = { state.confirm(plan, reviewHere) },
            ) { Text(stringResource(if (every) Res.string.anki_known_mark else Res.string.anki_known_bring)) }
        },
        dismissButton = { TextButton(onClick = state::cancel) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Amount(number: Int, text: String, quiet: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).semantics(mergeDescendants = true) {}) {
        Text(
            text = "%,d".format(number),
            style = MaterialTheme.typography.titleMedium,
            color = if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 56.dp).alignByBaseline(),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(start = 12.dp).alignByBaseline(),
        )
    }
}

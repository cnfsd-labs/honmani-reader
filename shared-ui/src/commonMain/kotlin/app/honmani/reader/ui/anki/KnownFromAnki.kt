package app.honmani.reader.ui.anki

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.anki.DeckWords
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.known.KnownPlan
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.anki_known_done
import app.honmani.reader.sharedui.resources.anki_known_failed
import app.honmani.reader.sharedui.resources.anki_known_mark
import app.honmani.reader.sharedui.resources.anki_known_no_decks
import app.honmani.reader.sharedui.resources.anki_known_none
import app.honmani.reader.sharedui.resources.anki_known_pick_deck
import app.honmani.reader.sharedui.resources.anki_known_text
import app.honmani.reader.sharedui.resources.anki_known_title
import app.honmani.reader.sharedui.resources.anki_no_permission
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

        data class Confirm(val plan: KnownPlan, val notes: Int) : Step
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
            when (val result = container.ankiSync.deckWords(deck)) {
                is DeckWords.Found -> {
                    val plan = try {
                        container.knownWords.planDeck(deck, result.forms, result.skipped)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logWarning("Honmani.known", "Planning known words from Anki deck failed", e)
                        finish(textOf(Res.string.anki_known_failed))
                        return@launch
                    }
                    if (plan.change.changed == 0) {
                        step = null
                        toast(pluralOf(Res.plurals.anki_known_none, result.notes, result.notes, deck))
                    } else {
                        step = Step.Confirm(plan, result.notes)
                    }
                }
                DeckWords.NotInstalled -> finish(textOf(ankiMissing))
                DeckWords.NoPermission -> finish(textOf(Res.string.anki_no_permission))
                is DeckWords.Failed -> finish(textOf(Res.string.anki_known_failed))
            }
        }
    }

    fun confirm(plan: KnownPlan) {
        step = null
        scope.launch {
            // Not cancelled with the screen: a half-marked deck would offer itself again.
            val (_, change) = withContext(NonCancellable) {
                container.knownWords.confirm(plan).also { container.ankiSync.deckImported() }
            }
            toast(pluralOf(Res.plurals.anki_known_done, change.changed, change.changed))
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
    val access = rememberAnkiAccess()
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
            text = { CircularProgressIndicator() },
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
            title = { Text(step.deck) },
            text = { CircularProgressIndicator() },
            confirmButton = {},
            dismissButton = { TextButton(onClick = state::cancel) { Text(stringResource(Res.string.action_cancel)) } },
        )
        is KnownFromAnki.Step.Confirm -> {
            val change = step.plan.change
            AlertDialog(
                onDismissRequest = state::cancel,
                title = { Text(pluralStringResource(Res.plurals.anki_known_title, change.changed, change.changed)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            stringResource(
                                Res.string.anki_known_text,
                                step.plan.detail,
                                step.notes,
                                change.upgraded,
                                change.created,
                                step.plan.skipped,
                            ),
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { state.confirm(step.plan) }) { Text(stringResource(Res.string.anki_known_mark)) }
                },
                dismissButton = { TextButton(onClick = state::cancel) { Text(stringResource(Res.string.action_cancel)) } },
            )
        }
    }
}

package app.honmani.reader.ui.anki

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.anki.AnkiCheck
import app.honmani.reader.anki.AnkiNoteTypeInfo
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.anki.CardStyle
import app.honmani.reader.anki.FieldMapping
import app.honmani.reader.anki.MappingPresets
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.sharedui.ocr.bytesToMbInt
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.Messages
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.anki_added
import app.honmani.reader.sharedui.resources.anki_added_without_audio
import app.honmani.reader.sharedui.resources.anki_already
import app.honmani.reader.sharedui.resources.anki_check_cleared
import app.honmani.reader.sharedui.resources.anki_check_failed
import app.honmani.reader.sharedui.resources.anki_check_marked
import app.honmani.reader.sharedui.resources.anki_check_nothing
import app.honmani.reader.sharedui.resources.anki_deck
import app.honmani.reader.sharedui.resources.anki_failed
import app.honmani.reader.sharedui.resources.anki_failed_no_space
import app.honmani.reader.sharedui.resources.anki_no_permission
import app.honmani.reader.sharedui.resources.anki_not_taken_back
import app.honmani.reader.sharedui.resources.anki_refused
import app.honmani.reader.sharedui.resources.anki_style_ask_honmani
import app.honmani.reader.sharedui.resources.anki_style_ask_mine
import app.honmani.reader.sharedui.resources.anki_style_ask_recordings
import app.honmani.reader.sharedui.resources.anki_style_ask_text
import app.honmani.reader.sharedui.resources.anki_style_ask_title
import app.honmani.reader.sharedui.resources.listen_failed
import app.honmani.reader.sharedui.resources.voice_problem_billing_disabled
import app.honmani.reader.sharedui.resources.voice_problem_failed
import app.honmani.reader.sharedui.resources.voice_problem_key_rejected
import app.honmani.reader.sharedui.resources.voice_problem_network
import app.honmani.reader.sharedui.resources.voice_problem_no_engine
import app.honmani.reader.sharedui.resources.voice_problem_no_japanese
import app.honmani.reader.sharedui.resources.voice_problem_no_key
import app.honmani.reader.sharedui.resources.voice_problem_quota
import app.honmani.reader.sharedui.resources.voice_problem_service_disabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Runs an action that needs Anki once it is ready: at once if it is; else it asks for the permission
 * first (Android), or tells what is missing.
 */
fun interface AnkiAccess {
    fun whenReady(action: () -> Unit)
}

/** [reads]: for reading decks, not for making cards; only the words of the question differ. */
@Composable
expect fun rememberAnkiAccess(reads: Boolean = false): AnkiAccess

/**
 * [rememberAnkiAccess] for actions that make a card. Before the very first card, a reader who already
 * mines with a well-known note type (Lapis, say) is asked once whether to use it. [onAsking] hears of that dialog,
 * for a screen with a native view, which would lie above it.
 */
@Composable
fun rememberCardAccess(onAsking: (Boolean) -> Unit = {}): AnkiAccess {
    val container = LocalHonmaniContainer.current
    val access = rememberAnkiAccess()
    val scope = rememberCoroutineScope()
    var question by remember { mutableStateOf<CardStyleQuestion?>(null) }
    LaunchedEffect(question != null) { onAsking(question != null) }
    question?.let { asked ->
        var deck by remember(asked) { mutableStateOf(container.ankiSettings.deck.value) }
        var picking by remember(asked) { mutableStateOf(false) }
        val spoken by container.wordRecordings.isInstalled.collectAsStateWithLifecycle()
        var withRecordings by remember(asked) { mutableStateOf(false) }
        fun answered(choose: () -> Unit) {
            question = null
            if (withRecordings && !spoken) container.wordRecordingsDownload.start()
            container.ankiSettings.setDeck(deck)
            choose()
            asked.action()
        }
        AlertDialog(
            onDismissRequest = { question = null },
            title = { Text(stringResource(Res.string.anki_style_ask_title)) },
            text = {
                Column {
                    Text(stringResource(Res.string.anki_style_ask_text, asked.noteType.name))
                    if (asked.decks.isNotEmpty()) {
                        Text(
                            stringResource(Res.string.anki_deck),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                        )
                        Box {
                            OutlinedButton(onClick = { picking = true }) {
                                Text(deck, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                                for (name in (asked.decks + deck).distinct().sorted()) {
                                    DropdownMenuItem(text = { Text(name) }, onClick = {
                                        picking = false
                                        deck = name
                                    })
                                }
                            }
                        }
                    }
                    if (!spoken) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .toggleable(withRecordings, role = Role.Checkbox) { withRecordings = it },
                        ) {
                            Checkbox(withRecordings, onCheckedChange = null)
                            Text(
                                stringResource(Res.string.anki_style_ask_recordings, bytesToMbInt(container.wordRecordings.sizeBytes)),
                                modifier = Modifier.padding(start = 12.dp).padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        answered { container.ankiSettings.setCustomNoteType(asked.noteType.name, asked.noteType.id, asked.mapping) }
                    },
                ) { Text(stringResource(Res.string.anki_style_ask_mine, asked.noteType.name)) }
            },
            dismissButton = {
                TextButton(onClick = { answered { container.ankiSettings.setCardStyle(CardStyle.HONMANI) } }) {
                    Text(stringResource(Res.string.anki_style_ask_honmani))
                }
            },
        )
    }
    return remember(access) {
        AnkiAccess { action ->
            access.whenReady {
                if (!container.ankiSettings.cardStyleOpen) {
                    action()
                } else {
                    scope.launch {
                        val known = withContext(Dispatchers.IO) {
                            // Another app's provider: without its answer the card is simply Honmani's own.
                            runCatching {
                                MappingPresets.wellKnown(container.ankiApi.noteTypes())?.let { CardStyleQuestion(it.first, it.second, container.ankiApi.deckNames(), action) }
                            }.getOrNull()
                        }
                        if (known == null) action() else question = known
                    }
                }
            }
        }
    }
}

private class CardStyleQuestion(val noteType: AnkiNoteTypeInfo, val mapping: FieldMapping, val decks: List<String>, val action: () -> Unit)

/** Whether this device has Anki, for a reader who hasn't chosen; without asking Anki on the desktop. */
@Composable
expect fun rememberAnkiInstalled(): Boolean

/** What to tell when Anki isn't there. */
expect val ankiMissing: StringResource

/**
 * Whether Add-to-Anki shows: the reader's choice in the settings, or until they chose, whether
 * AnkiDroid is installed (looked up again when the screen resumes).
 */
@Composable
fun rememberAnkiEnabled(): Boolean {
    val container = LocalHonmaniContainer.current
    val choice by container.ankiSettings.enabledChoice.collectAsStateWithLifecycle()
    return AnkiSettings.isEnabled(choice, rememberAnkiInstalled())
}

/** Tells the reader how adding [expression] went. */
fun showAnkiResult(messages: Messages, expression: String, result: AnkiResult) {
    result.problemNotice()?.let { notice -> if (messages.problem(notice)) return }
    messages.show(ankiResultText(expression, result))
}

/** How adding [expression] went, in one sentence. */
fun ankiResultText(expression: String, result: AnkiResult): String =
    when (result) {
        is AnkiResult.Added -> result.audioProblem?.let {
            textOf(Res.string.anki_added_without_audio, expression, textOf(it.label()))
        } ?: textOf(Res.string.anki_added, expression)
        AnkiResult.AlreadyInAnki -> textOf(Res.string.anki_already, expression)
        AnkiResult.NotTakenBack -> textOf(Res.string.anki_not_taken_back, expression)
        AnkiResult.NotInstalled -> textOf(ankiMissing)
        AnkiResult.NoPermission -> textOf(Res.string.anki_no_permission)
        AnkiResult.Refused -> textOf(Res.string.anki_refused)
        is AnkiResult.CustomUnusable -> textOf(AnkiProblemNotice(result.name, result.problem).message, result.name)
        is AnkiResult.Failed -> textOf(
            if (result.reason == FailureReason.NO_SPACE) Res.string.anki_failed_no_space else Res.string.anki_failed,
        )
    }

/** Tells what "Check against Anki" changed. */
fun showAnkiCheck(messages: Messages, result: AnkiCheck) {
    result.problemNotice()?.let { notice -> if (messages.problem(notice)) return }
    val message = when (result) {
        is AnkiCheck.Done -> when {
            result.cleared == 0 && result.marked == 0 -> textOf(Res.string.anki_check_nothing)
            else -> listOfNotNull(
                result.cleared.takeIf { it > 0 }?.let { pluralOf(Res.plurals.anki_check_cleared, it, it) },
                result.marked.takeIf { it > 0 }?.let { pluralOf(Res.plurals.anki_check_marked, it, it) },
            ).joinToString(" – ")
        }
        AnkiCheck.NotInstalled -> textOf(ankiMissing)
        AnkiCheck.NoPermission -> textOf(Res.string.anki_no_permission)
        is AnkiCheck.CustomUnusable -> textOf(AnkiProblemNotice(result.name, result.problem).message, result.name)
        is AnkiCheck.Failed -> textOf(Res.string.anki_check_failed)
    }
    messages.show(message)
}

/** Tells why the lookup panel's speaker couldn't say a word. */
fun showVoiceProblem(messages: Messages, problem: VoiceProblem) {
    messages.show(textOf(Res.string.listen_failed, textOf(problem.label())))
}

/** Confirms that "Mark as learned" moved [word] to Known. */
fun VoiceProblem.label(): StringResource = when (this) {
    VoiceProblem.NO_ENGINE -> Res.string.voice_problem_no_engine
    VoiceProblem.NO_JAPANESE -> Res.string.voice_problem_no_japanese
    VoiceProblem.FAILED -> Res.string.voice_problem_failed
    VoiceProblem.NO_KEY -> Res.string.voice_problem_no_key
    VoiceProblem.KEY_REJECTED -> Res.string.voice_problem_key_rejected
    VoiceProblem.QUOTA -> Res.string.voice_problem_quota
    VoiceProblem.NETWORK -> Res.string.voice_problem_network
    VoiceProblem.BILLING_DISABLED -> Res.string.voice_problem_billing_disabled
    VoiceProblem.SERVICE_DISABLED -> Res.string.voice_problem_service_disabled
}

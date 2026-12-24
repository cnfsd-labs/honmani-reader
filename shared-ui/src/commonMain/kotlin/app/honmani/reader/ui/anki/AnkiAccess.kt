package app.honmani.reader.ui.anki

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.anki.AnkiCheck
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.data.dictionary.FailureReason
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
import app.honmani.reader.sharedui.resources.anki_failed
import app.honmani.reader.sharedui.resources.anki_failed_no_space
import app.honmani.reader.sharedui.resources.anki_no_permission
import app.honmani.reader.sharedui.resources.anki_refused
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
import org.jetbrains.compose.resources.StringResource

/**
 * Runs an action that needs Anki once it is ready: at once if it is; else it asks for the permission
 * first (Android), or tells what is missing.
 */
fun interface AnkiAccess {
    fun whenReady(action: () -> Unit)
}

@Composable
expect fun rememberAnkiAccess(): AnkiAccess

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

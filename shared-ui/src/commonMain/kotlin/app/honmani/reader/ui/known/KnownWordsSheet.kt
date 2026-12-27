package app.honmani.reader.ui.known

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.dictionary.CatalogDictionary
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.ImportStatus
import app.honmani.reader.data.words.KnownBatchEntity
import app.honmani.reader.data.words.KnownSource
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.known.KnownPlan
import app.honmani.reader.known.KnownWords
import app.honmani.reader.known.MissingDictionary
import app.honmani.reader.known.PlacementQuiz
import app.honmani.reader.known.QuizAnswer
import app.honmani.reader.known.QuizSetup
import app.honmani.reader.known.TopNResult
import app.honmani.reader.known.WaniKaniException
import app.honmani.reader.known.WaniKaniProblem
import app.honmani.reader.known.WordListParser
import app.honmani.reader.known.WordListTooLargeException
import app.honmani.reader.sharedui.platform.FileKind
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.PickedPlatformFile
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.relativeTimeText
import app.honmani.reader.sharedui.platform.rememberFilePicker
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.action_retry
import app.honmani.reader.sharedui.resources.anki_known_mark
import app.honmani.reader.sharedui.resources.anki_known_title
import app.honmani.reader.sharedui.resources.known_anki_deck
import app.honmani.reader.sharedui.resources.known_anki_deck_details
import app.honmani.reader.sharedui.resources.known_batch_anki
import app.honmani.reader.sharedui.resources.known_batch_list
import app.honmani.reader.sharedui.resources.known_batch_quiz
import app.honmani.reader.sharedui.resources.known_batch_top
import app.honmani.reader.sharedui.resources.known_batch_wanikani
import app.honmani.reader.sharedui.resources.known_batch_wanikani_kanji
import app.honmani.reader.sharedui.resources.known_batch_words
import app.honmani.reader.sharedui.resources.known_batches
import app.honmani.reader.sharedui.resources.known_check
import app.honmani.reader.sharedui.resources.known_dictionary_downloading
import app.honmani.reader.sharedui.resources.known_done
import app.honmani.reader.sharedui.resources.known_failed
import app.honmani.reader.sharedui.resources.known_file_name
import app.honmani.reader.sharedui.resources.known_file_too_large
import app.honmani.reader.sharedui.resources.known_file_unreadable
import app.honmani.reader.sharedui.resources.known_frequency_download
import app.honmani.reader.sharedui.resources.known_frequency_off
import app.honmani.reader.sharedui.resources.known_intro
import app.honmani.reader.sharedui.resources.known_left_alone
import app.honmani.reader.sharedui.resources.known_list_empty
import app.honmani.reader.sharedui.resources.known_no_frequency
import app.honmani.reader.sharedui.resources.known_no_words
import app.honmani.reader.sharedui.resources.known_open_dictionaries
import app.honmani.reader.sharedui.resources.known_paste
import app.honmani.reader.sharedui.resources.known_paste_hint
import app.honmani.reader.sharedui.resources.known_pasted_name
import app.honmani.reader.sharedui.resources.known_quiz
import app.honmani.reader.sharedui.resources.known_quiz_back
import app.honmani.reader.sharedui.resources.known_quiz_continue
import app.honmani.reader.sharedui.resources.known_quiz_details
import app.honmani.reader.sharedui.resources.known_quiz_dont
import app.honmani.reader.sharedui.resources.known_quiz_know
import app.honmani.reader.sharedui.resources.known_quiz_result
import app.honmani.reader.sharedui.resources.known_quiz_result_text
import app.honmani.reader.sharedui.resources.known_quiz_review
import app.honmani.reader.sharedui.resources.known_quiz_slider
import app.honmani.reader.sharedui.resources.known_quiz_slider_value
import app.honmani.reader.sharedui.resources.known_quiz_title
import app.honmani.reader.sharedui.resources.known_review_already
import app.honmani.reader.sharedui.resources.known_review_anki
import app.honmani.reader.sharedui.resources.known_review_list
import app.honmani.reader.sharedui.resources.known_review_marks
import app.honmani.reader.sharedui.resources.known_review_names
import app.honmani.reader.sharedui.resources.known_review_skipped
import app.honmani.reader.sharedui.resources.known_review_top
import app.honmani.reader.sharedui.resources.known_review_undo
import app.honmani.reader.sharedui.resources.known_review_unmatched
import app.honmani.reader.sharedui.resources.known_review_wanikani
import app.honmani.reader.sharedui.resources.known_review_wanikani_kanji
import app.honmani.reader.sharedui.resources.known_title
import app.honmani.reader.sharedui.resources.known_top_heading
import app.honmani.reader.sharedui.resources.known_undo
import app.honmani.reader.sharedui.resources.known_undo_description
import app.honmani.reader.sharedui.resources.known_undone
import app.honmani.reader.sharedui.resources.known_wanikani
import app.honmani.reader.sharedui.resources.known_wanikani_bad_token
import app.honmani.reader.sharedui.resources.known_wanikani_details
import app.honmani.reader.sharedui.resources.known_wanikani_empty
import app.honmani.reader.sharedui.resources.known_wanikani_failed
import app.honmani.reader.sharedui.resources.known_wanikani_intro
import app.honmani.reader.sharedui.resources.known_wanikani_kanji
import app.honmani.reader.sharedui.resources.known_wanikani_no_token
import app.honmani.reader.sharedui.resources.known_wanikani_offline
import app.honmani.reader.sharedui.resources.known_wanikani_privacy
import app.honmani.reader.sharedui.resources.known_wanikani_rate_limited
import app.honmani.reader.sharedui.resources.known_wanikani_remember
import app.honmani.reader.sharedui.resources.known_wanikani_token
import app.honmani.reader.sharedui.resources.known_word_list
import app.honmani.reader.sharedui.resources.known_word_list_details
import app.honmani.reader.sharedui.resources.known_words_off
import app.honmani.reader.sharedui.resources.known_working
import app.honmani.reader.ui.PlainSlider
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.anki.KnownFromAnkiDialogs
import app.honmani.reader.ui.anki.rememberKnownFromAnki
import app.honmani.reader.ui.rememberWithNotifications
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.rememberHaptics
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.exp
import kotlin.math.ln
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val WORD_LIST_FILES = FileKind(listOf("text/*", "application/octet-stream"), listOf("txt", "csv", "tsv"))

/** The sizes offered for "the N most common words". */
private val TOP_SIZES = listOf(500, 1000, 2000, 3000, 5000)

/** How many unmatched words the preview names. */
private const val PREVIEW_UNMATCHED = 5

/**
 * The steps of "Tell Honmani what you already know" after the sheet: a word list or the most
 * common words, worked out first and saved only on [confirm] (as one batch that can be undone).
 */
class KnownWordsFlow(
    private val scope: CoroutineScope,
    private val container: HonmaniContainer,
) {
    sealed interface Step {
        data object Working : Step

        data object Paste : Step

        /** Asks for the WaniKani token (in [waniKaniToken]; saved only if the reader ticks "Remember"). */
        data object WaniKani : Step

        data class Review(val plan: KnownPlan, val dictionary: String? = null) : Step

        /**
         * [offer]: the problem is a missing dictionary, which one tap can download (never one already installed).
         * [retryWaniKani]: WaniKani could not be read; "Try again" returns to the token, still filled in.
         */
        /** [inDictionaries]: the fix is on the Dictionaries screen (a dictionary turned off or still downloading). */
        data class Problem(
            val message: String,
            val offer: CatalogDictionary? = null,
            val retryWaniKani: Boolean = false,
            val inDictionaries: Boolean = false,
        ) : Step

        /** The quiz is asking word number `answers.size + 1`; [answers] are the answers so far (true = known). */
        data class Quiz(val setup: QuizSetup, val answers: List<Boolean> = emptyList()) : Step

        /** All asked: [estimate] is where the answers say the reader's vocabulary ends (a slider start). */
        data class QuizResult(val setup: QuizSetup, val answers: List<Boolean>, val estimate: Int) : Step
    }

    var step by mutableStateOf<Step?>(null)
        private set

    private var job: Job? = null

    private var requested: CatalogDictionary? = null

    /** The WaniKani token while the steps are open, so "Try again" keeps it; in memory only, cleared on [cancel]. */
    var waniKaniToken by mutableStateOf("")
    var waniKaniKanji by mutableStateOf(false)
    var waniKaniRemember by mutableStateOf(false)

    /**
     * What the most common words lack. "Downloading" only while the requested download is still
     * queued or running; once it failed or was cancelled, the download is offered again. A dictionary
     * installed but turned off is not offered again (its download would fail as already installed).
     */
    private suspend fun missing(what: MissingDictionary): Step {
        if (requested != null && !frequencyPending(container.dictionaryImportScheduler.imports.first())) requested = null
        if (requested != null) return downloading()
        val installed = container.dictionaryRepository.dictionaries.first()
        return when (what) {
            MissingDictionary.FREQUENCY ->
                if (DictionaryCatalog.isInstalled(DictionaryCatalog.frequency, installed.map { it.title })) {
                    Step.Problem(textOf(Res.string.known_frequency_off), inDictionaries = true)
                } else {
                    Step.Problem(textOf(Res.string.known_no_frequency), offer = DictionaryCatalog.frequency)
                }
            MissingDictionary.WORDS ->
                if (installed.any { it.termCount > 0 }) {
                    Step.Problem(textOf(Res.string.known_words_off), inDictionaries = true)
                } else {
                    Step.Problem(textOf(Res.string.known_no_words, DictionaryCatalog.words.name), offer = DictionaryCatalog.words)
                }
        }
    }

    private fun downloading() = Step.Problem(textOf(Res.string.known_dictionary_downloading), inDictionaries = true)

    /** Starts the same download as the Dictionaries screen's (once); the reader tries again once it is in. */
    fun download(dictionary: CatalogDictionary) {
        if (requested == null) container.dictionaryImportScheduler.download(dictionary)
        requested = dictionary
        step = downloading()
    }

    fun showPaste() {
        step = Step.Paste
    }

    fun showWaniKani() {
        container.waniKaniToken.remembered()?.let {
            waniKaniToken = it
            waniKaniRemember = true
        }
        step = Step.WaniKani
    }

    /** Whether to remember the token; one remembered before is forgotten at once, not only after the next good answer. */
    fun rememberWaniKani(on: Boolean) {
        waniKaniRemember = on
        if (!on) container.waniKaniToken.forget()
    }

    /** Reads the reader's WaniKani items at Guru and above with [waniKaniToken], and then remembers the token or forgets it. */
    fun waniKani() = work {
        val token = waniKaniToken
        try {
            val plan = container.knownWords.planWaniKani(token, waniKaniKanji)
            with(container.waniKaniToken) { if (waniKaniRemember) remember(token) else forget() }
            plan?.let { Step.Review(it) }
                ?: Step.Problem(textOf(Res.string.known_wanikani_empty))
        } catch (e: WaniKaniException) {
            Step.Problem(
                textOf(
                    when (e.problem) {
                        WaniKaniProblem.NO_TOKEN -> Res.string.known_wanikani_no_token
                        WaniKaniProblem.BAD_TOKEN -> Res.string.known_wanikani_bad_token
                        WaniKaniProblem.OFFLINE -> Res.string.known_wanikani_offline
                        WaniKaniProblem.RATE_LIMITED -> Res.string.known_wanikani_rate_limited
                        WaniKaniProblem.FAILED -> Res.string.known_wanikani_failed
                    },
                ),
                retryWaniKani = true,
            )
        }
    }

    fun topN(n: Int) = work {
        when (val result = container.knownWords.planTopN(n)) {
            is TopNResult.Missing -> missing(result.dictionary)
            is TopNResult.Ready -> Step.Review(result.plan, result.dictionary)
        }
    }

    fun startQuiz() = work {
        val setup = container.knownWords.prepareQuiz()
        when {
            setup == null -> container.knownWords.missingDictionary()?.let { missing(it) }
                ?: Step.Problem(textOf(Res.string.known_list_empty))
            setup.questions.isEmpty() -> Step.Problem(textOf(Res.string.known_list_empty))
            else -> Step.Quiz(setup)
        }
    }

    fun answer(known: Boolean) {
        val quiz = step as? Step.Quiz ?: return
        val answers = quiz.answers + known
        val questions = quiz.setup.questions
        step = if (answers.size < questions.size) {
            quiz.copy(answers = answers)
        } else {
            val estimate = PlacementQuiz.estimate(questions.zip(answers) { q, a -> QuizAnswer(q.rank, a) }, quiz.setup.size) ?: 0
            Step.QuizResult(quiz.setup, answers, PlacementQuiz.tidy(estimate).coerceAtMost(quiz.setup.size))
        }
    }

    fun undoAnswer() {
        val quiz = step as? Step.Quiz ?: return
        step = quiz.copy(answers = quiz.answers.dropLast(1))
    }

    /** Back in the quiz: undoes the last answer while there is one, else leaves. */
    fun quizBack() {
        val current = step ?: return
        step = quizStepBack(current)
        if (step == null) cancel()
    }

    /** From the slider to the usual review of what would be marked. */
    fun quizReview(result: Step.QuizResult, n: Int) = work {
        val answers = result.setup.questions.zip(result.answers)
        when (val planned = container.knownWords.planQuiz(n, answers)) {
            is TopNResult.Missing -> missing(planned.dictionary)
            is TopNResult.Ready -> Step.Review(planned.plan, planned.dictionary)
        }
    }

    fun pasted(text: String) = work {
        review(textOf(Res.string.known_pasted_name), withContext(Dispatchers.Default) { WordListParser.parse(text) })
    }

    fun file(picked: PickedPlatformFile) = work {
        val list = try {
            withContext(Dispatchers.IO) {
                picked.openStream()?.use(WordListParser::read)
            } ?: return@work Step.Problem(textOf(Res.string.known_file_unreadable))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val problem = fileProblem(e) ?: throw e
            logWarning("Honmani.known", "Reading a word list failed", e)
            return@work Step.Problem(textOf(problem))
        }
        review(picked.name.ifBlank { textOf(Res.string.known_file_name) }, list)
    }

    private suspend fun review(name: String, list: app.honmani.reader.known.ParsedWordList): Step {
        if (list.entries.isEmpty()) return Step.Problem(textOf(Res.string.known_list_empty))
        return Step.Review(container.knownWords.planWordList(name, list))
    }

    private fun work(block: suspend () -> Step) {
        job?.cancel()
        step = Step.Working
        job = scope.launch {
            step = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.known", "Preparing known words failed", e)
                Step.Problem(textOf(Res.string.known_failed))
            }
        }
    }

    fun confirm(plan: KnownPlan) {
        step = null
        waniKaniToken = ""
        scope.launch {
            val (_, change) = withContext(NonCancellable) { container.knownWords.confirm(plan) }
            toast(pluralOf(Res.plurals.known_done, change.changed, change.changed))
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        step = null
        waniKaniToken = ""
        waniKaniKanji = false
        waniKaniRemember = false
    }

    var undoing by mutableStateOf(emptySet<Long>())
        private set

    fun undo(batch: KnownBatchEntity) {
        if (batch.id in undoing) return
        undoing += batch.id
        scope.launch {
            try {
                val undone = withContext(NonCancellable) { container.knownWords.batches.undo(batch.id) }
                val text = pluralOf(Res.plurals.known_undone, undone.removed + undone.restored, undone.removed + undone.restored)
                toast(if (undone.leftAlone > 0) text + " " + pluralOf(Res.plurals.known_left_alone, undone.leftAlone, undone.leftAlone) else text)
            } finally {
                undoing -= batch.id
            }
        }
    }

    private fun toast(message: String) = container.showMessage(message)
}

/** Whether a dictionary download or import is still queued or running (failed and cancelled ones are not). */
fun frequencyPending(imports: List<ImportStatus>): Boolean =
    imports.any { it.replaces == null && it !is ImportStatus.Failed }

/** The quiz step Back leads to: the previous question (its answer undone), or null to leave. */
fun quizStepBack(step: KnownWordsFlow.Step): KnownWordsFlow.Step? = when (step) {
    is KnownWordsFlow.Step.Quiz -> if (step.answers.isEmpty()) null else step.copy(answers = step.answers.dropLast(1))
    is KnownWordsFlow.Step.QuizResult -> KnownWordsFlow.Step.Quiz(step.setup, step.answers.dropLast(1))
    else -> null
}

/** The message for a word list file that could not be opened or read; null for other errors. */
fun fileProblem(e: Exception): StringResource? = when (e) {
    is WordListTooLargeException -> Res.string.known_file_too_large
    // A revoked grant, a moved or deleted file, a cloud file that is offline.
    is SecurityException, is IOException -> Res.string.known_file_unreadable
    else -> null
}

/**
 * Holds [KnownWordsFlow] in a ViewModel so an in-progress 45-word placement quiz or review step
 * survives configuration changes (rotation, font-size changes) without writing secrets to saved state.
 */
internal class KnownWordsViewModel(container: HonmaniContainer) : ViewModel() {
    val flow = KnownWordsFlow(
        scope = viewModelScope,
        container = container,
    )

    override fun onCleared() {
        flow.cancel()
    }

    companion object {
        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                KnownWordsViewModel(container)
            }
        }
    }
}

/**
 * "Tell Honmani what you already know": mark the most common words, a word list or an Anki
 * deck as Known in one step, and undo any earlier step. From the Words screen and the settings.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KnownWordsSheet(onDismiss: () -> Unit, onOpenDictionaries: (() -> Unit)? = null) {
    val messages = rememberMessages()
    val container = LocalHonmaniContainer.current
    val viewModel: KnownWordsViewModel = viewModel(factory = KnownWordsViewModel.factory(LocalHonmaniContainer.current))
    val flow = viewModel.flow
    val haptics = rememberHaptics()
    val quizFinished = flow.step is KnownWordsFlow.Step.QuizResult
    var buzzedResult by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(quizFinished) {
        if (quizFinished && !buzzedResult) {
            buzzedResult = true
            haptics.perform(Haptic.Confirm)
        } else if (!quizFinished) {
            buzzedResult = false
        }
    }
    val knownFromAnki = rememberKnownFromAnki("known_sheet")
    val pickFile = rememberFilePicker(WORD_LIST_FILES, flow::file)
    val batches by container.knownWords.batches.batches.collectAsState(initial = emptyList())
    val dismiss = {
        flow.cancel()
        knownFromAnki.cancel()
        onDismiss()
    }

    PullDownSheet(onDismiss = dismiss) {
        val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState(), overscrollEffect = null)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(Res.string.known_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                text = stringResource(Res.string.known_intro),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(Res.string.known_top_heading),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 24.dp),
            ) {
                for (n in TOP_SIZES) {
                    // Read as what it marks, not as a bare number.
                    val description = stringResource(Res.string.known_batch_top, "%,d".format(n))
                    AssistChip(
                        onClick = { flow.topN(n) },
                        label = { Text(n.toString()) },
                        modifier = Modifier.semantics { contentDescription = description },
                    )
                }
            }
            ListItem(
                headlineContent = { Text(stringResource(Res.string.known_word_list)) },
                supportingContent = { Text(stringResource(Res.string.known_word_list_details)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button) { pickFile() },
            )
            ListItem(
                headlineContent = { Text(stringResource(Res.string.known_paste)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button, onClick = flow::showPaste),
            )
            ListItem(
                headlineContent = { Text(stringResource(Res.string.known_anki_deck)) },
                supportingContent = { Text(stringResource(Res.string.known_anki_deck_details)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button, onClick = knownFromAnki::start),
            )
            ListItem(
                headlineContent = { Text(stringResource(Res.string.known_wanikani)) },
                supportingContent = { Text(stringResource(Res.string.known_wanikani_details)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button, onClick = flow::showWaniKani),
            )
            ListItem(
                headlineContent = { Text(stringResource(Res.string.known_quiz)) },
                supportingContent = { Text(stringResource(Res.string.known_quiz_details)) },
                colors = itemColors,
                modifier = Modifier.clickable(role = Role.Button, onClick = flow::startQuiz),
            )
            if (batches.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = stringResource(Res.string.known_batches),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                )
                for (batch in batches) {
                    ListItem(
                        headlineContent = { Text(batchTitle(batch)) },
                        supportingContent = {
                            Text(
                                pluralStringResource(Res.plurals.known_batch_words, batch.count, batch.count) + " · " +
                                    relativeTimeText(batch.createdAt),
                            )
                        },
                        trailingContent = {
                            // Says which step, as several rows each have an "Undo".
                            val undoDescription = stringResource(Res.string.known_undo_description, batchTitle(batch))
                            TextButton(
                                onClick = { flow.undo(batch) },
                                enabled = batch.id !in flow.undoing,
                                modifier = Modifier.semantics { contentDescription = undoDescription },
                            ) {
                                Text(stringResource(Res.string.known_undo))
                            }
                        },
                        colors = itemColors,
                    )
                }
            }
        }
    }
    KnownFromAnkiDialogs(knownFromAnki)
    KnownWordsDialogs(
        flow,
        onOpenDictionaries = onOpenDictionaries?.let { open ->
            {
                dismiss()
                open()
            }
        },
    )
}

@Composable
private fun batchTitle(batch: KnownBatchEntity): String = when (batch.source) {
    KnownSource.TOP_N -> stringResource(Res.string.known_batch_top, batch.detail)
    KnownSource.ANKI_DECK -> stringResource(Res.string.known_batch_anki, batch.detail)
    KnownSource.WORD_LIST -> stringResource(Res.string.known_batch_list, batch.detail)
    KnownSource.WANIKANI -> stringResource(
        if (batch.detail == KnownWords.WANIKANI_KANJI) Res.string.known_batch_wanikani_kanji else Res.string.known_batch_wanikani,
    )
    KnownSource.QUIZ -> stringResource(Res.string.known_batch_quiz, "%,d".format(batch.detail.toIntOrNull() ?: 0))
}

@Composable
private fun KnownWordsDialogs(flow: KnownWordsFlow, onOpenDictionaries: (() -> Unit)?) {
    val withNotifications = rememberWithNotifications()
    when (val step = flow.step) {
        null -> Unit
        KnownWordsFlow.Step.Working -> AlertDialog(
            onDismissRequest = flow::cancel,
            title = { Text(stringResource(Res.string.known_working)) },
            text = { MotionSpinner() },
            confirmButton = {},
            dismissButton = { TextButton(onClick = flow::cancel) { Text(stringResource(Res.string.action_cancel)) } },
        )
        KnownWordsFlow.Step.Paste -> {
            var text by rememberSaveable { mutableStateOf("") }
            AlertDialog(
                // Back or a stray tap must not throw away pasted text; Cancel does.
                onDismissRequest = { if (text.isBlank()) flow.cancel() },
                properties = DialogProperties(dismissOnClickOutside = false),
                title = { Text(stringResource(Res.string.known_paste)) },
                text = {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(stringResource(Res.string.known_paste_hint)) },
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    TextButton(onClick = { flow.pasted(text) }, enabled = text.isNotBlank()) { Text(stringResource(Res.string.known_check)) }
                },
                dismissButton = { TextButton(onClick = flow::cancel) { Text(stringResource(Res.string.action_cancel)) } },
            )
        }
        KnownWordsFlow.Step.WaniKani -> {
            // Kept in the flow, not rememberSaveable: the token must not be written to the saved instance state.
            val token = flow.waniKaniToken
            val kanji = flow.waniKaniKanji
            AlertDialog(
                onDismissRequest = flow::cancel,
                title = { Text(stringResource(Res.string.known_wanikani)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.known_wanikani_intro))
                        OutlinedTextField(
                            value = token,
                            onValueChange = { flow.waniKaniToken = it },
                            label = { Text(stringResource(Res.string.known_wanikani_token)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            // A secret: no suggestions, nothing learnt by the keyboard.
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { if (token.isNotBlank()) flow.waniKani() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().toggleable(kanji, role = Role.Checkbox) { flow.waniKaniKanji = it },
                        ) {
                            Checkbox(checked = kanji, onCheckedChange = null)
                            Text(stringResource(Res.string.known_wanikani_kanji), modifier = Modifier.padding(start = 8.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .toggleable(flow.waniKaniRemember, role = Role.Checkbox) { flow.rememberWaniKani(it) },
                        ) {
                            Checkbox(checked = flow.waniKaniRemember, onCheckedChange = null)
                            Text(stringResource(Res.string.known_wanikani_remember), modifier = Modifier.padding(start = 8.dp))
                        }
                        Text(stringResource(Res.string.known_wanikani_privacy), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = flow::waniKani, enabled = token.isNotBlank()) { Text(stringResource(Res.string.known_check)) }
                },
                dismissButton = { TextButton(onClick = flow::cancel) { Text(stringResource(Res.string.action_cancel)) } },
            )
        }
        is KnownWordsFlow.Step.Quiz -> {
            val questions = step.setup.questions
            val question = questions[step.answers.size]
            val word = question.word
            AlertDialog(
                // Back undoes the last answer (leaves at the first question); a stray tap outside does nothing.
                onDismissRequest = flow::quizBack,
                properties = DialogProperties(dismissOnClickOutside = false),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(Res.string.known_quiz_title, step.answers.size + 1, questions.size),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = flow::cancel) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_cancel))
                        }
                    }
                },
                text = {
                    val quizScroll = rememberScrollState()
                    LaunchedEffect(step.answers.size) { quizScroll.scrollTo(0) }
                    Column(
                        modifier = Modifier.fillMaxWidth().verticalScroll(quizScroll),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(question.shown, style = MaterialTheme.typography.displaySmall.ja(), textAlign = TextAlign.Center)
                        if (word.reading != question.shown) Text(word.reading, style = MaterialTheme.typography.titleMedium.ja())
                        TextButton(onClick = flow::undoAnswer, enabled = step.answers.isNotEmpty()) {
                            Text(stringResource(Res.string.known_quiz_back))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { flow.answer(true) }) { Text(stringResource(Res.string.known_quiz_know)) } },
                dismissButton = { TextButton(onClick = { flow.answer(false) }) { Text(stringResource(Res.string.known_quiz_dont)) } },
            )
        }
        is KnownWordsFlow.Step.QuizResult -> {
            // The slider moves on a log scale: a step near 1,000 words matters more than one near 10,000.
            var position by rememberSaveable { mutableFloatStateOf(ln(step.estimate.coerceAtLeast(10).toFloat())) }
            val n = PlacementQuiz.tidy(exp(position).toInt()).coerceAtMost(step.setup.size)
            AlertDialog(
                onDismissRequest = flow::quizBack,
                properties = DialogProperties(dismissOnClickOutside = false),
                title = { Text(stringResource(Res.string.known_quiz_result, "%,d".format(n))) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(Res.string.known_quiz_result_text))
                        val label = stringResource(Res.string.known_quiz_slider)
                        val value = stringResource(Res.string.known_quiz_slider_value, "%,d".format(n))
                        PlainSlider(
                            value = position,
                            onValueChange = { position = it },
                            valueRange = ln(10f)..ln(step.setup.size.toFloat()),
                            // Read as the word count, not as a position on the log scale.
                            modifier = Modifier.semantics {
                                contentDescription = label
                                stateDescription = value
                            },
                        )
                    }
                },
                confirmButton = { TextButton(onClick = { flow.quizReview(step, n) }) { Text(stringResource(Res.string.known_quiz_continue)) } },
                dismissButton = { TextButton(onClick = flow::cancel) { Text(stringResource(Res.string.action_cancel)) } },
            )
        }
        is KnownWordsFlow.Step.Problem -> AlertDialog(
            onDismissRequest = flow::cancel,
            text = { Text(step.message) },
            confirmButton = {
                val offer = step.offer
                if (offer != null) {
                    TextButton(onClick = { withNotifications { flow.download(offer) } }) {
                        Text(stringResource(Res.string.known_frequency_download, offer.sizeMb))
                    }
                } else if (step.retryWaniKani) {
                    TextButton(onClick = flow::showWaniKani) { Text(stringResource(Res.string.action_retry)) }
                } else if (step.inDictionaries && onOpenDictionaries != null) {
                    TextButton(onClick = onOpenDictionaries) { Text(stringResource(Res.string.known_open_dictionaries)) }
                } else {
                    TextButton(onClick = flow::cancel) { Text(stringResource(Res.string.action_close)) }
                }
            },
            dismissButton = if (step.offer != null || step.retryWaniKani || (step.inDictionaries && onOpenDictionaries != null)) {
                { TextButton(onClick = flow::cancel) { Text(stringResource(Res.string.action_close)) } }
            } else {
                null
            },
        )
        is KnownWordsFlow.Step.Review -> {
            val plan = step.plan
            val change = plan.change
            AlertDialog(
                onDismissRequest = flow::cancel,
                title = { Text(pluralStringResource(Res.plurals.anki_known_title, change.changed, change.changed)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            when (plan.source) {
                                KnownSource.TOP_N -> stringResource(Res.string.known_review_top, plan.detail, step.dictionary.orEmpty())
                                KnownSource.QUIZ -> stringResource(Res.string.known_quiz_review, "%,d".format(plan.detail.toIntOrNull() ?: 0), step.dictionary.orEmpty())
                                KnownSource.ANKI_DECK -> stringResource(Res.string.known_review_anki, plan.detail)
                                KnownSource.WANIKANI -> stringResource(
                                    if (plan.detail == KnownWords.WANIKANI_KANJI) Res.string.known_review_wanikani_kanji else Res.string.known_review_wanikani,
                                )
                                else -> stringResource(Res.string.known_review_list, plan.detail)
                            },
                        )
                        Text(pluralStringResource(Res.plurals.known_review_marks, change.changed, change.changed, change.created, change.upgraded))
                        if (change.unchanged > 0) Text(pluralStringResource(Res.plurals.known_review_already, change.unchanged, change.unchanged))
                        if (plan.resolved.names > 0) Text(pluralStringResource(Res.plurals.known_review_names, plan.resolved.names, plan.resolved.names))
                        if (plan.skipped > 0) Text(pluralStringResource(Res.plurals.known_review_skipped, plan.skipped, plan.skipped))
                        if (plan.resolved.unmatched.isNotEmpty()) {
                            Text(
                                stringResource(
                                    Res.string.known_review_unmatched,
                                    plan.resolved.unmatched.size,
                                    plan.resolved.unmatched.take(PREVIEW_UNMATCHED).joinToString("、"),
                                ),
                            )
                        }
                        if (change.changed > 0) Text(stringResource(Res.string.known_review_undo))
                    }
                },
                confirmButton = {
                    TextButton(onClick = { flow.confirm(plan) }, enabled = change.changed > 0) { Text(stringResource(Res.string.anki_known_mark)) }
                },
                dismissButton = { TextButton(onClick = flow::cancel) { Text(stringResource(Res.string.action_cancel)) } },
            )
        }
    }
}

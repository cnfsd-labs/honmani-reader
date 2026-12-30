package app.honmani.reader.ui.decks

import app.honmani.reader.data.review.ReviewScope
import kotlinx.coroutines.ensureActive
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.decks.AnkiPackage
import app.honmani.reader.data.decks.AnkiPackageException
import app.honmani.reader.data.decks.DeckFields
import app.honmani.reader.data.decks.DeckImporter
import app.honmani.reader.data.decks.DeckRole
import app.honmani.reader.data.decks.DeckSample
import app.honmani.reader.data.decks.DeckText
import app.honmani.reader.data.decks.NoSpaceForDeckException
import app.honmani.reader.data.settings.ReviewAutoPlay
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.PickedPlatformFile
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.deck_added
import app.honmani.reader.sharedui.resources.deck_added_progress
import app.honmani.reader.sharedui.resources.deck_failed
import app.honmani.reader.sharedui.resources.deck_no_space
import app.honmani.reader.sharedui.resources.deck_no_words
import app.honmani.reader.sharedui.resources.deck_not_a_deck
import app.honmani.reader.sharedui.resources.deck_too_large
import app.honmani.reader.sharedui.resources.deck_updated
import app.honmani.reader.sharedui.resources.deck_updated_none
import app.honmani.reader.ui.review.loadPicture
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Adding an Anki deck file: it is read, the reader sees one of its cards and may correct which field holds what, and
 * then its words and media are copied. Nothing is kept before the last step; closing the sheet stops any step.
 */
class DeckImportViewModel(private val container: HonmaniContainer) : ViewModel() {
    sealed interface Step {
        data class Reading(val name: String) : Step

        data class Choose(
            val source: AnkiPackage,
            val name: String,
            /** Which of [AnkiPackage.noteTypes]. */
            val type: Int,
            val roles: Map<DeckRole, Int>,
            val withProgress: Boolean = true,
            /** Take over [AnkiPackage.schedule]. */
            val withSchedule: Boolean = true,
            /** A deck of this name was added before: its words and media are replaced. */
            val again: Boolean = false,
            /** Reviews say the word when the answer shows; offered for a deck with recordings while nothing plays by itself. */
            val playSound: Boolean = true,
            /** Answers count in AnkiDroid as well, and those given there here. */
            val share: Boolean = false,
            /** The note shown as the example, among those with a word. */
            val example: Int = 0,
        ) : Step {
            val fieldNames: List<String> get() = source.noteTypes[type].fieldNames

            /** The notes with a word, as cards. */
            val samples: List<DeckSample> by lazy { source.noteTypes[type].notes.mapNotNull { DeckImporter.sample(source, it, roles) } }

            /** The words to learn: one that is in the deck twice counts once, as [DeckImporter.import] takes it. */
            val words: Int by lazy { samples.distinctBy { it.word to it.reading }.size }

            /** The notes that make no word of their own: repeated words and those without one. */
            val left: Int get() = source.noteTypes[type].notes.size - words

            /** The words of the [left] notes that repeat one, and what stands in those without a word. */
            val leftOut: Pair<List<String>, List<String>> by lazy {
                val repeated = ArrayList<String>()
                val none = ArrayList<String>()
                val seen = HashSet<Pair<String, String?>>()
                for (note in source.noteTypes[type].notes) {
                    val card = DeckImporter.sample(source, note, roles)
                    if (card == null) none += note.fields.firstNotNullOfOrNull { field -> DeckText.plain(field).ifEmpty { null } }.orEmpty().replace("\n", " ").take(LEFT_TEXT)
                    else if (!seen.add(card.word to card.reading)) repeated += card.word
                }
                repeated to none.filter { it.isNotEmpty() }
            }

            /** Notes that were studied in Anki; 0 for a deck shared without its reviews. */
            val studied: Int by lazy { source.noteTypes[type].notes.count { it.progress != null } }
        }

        data class Copying(val name: String, val progress: Float) : Step
    }

    var step by mutableStateOf<Step?>(null)
        private set

    private var job: Job? = null
    private var opened: AnkiPackage? = null
    private val root = File(container.cacheDir, "deck-import")

    /** Of one import: a stopped one may still be reading its files when the next begins. */
    private var workDir = File(root, "0")

    fun open(picked: PickedPlatformFile) {
        if (step != null) return
        val fileName = picked.name.substringBeforeLast('.')
        step = Step.Reading(fileName)
        val workDir = File(root, System.nanoTime().toString()).also { workDir = it }
        job = viewModelScope.launch {
            guarded {
                val chosen = withContext(Dispatchers.IO) {
                    workDir.mkdirs()
                    // A document is a stream, and a ZIP has to be read from its end.
                    val file = picked.localFile ?: File(workDir, "deck.apkg").also { copy ->
                        val input = picked.openStream() ?: throw IOException("The file can't be opened")
                        input.use { from ->
                            copy.outputStream().use { to ->
                                val buffer = ByteArray(1 shl 16)
                                var copied = 0L
                                while (true) {
                                    ensureActive()
                                    val read = from.read(buffer)
                                    if (read < 0) break
                                    to.write(buffer, 0, read)
                                    copied += read
                                    if (copied > MAX_FILE_BYTES) throw AnkiPackageException(AnkiPackageException.Reason.TOO_LARGE, "Deck file over the limit")
                                    if (workDir.usableSpace < SPARE_BYTES) throw NoSpaceForDeckException()
                                }
                            }
                        }
                    }
                    ensureActive()
                    val source = AnkiPackage.open(file, workDir)
                    try {
                        ensureActive()
                    } catch (e: CancellationException) {
                        source.close()
                        throw e
                    }
                    opened = source
                    val types = source.noteTypes.map { type -> type to DeckFields.guess(type.fieldNames, type.notes.map { it.fields }) }
                    // The note type that gives the most words; its samples are worked out here, off the main thread.
                    types.mapIndexed { i, (_, roles) -> Step.Choose(source, source.name.ifEmpty { fileName }, i, roles) }
                        .maxByOrNull { it.samples.size }?.takeIf { it.samples.isNotEmpty() }?.withExample()
                }
                if (chosen == null) finish(textOf(Res.string.deck_no_words)) else step = container.deckStore.all().any { it.name == chosen.name }.let { again -> chosen.copy(again = again, withSchedule = !again) }
            }
        }
    }

    fun setType(type: Int) = change { choose ->
        val chosen = choose.source.noteTypes[type]
        choose.copy(type = type, roles = DeckFields.guess(chosen.fieldNames, chosen.notes.map { it.fields })).withExample()
    }

    /** [field] null: the deck has none. */
    fun setField(role: DeckRole, field: Int?) = change { choose ->
        choose.copy(roles = if (field == null) choose.roles - role else choose.roles + (role to field)).let { if (role == DeckRole.WORD) it.withExample() else it }
    }

    fun setWithProgress(on: Boolean) {
        (step as? Step.Choose)?.let { step = it.copy(withProgress = on) }
    }

    fun setWithSchedule(on: Boolean) {
        (step as? Step.Choose)?.let { step = it.copy(withSchedule = on) }
    }

    /** Whether to offer [Step.Choose.playSound]. */
    fun offersSound(choose: Step.Choose): Boolean =
        !choose.again && choose.samples.getOrNull(choose.example)?.wordAudio != null && container.reviewSettings.autoPlay.value == ReviewAutoPlay.OFF

    fun setPlaySound(on: Boolean) {
        (step as? Step.Choose)?.let { step = it.copy(playSound = on) }
    }

    /** Whether to offer [Step.Choose.share]: with an AnkiDroid on the phone, until it is on. */
    val offersSharing: Boolean by lazy {
        container.ankiAnswers != null && !container.ankiAnswerSettings.on.value && container.ankiSettings.enabledChoice.value != false && container.ankiApi.packageName() != null
    }

    fun setShare(on: Boolean) {
        (step as? Step.Choose)?.let { step = it.copy(share = on) }
    }

    fun nextExample() {
        (step as? Step.Choose)?.let { if (it.samples.isNotEmpty()) step = it.copy(example = (it.example + 1) % it.samples.size) }
    }

    /** Works the samples out off the main thread before they are shown. */
    private fun change(edit: (Step.Choose) -> Step.Choose) {
        val choose = step as? Step.Choose ?: return
        job?.cancel()
        job = viewModelScope.launch {
            val changed = withContext(Dispatchers.Default) { edit(choose).also { it.samples } }
            if (step is Step.Choose) step = changed
        }
    }

    /** A card with everything the deck has shows best what comes over. */
    private fun Step.Choose.withExample(): Step.Choose {
        val best = samples.take(EXAMPLES).withIndex().maxByOrNull { (_, card) ->
            listOf(card.meaning.isNotEmpty(), card.sentence.end > 0, card.sentenceMeaning.isNotEmpty(), card.picture != null, card.wordAudio != null).count { it }
        }
        return copy(example = best?.index ?: 0)
    }

    /** The picture of an example, from the deck file. */
    suspend fun picture(name: String): ImageBitmap? {
        val source = opened ?: return null
        val file = File(workDir, "example")
        val copied = withContext(Dispatchers.IO) {
            try {
                source.copyMedia(name, file)
            } catch (e: Exception) {
                // Closed under the example, or damaged: the card shows without it.
                logWarning(TAG, "No picture for the example", e)
                false
            }
        }
        return if (copied) loadPicture(file) else null
    }

    fun import() {
        val choose = step as? Step.Choose ?: return
        step = Step.Copying(choose.name, 0f)
        job?.cancel()
        job = viewModelScope.launch {
            guarded {
                val done = container.deckImporter.import(
                    choose.source, choose.source.noteTypes[choose.type], choose.roles, choose.name,
                    withProgress = choose.withProgress, knownAfterDays = container.reviewSettings.knownAfterDays.value,
                ) { progress ->
                    // Whole percents: a deck has thousands of files.
                    val shown = (step as? Step.Copying)?.progress ?: return@import
                    if (progress - shown >= 0.01f || progress >= 1f) step = Step.Copying(choose.name, progress)
                }
                // A deck added again has a new id; chosen for the reviews, it stays that.
                container.reviewScope.update { if (it is ReviewScope.Deck && it.name == done.deck.name) ReviewScope.Deck(done.deck.id, done.deck.name) else it }
                choose.source.schedule?.takeIf { choose.withSchedule }?.let { schedule ->
                    schedule.parameters?.let(container.reviewSettings::setParameters)
                    schedule.retention?.let(container.reviewSettings::setRetention)
                }
                if (choose.withProgress && choose.studied > 0) container.reviewSettings.retireLikeAnki()
                if (choose.share) container.ankiAnswerSettings.setOn(true)
                // Those given there meanwhile, also for a deck added again.
                container.fetchAnkiAnswers()
                if (choose.playSound && offersSound(choose)) container.reviewSettings.setAutoPlay(ReviewAutoPlay.ON_REVEAL)
                val new = done.added
                val added = when (new) {
                    null -> pluralOf(Res.plurals.deck_added, done.deck.cards.size, done.deck.cards.size, choose.name)
                    0 -> textOf(Res.string.deck_updated_none, choose.name)
                    else -> pluralOf(Res.plurals.deck_updated, new, new, choose.name)
                }
                finish(if (done.known + done.learning == 0) added else added + " " + textOf(Res.string.deck_added_progress, done.known, done.learning))
            }
        }
    }

    fun cancel() {
        val stopped = job
        stopped?.cancel()
        job = null
        step = null
        close(after = stopped)
    }

    private fun finish(message: String) {
        step = null
        close()
        container.showMessage(message)
    }

    /** Lets go of the package and its files, once [after] has let go of them. */
    private fun close(after: Job? = null) {
        val source = opened
        opened = null
        val dir = workDir
        container.applicationScope.launch(Dispatchers.IO) {
            after?.join()
            source?.close()
            dir.deleteRecursively()
        }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning(TAG, "Adding a deck failed", e)
            finish(
                textOf(
                    when {
                        e is NoSpaceForDeckException || e.message?.contains("ENOSPC") == true -> Res.string.deck_no_space
                        e is AnkiPackageException && e.reason == AnkiPackageException.Reason.TOO_LARGE -> Res.string.deck_too_large
                        e is AnkiPackageException -> Res.string.deck_not_a_deck
                        else -> Res.string.deck_failed
                    },
                ),
            )
        }
    }

    override fun onCleared() = cancel()

    companion object {
        private const val TAG = "Honmani.decks"
        private const val EXAMPLES = 40
        private const val LEFT_TEXT = 24
        private const val MAX_FILE_BYTES = 4L * 1024 * 1024 * 1024
        private const val SPARE_BYTES = 200L * 1024 * 1024

        fun factory(container: HonmaniContainer) = viewModelFactory { initializer { DeckImportViewModel(container) } }
    }
}

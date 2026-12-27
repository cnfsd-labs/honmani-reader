package app.honmani.reader.known

import app.honmani.reader.anki.AnkiProgress
import app.honmani.reader.anki.DeckProgress
import app.honmani.reader.anki.DeckWord
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.words.KnownBatchRepository
import app.honmani.reader.data.words.KnownCandidate
import app.honmani.reader.data.words.KnownChange
import app.honmani.reader.data.words.KnownSource
import app.honmani.reader.data.words.LearningCandidate
import app.honmani.reader.lookup.JapaneseText
import kotlin.random.Random

/**
 * A seeding action worked out and ready to confirm: [resolved] are the words it would mark,
 * [change] what that does to the saved words, [skipped] the lines or notes that held no word.
 */
class KnownPlan(
    val source: KnownSource,
    val detail: String,
    val resolved: ResolvedWords,
    val change: KnownChange,
    val skipped: Int = 0,
    /** Words the reader is still learning, which join their saved words (only from an Anki deck). */
    val learning: List<LearningWord> = emptyList(),
    /** Words of the deck the plan leaves out because the reader has not studied them yet. */
    val leftOut: Int = 0,
)

/** A word the reader is learning in Anki: its note there and how well it is remembered. */
class LearningWord(val candidate: KnownCandidate, val note: Long, val progress: AnkiProgress)

/** The answer to [KnownWords.planTopN]. */
sealed interface TopNResult {
    /** A dictionary the most common words need is not installed and turned on. */
    data class Missing(val dictionary: MissingDictionary) : TopNResult

    data class Ready(val plan: KnownPlan, val dictionary: String) : TopNResult
}

/** What the most common words and the quiz lack. */
enum class MissingDictionary {
    /** No frequency dictionary (ranks), so "the N most common words" has no meaning. */
    FREQUENCY,

    /** Ranks, but no word dictionary to tell which ranked words are words, and what they mean. */
    WORDS,
}

/**
 * A row of the frequency dictionary: the word as written and its reading, and whether this rank is the
 * word's in kana ([usuallyKana], Jiten's mark: ここ, これ, この, for 此処, 是, 此の).
 */
data class RankedWord(val written: String, val reading: String?, val usuallyKana: Boolean = false) {
    /** The word's kana spelling, if this rank is the one in kana. */
    fun kanaSpelling(): String? =
        if (usuallyKana) (reading?.takeIf { it.isNotEmpty() } ?: written).takeIf(::isKanaOnly) else null
}

private fun isKanaOnly(text: String) = text.isNotEmpty() && text.all { JapaneseText.isKana(it) }

/**
 * One question of the quick quiz: the word at [rank] of the frequency dictionary (1 = most common).
 * A word [usuallyKana] is asked in kana (ここ, not 此処), as books write it.
 */
class QuizQuestion(val rank: Int, val word: KnownCandidate, val usuallyKana: Boolean = false) {
    /** The kana spelling, when it is the one asked; null for other words. */
    private val kana: String? = word.reading.takeIf { usuallyKana && it != word.expression && isKanaOnly(it) }

    /** What the question shows. */
    val shown: String get() = kana ?: word.expression

    /**
     * What a "know" answer marks: the dictionary word, and its kana spelling as a word of its own,
     * because a book that writes ここ is matched by that spelling and not by 此処 ([KnownWordsTest]).
     */
    val marked: List<KnownCandidate> =
        listOfNotNull(word, kana?.let { KnownCandidate(it, it, word.gloss) })
}

/** The questions of one quiz, and how many ranked words the slider can reach ([size]). */
class QuizSetup(val dictionary: String, val size: Int, val questions: List<QuizQuestion>)

/**
 * Marking many words as Known: a word list, the most common words, an Anki deck. Each is first
 * worked out into a [KnownPlan] (nothing is saved), then [confirm]ed into one undoable batch.
 */
class KnownWords(
    private val resolver: KnownWordResolver,
    val batches: KnownBatchRepository,
    /** The frequency dictionary ranks come from, with its title; null if none is installed. */
    private val frequencyDictionary: suspend () -> Pair<Long, String>?,
    /** Whether a word dictionary (not only frequencies or kanji) is installed and turned on. */
    private val hasWordDictionary: suspend () -> Boolean,
    /** The words ranked [maxRank] or better in a frequency dictionary, most common first. */
    private val topWords: suspend (dictionary: Long, maxRank: Int) -> List<RankedWord>,
    private val waniKani: WaniKaniClient = WaniKaniClient(),
) {
    /**
     * The WaniKani items at Guru (stage 5) or above, read with the reader's [token] (used for this call
     * only). The plan's detail is [WANIKANI_KANJI] if kanji are included, else [WANIKANI_VOCABULARY];
     * null if there are no such items. Throws [WaniKaniException].
     */
    suspend fun planWaniKani(token: String, includeKanji: Boolean, onProgress: (Int) -> Unit = {}): KnownPlan? {
        val items = waniKani.knownItems(token, includeKanji)
        if (items.isEmpty()) return null
        val wanted = items.map { WantedWord(it.characters, it.reading) }
        return plan(KnownSource.WANIKANI, if (includeKanji) WANIKANI_KANJI else WANIKANI_VOCABULARY, wanted, deinflect = false, skipped = 0, onProgress)
    }

    suspend fun planWordList(name: String, list: ParsedWordList, onProgress: (Int) -> Unit = {}): KnownPlan =
        plan(KnownSource.WORD_LIST, name, list.entries.map { WantedWord(it.word, it.reading) }, deinflect = true, skipped = list.skippedLines, onProgress)

    /** The words of an Anki deck's notes, as the notes spell them. */
    suspend fun planDeck(deck: String, words: Collection<WantedWord>, skippedNotes: Int, onProgress: (Int) -> Unit = {}): KnownPlan =
        plan(KnownSource.ANKI_DECK, deck, words, deinflect = true, skipped = skippedNotes, onProgress)

    /**
     * Of [everyWord] (from [planDeck] with the same [words]) only what the reader has studied: the
     * known words, and those still being learned with their progress. The rest is left out.
     */
    suspend fun planStudied(everyWord: KnownPlan, words: Collection<DeckWord>, progress: DeckProgress): KnownPlan {
        val notes = words.groupBy({ WantedWord(it.form, it.reading) }, { it.note })
        val known = ArrayList<KnownCandidate>()
        val learning = ArrayList<LearningWord>()
        var leftOut = 0
        for (word in everyWord.resolved.words) {
            val ofWord = everyWord.resolved.asked[word].orEmpty().flatMap { notes[it].orEmpty() }
            val note = ofWord.firstOrNull { it in progress.learning }
            when {
                ofWord.any { it in progress.known } -> known += word
                note != null -> learning += LearningWord(word, note, progress.learning.getValue(note))
                else -> leftOut++
            }
        }
        return KnownPlan(
            everyWord.source, everyWord.detail,
            ResolvedWords(known, everyWord.resolved.unmatched, everyWord.resolved.names),
            batches.preview(known, learning.map { it.candidate }), everyWord.skipped, learning, leftOut,
        )
    }

    /**
     * The [n] most common words by the frequency dictionary, particles and basic grammar words
     * included, names left out; words the installed dictionaries lack are skipped.
     */
    suspend fun planTopN(n: Int, onProgress: (Int) -> Unit = {}): TopNResult {
        missingDictionary()?.let { return TopNResult.Missing(it) }
        val (id, title) = frequencyDictionary() ?: return TopNResult.Missing(MissingDictionary.FREQUENCY)
        val ranked = topWords(id, n)
        val resolved = withKanaSpellings(resolver.resolve(ranked.map { WantedWord(it.written, it.reading) }, deinflect = false, onProgress), ranked)
        return TopNResult.Ready(KnownPlan(KnownSource.TOP_N, n.toString(), resolved, batches.preview(resolved.words)), title)
    }

    /** What the most common words and the quiz lack, the frequency list first; null if nothing. */
    suspend fun missingDictionary(): MissingDictionary? = when {
        frequencyDictionary() == null -> MissingDictionary.FREQUENCY
        !hasWordDictionary() -> MissingDictionary.WORDS
        else -> null
    }

    /**
     * The words to ask in the quick quiz, spread over the frequency dictionary's ranks (see
     * [PlacementQuiz]); null if no frequency dictionary with enough words or no word dictionary is
     * installed ([missingDictionary] tells which). A rank whose word no dictionary explains, or which
     * is a name, is not asked.
     */
    suspend fun prepareQuiz(random: Random = Random.Default): QuizSetup? {
        if (!hasWordDictionary()) return null
        val (id, title) = frequencyDictionary() ?: return null
        val ranked = topWords(id, PlacementQuiz.MAX_WORDS).take(PlacementQuiz.MAX_WORDS)
        if (ranked.size < MIN_QUIZ_WORDS) return null
        val seen = HashSet<String>()
        // Each reading of a written form is a ranked row of its own; only the best-ranked reading is
        // asked (女性 as じょせい, not にょしょう). The ranks stay those of the list, which planQuiz cuts.
        val firstReading = HashMap<String, String?>()
        for (row in ranked) if (row.written !in firstReading) firstReading[row.written] = row.reading
        // Jiten gives every reading of a written form the same rank, in no order (今日: こんち, きょう):
        // with several, the resolver picks the best-ranked one, then the dictionary's first.
        val severalReadings = ranked.filterNot { it.usuallyKana }.groupBy({ it.written }, { it.reading })
            .filterValues { it.distinct().size > 1 }.keys
        // The drawn ranks are spread over the whole list, function words included, so that the
        // estimate stays in ranks of the full list; each moves forward to the nearest word that
        // says something about vocabulary and is asked with its own rank. The word classes are
        // looked up for these candidates only. A dictionary set without any word class (a
        // frequency list alone) asks whatever the ranks give.
        var hasClasses: Boolean? = null
        val askable = PlacementQuiz.stepToAskable(PlacementQuiz.sampleRanks(ranked.size, random), ranked.size) { batch ->
            val rows = batch.map { ranked[it - 1] }
            val firstReadings = rows.map { firstReading[it.written] == it.reading }
            val classes = resolver.wordClasses(rows.filterIndexed { i, _ -> firstReadings[i] }.map { WantedWord(it.written, it.reading) }).iterator()
            val perRow = firstReadings.map { if (it) classes.next() else null }
            if (hasClasses == null) hasClasses = perRow.any { entries -> entries?.any { it.isNotEmpty() } == true }
            perRow.map { entries -> entries != null && (hasClasses == false || PartsOfSpeech.isAskable(entries)) }
        }
        val questions = askable.mapNotNull { rank ->
            val row = ranked[rank - 1]
            val reading = row.reading.takeIf { row.usuallyKana || row.written !in severalReadings }
            val word = resolver.resolve(listOf(WantedWord(row.written, reading)), deinflect = false).words.firstOrNull()
            if (word != null && seen.add(word.expression)) QuizQuestion(rank, word, usuallyKana = row.usuallyKana) else null
        }
        return QuizSetup(title, ranked.size, questions)
    }

    /**
     * What the quiz would mark: the [n] most common words, minus every word answered "don't know"
     * (by written form), plus every word answered "know" (also beyond [n]).
     */
    suspend fun planQuiz(n: Int, answers: List<Pair<QuizQuestion, Boolean>>, onProgress: (Int) -> Unit = {}): TopNResult {
        missingDictionary()?.let { return TopNResult.Missing(it) }
        val (id, title) = frequencyDictionary() ?: return TopNResult.Missing(MissingDictionary.FREQUENCY)
        val ranked = topWords(id, PlacementQuiz.MAX_WORDS).take(PlacementQuiz.MAX_WORDS).take(n)
        val resolved = withKanaSpellings(resolver.resolve(ranked.map { WantedWord(it.written, it.reading) }, deinflect = false, onProgress), ranked)
        val unknown = answers.filterNot { it.second }.flatMapTo(HashSet()) { (question, _) -> question.marked.map { it.expression } }
        val words = LinkedHashMap<String, KnownCandidate>()
        for (word in resolved.words) if (word.expression !in unknown) words.putIfAbsent("${word.expression}\u0000${word.reading}", word)
        for ((question, known) in answers) if (known) for (word in question.marked) words.putIfAbsent("${word.expression}\u0000${word.reading}", word)
        val kept = ResolvedWords(words.values.toList(), resolved.unmatched, resolved.names)
        return TopNResult.Ready(KnownPlan(KnownSource.QUIZ, n.toString(), kept, batches.preview(kept.words)), title)
    }

    /**
     * Words the frequency dictionary ranks in kana (ここ for 此処) also as that spelling: the books
     * that write ここ are matched by it, a known 此処 does not cover them.
     */
    private fun withKanaSpellings(resolved: ResolvedWords, ranked: List<RankedWord>): ResolvedWords {
        val kana = ranked.mapNotNullTo(HashSet()) { it.kanaSpelling() }
        if (kana.isEmpty()) return resolved
        val words = LinkedHashMap<String, KnownCandidate>()
        for (word in resolved.words) {
            words.putIfAbsent("${word.expression}\u0000${word.reading}", word)
            if (word.reading in kana && word.reading != word.expression) {
                words.putIfAbsent("${word.reading}\u0000${word.reading}", KnownCandidate(word.reading, word.reading, word.gloss))
            }
        }
        return ResolvedWords(words.values.toList(), resolved.unmatched, resolved.names)
    }

    /**
     * Saves the plan as one batch; returns its id (null if nothing changed) and what changed.
     * [review]: the review card a word still being learned goes on with here; null if the reader
     * keeps reviewing those in Anki.
     */
    suspend fun confirm(plan: KnownPlan, review: ((AnkiProgress) -> ReviewCardEntity)? = null) = batches.apply(
        plan.source, plan.detail, plan.resolved.words,
        plan.learning.map { LearningCandidate(it.candidate, it.note.takeIf { review == null }, review?.invoke(it.progress)) },
    )

    private suspend fun plan(
        source: KnownSource,
        detail: String,
        wanted: Collection<WantedWord>,
        deinflect: Boolean,
        skipped: Int,
        onProgress: (Int) -> Unit,
    ): KnownPlan {
        val resolved = resolver.resolve(wanted.toList(), deinflect, onProgress)
        return KnownPlan(source, detail, resolved, batches.preview(resolved.words), skipped)
    }

    companion object {
        /** [KnownPlan.detail] of a WaniKani plan with vocabulary only, and with kanji too. */
        const val WANIKANI_VOCABULARY = "vocabulary"
        const val WANIKANI_KANJI = "vocabulary and kanji"

        /** A frequency dictionary with fewer ranked words than this cannot place anyone. */
        private const val MIN_QUIZ_WORDS = 500
    }
}

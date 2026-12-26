package app.honmani.reader.data.words

import app.honmani.reader.data.readStored
import app.honmani.reader.data.writeTextAtomically
import app.honmani.reader.data.difficulty.BookWords
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.lookup.JapaneseText
import java.io.File
import java.lang.ref.SoftReference
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.putJsonArray

/** A word as read so far, over all graded books: its frequency rank and how many times it was read. */
data class ReadWord(val rank: Int, val reads: Int)

/** What the reader has read, and how well they know each word ([WordProgress]). */
class WordKnowledge(
    /** Every word in the parts of graded books read ([ReadStretches]), by dictionary form. */
    val read: Map<String, ReadWord>,
    /** Looked-up words' progress, by word id. */
    val progress: Map<Long, WordStep>,
    /** Dictionary forms of looked-up words not known yet. */
    val learning: Set<String>,
    /** The share of each graded book read (0 to 1), by content hash. */
    val readShares: Map<String, Float> = emptyMap(),
    /**
     * How words not known yet were written where they were last looked up (食べました, ねこ):
     * marked as written, also where the book's splitter finds another word there (ねこ for
     * 猫) or splits it otherwise.
     */
    val learningForms: Set<String> = emptySet(),
    /** Other spellings of a word, which count as the word ([hasRead], [isLearning]). */
    val variants: SpellingVariants = SpellingVariants.EMPTY,
    /** Dictionary forms of looked-up words that are known now ([WordProgress.KNOWN] steps). */
    val known: Set<String> = emptySet(),
    /**
     * Dictionary forms of ignored words ("Ignore word": names, wrong splits). They are in none of
     * the other sets, and are neither marked nor counted by anything built on this.
     */
    val ignored: Set<String> = emptySet(),
    /** Dictionary forms of the learning words that produced each form in [learningForms]. */
    val learningFormKeys: Map<String, Set<String>> = emptyMap(),
    /** Those of [learning] the reader is more than halfway to knowing ([WordProgress.FAMILIAR]). */
    val familiar: Set<String> = emptySet(),
) {
    /** Whether [key], or another spelling of it, is ignored. */
    fun isIgnored(key: String): Boolean = ignored.isNotEmpty() && (key in ignored || variants.of(key).any { it in ignored })

    /** Whether [key], or another spelling of it, was read. */
    fun hasRead(key: String): Boolean = key in read || variants.of(key).any { it in read }

    /** Whether [key], or another spelling of it, was looked up and is not known yet. */
    fun isLearning(key: String): Boolean = key in learning || variants.of(key).any { it in learning }

    /** Whether the learning word [key], in any spelling, is more than halfway known. */
    fun isFamiliar(key: String): Boolean = familiar.isNotEmpty() && (key in familiar || variants.of(key).any { it in familiar })

    /**
     * Whether the reader knows the word [key], in any spelling: looked up and learned, or met in
     * reading [WordProgress.KNOWN] times, and not being learned now.
     */
    fun isKnown(key: String): Boolean {
        if (isLearning(key) || isIgnored(key)) return false
        val spellings = variants.of(key) + key
        return spellings.any { it in known || (read[it]?.reads ?: 0) >= WordProgress.KNOWN }
    }

    /**
     * Whether the word [key] is new to the reader, in any spelling: never met in reading and not
     * known otherwise either (marked as learned from a lookup or a list, or imported as known).
     */
    fun isNew(key: String): Boolean = !hasRead(key) && !isKnown(key)

    /** [learningForms] by first character, longest first. */
    private val formsByFirst: Map<Char, List<String>> by lazy {
        learningForms.filter { it.isNotEmpty() }.groupBy { it[0] }.mapValues { (_, forms) -> forms.sortedByDescending { it.length } }
    }

    /** The longest of [learningForms] written in [text] at [index] that [fits], if any. */
    fun learningFormAt(text: String, index: Int, fits: (String) -> Boolean = { true }): String? =
        formsByFirst[text[index]]?.firstOrNull { text.startsWith(it, index) && fits(it) }

    /** Dictionary forms of the learning words that were looked up as [form]; empty if unmapped. */
    fun expressionsOfForm(form: String): Set<String> = learningFormKeys[form].orEmpty()

    fun steps(word: WordEntity): Int = progress[word.id]?.steps ?: 0

    fun isKnown(word: WordEntity): Boolean = steps(word) >= WordProgress.KNOWN

    /**
     * Whether the reader probably knows the word [key] of frequency [rank], as the vocabulary
     * estimate counts it: not being learned, and met in reading or within the reader's
     * [vocabulary] (a frequency rank, `VocabularyEstimate.words`).
     */
    fun knows(key: String, rank: Int, vocabulary: Int): Boolean = !isLearning(key) && !isIgnored(key) && (hasRead(key) || rank <= vocabulary)

    /**
     * Words known from reading alone (never looked up in any spelling), with how often each was
     * read, most read first.
     */
    fun knownByReading(lookedUp: Set<String>): List<Pair<String, Int>> =
        read.filter { (key, word) ->
            word.reads >= WordProgress.KNOWN && key !in lookedUp && variants.of(key).none { it in lookedUp } && !isIgnored(key)
        }
            .map { (key, word) -> key to word.reads }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

    companion object {
        val EMPTY = WordKnowledge(emptyMap(), emptyMap(), emptySet())
    }
}

/**
 * Keeps looked-up words' progress between runs: it depends on the order of reads and lookups,
 * which the books and the word list alone don't tell. In app storage, like the book grades; lost,
 * it is worked out again from the totals.
 */
class WordProgressStore(private val file: File) {
    /** Goes up when a restore changed the file: what was loaded before is out of date. */
    @Volatile
    var generation = 0
        private set

    fun load(): Map<Long, WordStep> = synchronized(this) { read() }

    /** Saves [progress], unless a restore changed the file since [generation] was read. */
    fun save(progress: Map<Long, WordStep>, generation: Int) {
        synchronized(this) {
            if (generation == this.generation) save(progress)
        }
    }

    /** Sets the steps of the words in [restored] (from a backup), by word id. */
    fun restore(restored: Map<Long, WordStep>) {
        if (restored.isEmpty()) return
        synchronized(this) {
            save(read() + restored)
            generation++
        }
    }

    /** Sets the word's stored step back to [step] (null: none), as it was before a lookup that is taken back. */
    fun revert(wordId: Long, step: WordStep?) {
        synchronized(this) {
            val all = read().toMutableMap()
            if (step == null) all.remove(wordId) else all[wordId] = step
            save(all)
            generation++
        }
    }

    private fun read(): Map<Long, WordStep> = readStored(file, emptyMap()) {
        val json = Json.parseToJsonElement(it.readText()).jsonObject
        json.entries.associate { (id, element) ->
            val values = element.jsonArray
            id.toLong() to WordStep(
                values[0].jsonPrimitive.int,
                values[1].jsonPrimitive.int,
                values[2].jsonPrimitive.int,
                values[3].jsonPrimitive.boolean,
                values.getOrNull(4)?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
    }

    fun save(progress: Map<Long, WordStep>) {
        synchronized(this) {
            val json = buildJsonObject {
                for ((id, step) in progress) {
                    putJsonArray(id.toString()) {
                        add(step.steps)
                        add(step.reads)
                        add(step.lookups)
                        add(step.learned)
                        add(step.kana)
                    }
                }
            }
            writeTextAtomically(file, json.toString())
        }
    }
}

/**
 * Works out [WordKnowledge] whenever the parts read, the books, their grades or the word list
 * change: the words read from each graded book's words ([BookWords]) in the parts of it read
 * ([ReadStretches]: pages on screen long enough, not everything up to the reader's place), and
 * each looked-up word's progress brought up to date ([WordProgress.update]).
 */
class WordKnowledgeTracker(
    books: Flow<List<BookEntity>>,
    /** [ReadStretches] by content hash. */
    stretches: Flow<Map<String, IntArray>>,
    /** Book grades by content hash. */
    grades: Flow<Map<String, StoredDifficulty>>,
    /** Every saved word. */
    words: Flow<List<WordEntity>>,
    /** A book's words by content hash ([app.honmani.reader.data.difficulty.DifficultyStore.words]). */
    private val bookWords: (String) -> BookWords?,
    private val store: WordProgressStore,
    /** Other spellings of the installed dictionaries' words. */
    private val variants: suspend () -> SpellingVariants = { SpellingVariants.EMPTY },
    context: CoroutineContext = Dispatchers.IO,
    /** Changes arriving closer together than this (page turns, lookups) are worked out once. */
    private val settleMillis: Long = 300,
) {
    /**
     * Words already read, by content hash and grade signature: they only change when a book is graded again.
     * Given up when memory is short (a library of hundreds of read books), then read again.
     */
    private val cache = ConcurrentHashMap<String, Pair<String, SoftReference<BookWords>?>>()
    private var progress: Map<Long, WordStep>? = null
    private var generation = -1

    private class Inputs(
        val hashes: Set<String>,
        val stretches: Map<String, IntArray>,
        val grades: Map<String, StoredDifficulty>,
        val words: List<WordEntity>,
    )

    /**
     * Only what [work] uses counts as a change: a book's place or a word's Anki mark leaves the
     * books and words alone, so turning a page works out nothing unless it read new text.
     */
    @OptIn(FlowPreview::class)
    val knowledge: Flow<WordKnowledge> = combine(
        books.map { list -> list.mapTo(HashSet()) { it.contentHash } }.distinctUntilChanged(),
        stretches.distinctUntilChanged(::sameStretches),
        grades.distinctUntilChanged(),
        words.distinctUntilChanged(::sameWords),
        ::Inputs,
    ).debounce(settleMillis).map { work(it) }.flowOn(context)

    private fun sameStretches(a: Map<String, IntArray>, b: Map<String, IntArray>): Boolean =
        a === b || (a.size == b.size && a.all { (hash, steps) -> b[hash]?.contentEquals(steps) == true })

    /** Whether [a] and [b] agree in everything [work] reads of a word. */
    private fun sameWords(a: List<WordEntity>, b: List<WordEntity>): Boolean {
        if (a === b) return true
        if (a.size != b.size) return false
        for (i in a.indices) {
            val x = a[i]
            val y = b[i]
            if (x.id != y.id || x.expression != y.expression || x.reading != y.reading || x.status != y.status || x.ignored != y.ignored ||
                x.lookupCount != y.lookupCount || x.lastSentence != y.lastSentence ||
                x.lastSurfaceStart != y.lastSurfaceStart || x.lastSurfaceEnd != y.lastSurfaceEnd
            ) return false
        }
        return true
    }

    private suspend fun work(inputs: Inputs): WordKnowledge {
        val stretches = inputs.stretches
        val grades = inputs.grades
        val words = inputs.words
        val read = HashMap<String, ReadWord>()
        val shares = HashMap<String, Float>()
        for (hash in inputs.hashes) {
            val grade = grades[hash]?.takeIf { it.difficulty.score > 0 } ?: continue
            val parts = stretches[hash]?.takeIf { it.isNotEmpty() } ?: continue
            val inBook = wordsOf(hash, grade.signature) ?: continue
            shares[hash] = ReadStretches.share(parts)
            inBook.forEachRead(parts) { key, rank, reads ->
                val before = read[key]
                read[key] = if (before == null) ReadWord(rank, reads) else ReadWord(minOf(before.rank, rank), before.reads + reads)
            }
        }
        val spellings = variants()
        val loaded = store.generation
        val previous = progress?.takeIf { generation == loaded } ?: store.load()
        val updated = words.associate { word ->
            val before = previous[word.id]
            val kana = before?.kana == true || lookedUpInKana(word)
            word.id to WordProgress.update(
                before,
                reads = readsOf(word, kana, read, spellings),
                lookups = word.lookupCount,
                learned = word.status == WordStatus.LEARNED,
            ).copy(kana = kana)
        }
        if (updated != previous) store.save(updated, loaded)
        progress = updated
        generation = loaded
        // Ignored words keep their progress (un-ignoring restores it) but are in none of the sets.
        val ignoredWords = words.filter { it.ignored }
        // Another saved word written the same (other reading) that is not ignored keeps the form in play.
        val kept = words.filter { !it.ignored }.mapTo(HashSet()) { it.expression }
        val ignored = ignoredWords.mapNotNullTo(HashSet()) { word -> word.expression.takeIf { it !in kept } }
        val ignoredIds = ignoredWords.mapTo(HashSet()) { it.id }
        val shown = if (ignoredIds.isEmpty()) updated else updated.filterKeys { it !in ignoredIds }
        val notKnown = words.filter { !it.ignored && (updated[it.id]?.steps ?: 0) < WordProgress.KNOWN }
        val learning = notKnown.mapTo(HashSet()) { it.expression }
        val forms = HashSet<String>()
        val formKeys = HashMap<String, MutableSet<String>>()
        for (word in notKnown) {
            val surface = word.lastSentence
                .takeIf { 0 <= word.lastSurfaceStart && word.lastSurfaceStart < word.lastSurfaceEnd && word.lastSurfaceEnd <= it.length }
                ?.substring(word.lastSurfaceStart, word.lastSurfaceEnd)
                ?.takeIf { it.isNotBlank() }
                ?: continue
            forms += surface
            formKeys.getOrPut(surface) { HashSet() } += word.expression
        }
        val known = words.filter { !it.ignored && (updated[it.id]?.steps ?: 0) >= WordProgress.KNOWN }.mapTo(HashSet()) { it.expression }
        // Saved under two readings, one of them still new: not familiar yet.
        val (familiarWords, newerWords) = notKnown.partition { (updated[it.id]?.steps ?: 0) >= WordProgress.FAMILIAR }
        val familiar = familiarWords.mapTo(HashSet()) { it.expression } - newerWords.mapTo(HashSet()) { it.expression }
        return WordKnowledge(read, shown, learning, shares, forms, spellings, known, ignored, formKeys, familiar)
    }

    /**
     * How often [word] was read: as written in its entry (分かる) or in another spelling (判る),
     * and if it was looked up in kana, also as its reading in kana (わかる), which is how the
     * books' words count it there.
     */
    private fun readsOf(word: WordEntity, kana: Boolean, read: Map<String, ReadWord>, spellings: SpellingVariants): Int {
        val asWritten = (read[word.expression]?.reads ?: 0) + spellings.of(word.expression).sumOf { read[it]?.reads ?: 0 }
        if (!kana || word.reading.isEmpty() || word.reading == word.expression) return asWritten
        return asWritten + (read[word.reading]?.reads ?: 0)
    }

    /** Whether the book wrote [word] without kanji where it was last looked up. */
    private fun lookedUpInKana(word: WordEntity): Boolean {
        val sentence = word.lastSentence
        if (word.lastSurfaceStart < 0 || word.lastSurfaceEnd > sentence.length || word.lastSurfaceStart >= word.lastSurfaceEnd) return false
        val surface = sentence.substring(word.lastSurfaceStart, word.lastSurfaceEnd)
        return surface.isNotBlank() && surface.none { JapaneseText.isKanji(it.code) }
    }

    private fun wordsOf(contentHash: String, signature: String): BookWords? {
        cache[contentHash]?.let { (cached, words) ->
            if (cached == signature) {
                if (words == null) return null
                words.get()?.let { return it }
            }
        }
        return bookWords(contentHash).also { cache[contentHash] = signature to it?.let(::SoftReference) }
    }
}

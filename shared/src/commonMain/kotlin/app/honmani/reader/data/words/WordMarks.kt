package app.honmani.reader.data.words

import app.honmani.reader.data.difficulty.Segmenter
import app.honmani.reader.data.difficulty.Token

/** Which words the reader marks (reader setting, `assets/honmani/word-marks.js`). */
enum class WordMarksMode(val storage: String) {
    OFF("off"),

    /** Words looked up and not known yet. */
    LEARNING("learning"),

    /** Those, and words new to the reader ([WordMark.Kind.NEW]). */
    NEW("new"),
    ;

    companion object {
        val DEFAULT = LEARNING

        fun fromStorage(value: String?): WordMarksMode = entries.firstOrNull { it.storage == value } ?: DEFAULT
    }
}

/** A word to mark in a paragraph: [start] and [length] in its text. */
data class WordMark(val start: Int, val length: Int, val kind: Kind) {
    enum class Kind {
        /** Looked up and not known yet (`WordProgress`). */
        LEARNING,

        /** Never met in reading and not known otherwise ([WordKnowledge.isNew]). */
        NEW,

        /** A word the reader knows ([WordKnowledge.isKnown]): the reader hides its furigana. */
        KNOWN,

        /** A sentence with exactly one word the reader does not know yet ("i+1"): tinted whole. */
        SENTENCE,

        /** A word whose review card is due today: its own tint, instead of the [LEARNING] one. */
        DUE,

        /** A [LEARNING] word that is nearly known ([WordKnowledge.isFamiliar]) or among the very commonest: a fainter tint, so marks fade as words are learned. */
        FAMILIAR,
    }
}

/**
 * The words to mark in the reader, split as books are graded ([Segmenter]). A new word is one the
 * reader has never met and has not marked as known, not one the vocabulary estimate guesses they
 * don't know: a mark is a claim about one word, which a guess about frequency bands can't make. A
 * new reader's first pages are mostly marked; the particles and other common words lose their marks within a few pages.
 */
object WordMarks {
    fun of(
        text: String,
        segmenter: Segmenter,
        knowledge: WordKnowledge,
        mode: WordMarksMode,
        /** Also mark the words the reader knows ([WordMark.Kind.KNOWN]), whatever [mode]. */
        knownWords: Boolean = false,
        /** Also mark the sentences with exactly one unknown word ([WordMark.Kind.SENTENCE]). */
        sentences: Boolean = false,
        /** Dictionary forms of the words whose review cards are due today; they get a [WordMark.Kind.DUE] mark. */
        due: Set<String> = emptySet(),
        /** The characters that end a sentence for [sentences]. */
        sentenceEnds: String = Sentences.DEFAULT_ENDS,
        /** Of the words being learned only these get a mark, in any spelling; null: all of them. */
        picked: Set<String>? = null,
    ): List<WordMark> {
        val tint = mode != WordMarksMode.OFF
        if (!tint && !knownWords && !sentences && due.isEmpty()) return emptyList()
        val marks = ArrayList<WordMark>()
        val tokens = ArrayList<Token>()
        segmenter.segment(text) { tokens += it }
        val tokenEnds = tokens.mapTo(HashSet()) { it.start + it.length }
        // Where a word written as it was looked up ends ([WordKnowledge.learningForms]).
        var formEnd = 0
        for (token in tokens) {
            if (token.start < formEnd) continue
            // Only a form that ends where a word of the book ends: た looked up inside だった
            // marks no た at the start of ただ.
            val form = if (tint || due.isNotEmpty()) {
                knowledge.learningFormAt(text, token.start) { token.start + it.length in tokenEnds }
            } else {
                null
            }
            if (form != null) {
                // A due word gets its own tint instead of the Learning one.
                val keys = knowledge.expressionsOfForm(form)
                val formDue = if (keys.isNotEmpty()) {
                    keys.any { isDue(it, due, knowledge) }
                } else {
                    isDue(token.key, due, knowledge) || isDue(form, due, knowledge)
                }
                if (formDue) {
                    marks += WordMark(token.start, form.length, WordMark.Kind.DUE)
                } else if (tint && keys.ifEmpty { setOf(token.key, form) }.any { isPicked(it, picked, knowledge) }) {
                    val familiar = keys.ifEmpty { setOf(token.key) }.all(knowledge::isFamiliar) || (token.rank in 0..GRAMMAR_RANK_LIMIT && form.length == token.length)
                    marks += WordMark(token.start, form.length, if (familiar) WordMark.Kind.FAMILIAR else WordMark.Kind.LEARNING)
                }
                formEnd = token.start + form.length
                continue
            }
            // Names and other text no dictionary knows stay unmarked.
            if (token.rank == Token.UNKNOWN) continue
            // Ignored words (names, wrong splits) get no mark at all.
            if (knowledge.isIgnored(token.key)) continue
            val kind = when {
                isDue(token.key, due, knowledge) -> WordMark.Kind.DUE
                tint && knowledge.isLearning(token.key) && isPicked(token.key, picked, knowledge) ->
                    // The commonest words (私, 人) stand on every page: a full tint would cover it.
                    if (knowledge.isFamiliar(token.key) || token.rank <= GRAMMAR_RANK_LIMIT) WordMark.Kind.FAMILIAR else WordMark.Kind.LEARNING
                tint && mode == WordMarksMode.NEW && knowledge.isNew(token.key) -> WordMark.Kind.NEW
                else -> null
            }
            if (kind != null) marks += WordMark(token.start, token.length, kind)
            if (knownWords && knowledge.isKnown(token.key)) marks += WordMark(token.start, token.length, WordMark.Kind.KNOWN)
        }
        if (sentences) marks += oneUnknownSentences(text, tokens, knowledge, sentenceEnds)
        return marks
    }

    private fun isPicked(key: String, picked: Set<String>?, knowledge: WordKnowledge): Boolean =
        picked == null || key in picked || knowledge.variants.of(key).any { it in picked }

    private fun isDue(key: String, due: Set<String>, knowledge: WordKnowledge): Boolean =
        due.isNotEmpty() && (key in due || knowledge.variants.of(key).any { it in due })

    /** Words this common (a rank up to here: は, です, ない) are grammar, not vocabulary. */
    private const val GRAMMAR_RANK_LIMIT = 100

    /** A longer "sentence" has no punctuation to speak of; the reader's tap window cuts it at this too. */
    private const val MAX_SENTENCE = 400

    /**
     * The sentences of [text] that hold exactly one word the reader does not know: a new one
     * ([WordKnowledge.isNew]) or one being learned (a form looked up counts as
     * written). Grammar words and text no dictionary knows (names) are not counted.
     */
    private fun oneUnknownSentences(text: String, tokens: List<Token>, knowledge: WordKnowledge, sentenceEnds: String): List<WordMark> {
        val ends = tokens.mapTo(HashSet()) { it.start + it.length }
        val unknown = ArrayList<Int>()
        var formEnd = 0
        for (token in tokens) {
            if (token.start < formEnd) continue
            val form = knowledge.learningFormAt(text, token.start) { token.start + it.length in ends }
            if (form != null) {
                unknown += token.start
                formEnd = token.start + form.length
            } else if (token.rank != Token.UNKNOWN && token.rank > GRAMMAR_RANK_LIMIT && !knowledge.isIgnored(token.key) &&
                (knowledge.isLearning(token.key) || knowledge.isNew(token.key))
            ) {
                unknown += token.start
            }
        }
        val found = ArrayList<WordMark>()
        var next = 0
        for (sentence in Sentences.of(text, sentenceEnds)) {
            while (next < unknown.size && unknown[next] < sentence.first) next++
            var count = 0
            while (next + count < unknown.size && unknown[next + count] < sentence.last + 1) count++
            if (count == 1 && sentence.last + 1 - sentence.first <= MAX_SENTENCE) {
                found += WordMark(sentence.first, sentence.last + 1 - sentence.first, WordMark.Kind.SENTENCE)
            }
            next += count
        }
        return found
    }
}

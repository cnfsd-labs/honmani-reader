package app.honmani.reader.lookup

import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.TermEntity
import kotlinx.serialization.json.JsonArray

/** Senses of one entry from one dictionary. */
class DictionarySection(
    val dictionaryTitle: String,
    /** Plain meanings, for cards and the word list. */
    senses: List<Sense> = emptyList(),
    /** The full definitions as drawn in the panel (examples, notes, references). */
    lines: List<GlossLine> = emptyList(),
    computeSenses: (() -> List<Sense>)? = null,
    computeLines: (() -> List<GlossLine>)? = null,
) {
    val senses: List<Sense> by lazy(LazyThreadSafetyMode.PUBLICATION) { computeSenses?.invoke() ?: senses }
    val lines: List<GlossLine> by lazy(LazyThreadSafetyMode.PUBLICATION) { computeLines?.invoke() ?: lines }

    fun copy(
        dictionaryTitle: String = this.dictionaryTitle,
        senses: List<Sense> = this.senses,
        lines: List<GlossLine> = this.lines,
    ): DictionarySection = DictionarySection(dictionaryTitle, senses, lines)

    override fun equals(other: Any?): Boolean =
        this === other || (other is DictionarySection && dictionaryTitle == other.dictionaryTitle && senses == other.senses && lines == other.lines)

    override fun hashCode(): Int {
        var result = dictionaryTitle.hashCode()
        result = 31 * result + senses.hashCode()
        result = 31 * result + lines.hashCode()
        return result
    }

    override fun toString(): String =
        "DictionarySection(dictionaryTitle=$dictionaryTitle, senses=$senses, lines=$lines)"
}

/**
 * Entries for the same word (written form and reading) from all dictionaries, in rank order.
 */
data class LookupGroup(
    val expression: String,
    val reading: String,
    /** The tapped text this word covers, as written in the book. */
    val source: String,
    /** Grammar undone from the word to [source], from the word outwards. */
    val inflections: List<Inflection>,
    val sections: List<DictionarySection>,
    /** How common the word is, per frequency dictionary. */
    val frequencies: List<Frequency> = emptyList(),
    /** Pitch accent downsteps of [reading] in morae (0: none); empty if unknown. */
    val pitches: List<Int> = emptyList(),
    /** Further readings of the word with the same meanings, or of a kana word its kanji spelling (する: 為る), merged into this entry. */
    val otherReadings: List<String> = emptyList(),
    /**
     * Usually written in kana: a dictionary tags it `uk` (JMdict) or a frequency list ranks its
     * kana form (Jiten's ㋕). Its uses in kana then count as its own ("N× in this book").
     */
    val usuallyKana: Boolean = false,
    /** Its word classes from all dictionaries ([WordClass] flags; 0 if none given). */
    val wordClasses: Int = 0,
    /** What the word does in the sentence it was tapped in; only of the best word. */
    val note: SentenceNote? = null,
) {
    /** Only a dictionary of names has it. */
    val isName: Boolean get() = sections.isNotEmpty() && sections.all { DictionaryCatalog.isNames(it.dictionaryTitle) }
}

object LookupGroups {
    /**
     * Groups [result] by word, keeping the rank order of each word's best entry; each word's
     * dictionaries are in their order on the Dictionaries screen. An entry
     * without a reading (half the kanji words of the Japanese Wiktionary) joins the best ranked
     * entry with the same written form and a reading, from any dictionary.
     */
    fun from(result: LookupResult, maxGroups: Int = 30): List<LookupGroup> {
        val readings = HashMap<String, String>()
        result.entries.forEach { entry ->
            ownReading(entry.term).takeIf { it.isNotEmpty() }?.let { readings.putIfAbsent(entry.term.expression, it) }
        }
        fun readingOf(term: TermEntity): String {
            val own = ownReading(term)
            val best = readings[term.expression].orEmpty()
            // The Japanese Wiktionary files 栗 under リチ, too, with a definition that begins （くり）.
            return if (own.isEmpty() || own != best && saysReading(term, best)) best else own
        }
        val groups = result.entries
            .groupBy { it.term.expression to readingOf(it.term) }
            .entries
            .take(maxGroups)
            .map { (word, entries) ->
                val (expression, reading) = word
                val best = entries.first()
                // Stored under the word itself where its dictionary gives no reading.
                val meta = result.metaOf(expression, reading.ifEmpty { best.term.reading })
                LookupGroup(
                    expression = expression,
                    reading = reading,
                    source = best.source,
                    inflections = best.inflections,
                    // In the order of the Dictionaries screen, so a dictionary moved to the top
                    // (Japanese definitions, say) is read first.
                    sections = entries
                        .groupBy { it.dictionary.id }
                        .values
                        .sortedWith(compareBy({ it.first().dictionary.priority }, { it.first().dictionary.title }))
                        .map { fromDictionary ->
                            // Parse each dictionary's JSON definitions lazily: only the first
                            // dictionary of the top result shows structured lines on open, and
                            // folded results only show one plain meaning from their first dictionary.
                            val terms = fromDictionary.map { it.term }
                            val parsed = lazy(LazyThreadSafetyMode.PUBLICATION) { shown(terms) }
                            DictionarySection(
                                dictionaryTitle = fromDictionary.first().dictionary.title,
                                computeSenses = { parsed.value.flatMap { GlossaryFormatter.format(it.second) } },
                                computeLines = { linesOf(parsed.value) },
                            )
                        },
                    frequencies = meta.frequencies,
                    // An accent stands over kana.
                    pitches = if (reading.isEmpty()) emptyList() else meta.pitches,
                    usuallyKana = entries.any { it.term.isUsuallyKana() } ||
                        meta.frequencies.any { it.display.trimEnd().endsWith(KANA_RANK_MARK) },
                    wordClasses = entries.fold(0) { classes, entry -> classes or WordClass.fromRules(entry.term.rules) },
                )
            }
        val merged = mergeReadings(groups).mapIndexed { index, group ->
            if (index == 0) group.copy(note = result.note, sections = if (result.beforeNa) group.sections.map(::adjectiveFirst) else group.sections) else group
        }
        // Materialize what the panel draws on its first frame off the main thread: the top entry's
        // first dictionary (lines + senses) and the one-line folded meanings of the next few entries.
        merged.firstOrNull()?.sections?.firstOrNull()?.let {
            it.senses
            it.lines
        }
        for (i in 1 until minOf(merged.size, PREWARM_FOLDED_GROUPS + 1)) {
            merged[i].sections.firstOrNull()?.senses
        }
        return merged
    }

    /** [section] with the meanings of the word as a な-adjective before the others, if it has any that are not first already. */
    private fun adjectiveFirst(section: DictionarySection): DictionarySection {
        val lines = section.lines
        val outer = lines.filter { it.marker != null }.minOfOrNull { it.depth } ?: return section
        fun tags(line: GlossLine) = line.items.filterIsInstance<GlossItem.Tag>().map { it.text }
        fun isLabel(line: GlossLine) = line.marker == null && line.items.isNotEmpty() && line.items.all { it is GlossItem.Tag }
        // Jitendex writes the word class on a line above its meanings, JMdict beside each.
        val labelled = lines.any(::isLabel)
        val starts = lines.indices.filter { i -> if (labelled) isLabel(lines[i]) else lines[i].marker != null && lines[i].depth == outer && tags(lines[i]).isNotEmpty() }
        if (starts.size < 2) return section
        val blocks = starts.mapIndexed { n, start -> start until (starts.getOrNull(n + 1) ?: lines.size) }
        val meant = blocks.indexOfFirst { block -> tags(lines[block.first]).any { it in NA_ADJECTIVE } }
        if (meant <= 0) return section
        val order = listOf(meant) + (blocks.indices - meant)
        // The plain meanings follow, where there is one for each numbered line.
        val senses = section.senses
        fun numbered(range: IntRange) = range.count { lines[it].marker != null && lines[it].depth == outer }
        val before = numbered(0 until starts.first())
        val counts = blocks.map(::numbered)
        val sorted = if (before + counts.sum() != senses.size) {
            senses
        } else {
            val from = counts.runningFold(before, Int::plus)
            senses.take(before) + order.flatMap { senses.subList(from[it], from[it] + counts[it]) }
        }
        return section.copy(senses = sorted, lines = lines.take(starts.first()) + order.flatMap { lines.slice(blocks[it]) })
    }

    private val NA_ADJECTIVE = setOf("na-adj", "adj-na", "adjectival noun", "形容動詞")

    /** Whether the text writes the word with a kanji the dictionary's spelling does not have. */
    fun otherKanji(group: LookupGroup): Boolean = JapaneseText.kanjiIn(group.source).any { it !in group.expression }

    /** The reading [term] gives; none if a dictionary only repeats the kanji there (Wiktionary: 正面衝突 "read" 正面衝突). */
    private fun ownReading(term: TermEntity): String =
        term.reading.takeUnless { it == term.expression && JapaneseText.kanjiIn(it).isNotEmpty() }.orEmpty()

    /** Whether the definition of [term] itself begins with [reading] in brackets. */
    private fun saysReading(term: TermEntity, reading: String): Boolean =
        GlossaryFormatter.format(GlossaryFormatter.definitions(term.glossary.json)).firstOrNull()?.glosses?.firstOrNull()?.trimStart()?.startsWith("（$reading）") == true

    /**
     * One entry for readings with the same meanings: a later group of the same written form
     * joins an earlier one when every dictionary that lists it gives the same senses for both
     * (JMdict splits 盗人 into ぬすびと, ぬすっと and ぬすと with one set of meanings). Labels
     * that differ (one reading "dated") are not compared; the earlier group's are kept. A kana word's
     * kanji spelling joins it the same way (する and 為る); two kanji spellings stay two words.
     */
    fun mergeReadings(groups: List<LookupGroup>): List<LookupGroup> {
        val merged = mutableListOf<LookupGroup>()
        for (group in groups) {
            val spelling = merged.indexOfFirst { isKanaOf(it, group) && sameMeanings(it, group) }
            if (spelling >= 0) {
                merged[spelling] = merged[spelling].let { it.copy(otherReadings = it.otherReadings + group.expression) }
                continue
            }
            val into = merged.indexOfFirst { it.expression == group.expression && group.reading.isNotEmpty() && it.reading.isNotEmpty() && sameMeanings(it, group) }
            if (into < 0) {
                merged += group
            } else {
                val target = merged[into]
                merged[into] = target.copy(otherReadings = target.otherReadings + group.reading)
            }
        }
        return merged
    }

    /** [group] is written in kana and [other] is the same word in kanji. */
    private fun isKanaOf(group: LookupGroup, other: LookupGroup): Boolean =
        group.expression.all(Furigana::isKana) && other.reading == group.expression && other.expression != group.expression

    /** Every section of [other] is also in [group], with the same senses. */
    private fun sameMeanings(group: LookupGroup, other: LookupGroup): Boolean =
        other.sections.isNotEmpty() && other.sections.all { section ->
            val match = group.sections.firstOrNull { it.dictionaryTitle == section.dictionaryTitle }
            match != null && match.senses.isNotEmpty() && match.senses == section.senses
        }

    /** The [terms] that are shown, with their definitions. */
    private fun shown(terms: List<TermEntity>): List<Pair<TermEntity, JsonArray>> =
        terms.filterNot { it.isFormsList() }.map { it to GlossaryFormatter.definitions(it.glossary.json) }

    fun lines(terms: List<TermEntity>): List<GlossLine> = linesOf(shown(terms))

    /**
     * The definitions of [shown] (one dictionary's entries for a word) as lines. Entries split
     * into one sense each (as JMdict does) are numbered; a dictionary that keeps word classes
     * in its definition tags (JMdict) shows them as tags.
     */
    private fun linesOf(shown: List<Pair<TermEntity, JsonArray>>): List<GlossLine> {
        val perTerm = shown.map { (term, definitions) ->
            val lines = GlossLayout.lines(StructuredContent.parse(definitions))
            val tags = term.definitionTags.orEmpty().split(' ')
                .filter { it.isNotBlank() && it.toIntOrNull() == null }
            if (tags.isEmpty() || lines.any { line -> line.items.any { it is GlossItem.Tag } } || lines.isEmpty()) {
                lines
            } else {
                listOf(lines.first().copy(items = tags.map(GlossItem::Tag) + lines.first().items)) + lines.drop(1)
            }
        }.filter { it.isNotEmpty() }
        if (perTerm.size <= 1 || perTerm.any { lines -> lines.any { it.marker != null } }) return perTerm.flatten()
        return perTerm.flatMapIndexed { i, lines ->
            lines.mapIndexed { j, line ->
                line.copy(depth = line.depth + 1, marker = if (j == 0) "${i + 1}." else line.marker)
            }
        }
    }

    /**
     * The first [maxSenses] meanings of [lines] without their examples, for the panel's short
     * view. A meaning starts at a marked line ("①", "1.") of the outermost marked depth;
     * without markers the whole definition is one meaning.
     */
    fun brief(lines: List<GlossLine>, maxSenses: Int = BRIEF_SENSES): List<GlossLine> {
        val outer = lines.filter { it.marker != null }.minOfOrNull { it.depth }
        var senses = 0
        val kept = ArrayList<GlossLine>()
        for (line in lines) {
            if (outer != null && line.marker != null && line.depth == outer) senses++
            if (senses > maxSenses) {
                // The word class above the first meaning left out belongs to that one.
                while (kept.isNotEmpty() && kept.last().let { it.marker == null && it.items.all { item -> item is GlossItem.Tag } }) kept.removeAt(kept.lastIndex)
                break
            }
            if (line.style != GlossStyle.EXAMPLE && line.style != GlossStyle.TRANSLATION) kept += line
        }
        return kept
    }

    /** How many meanings of [lines] the short view ([brief]) leaves out. */
    fun leftOut(lines: List<GlossLine>, maxSenses: Int = BRIEF_SENSES): Int {
        val outer = lines.filter { it.marker != null }.minOfOrNull { it.depth } ?: return 0
        return (lines.count { it.marker != null && it.depth == outer } - maxSenses).coerceAtLeast(0)
    }

    const val BRIEF_SENSES = 3

    /** "Jitendex.org [2026-10-03]" → "Jitendex.org": the date in brackets is noise in the panel. */
    fun shortTitle(title: String): String {
        if (!title.endsWith("]")) return title
        val start = title.lastIndexOf(" [")
        return if (start > 0) title.substring(0, start) else title
    }

    /** Jiten's mark for a rank of the word written in kana ("615㋕"). */
    private const val KANA_RANK_MARK = '\u32D5'

    private fun TermEntity.isUsuallyKana(): Boolean =
        "${definitionTags.orEmpty()} ${termTags.orEmpty()}".split(' ').contains("uk")

    /** JMdict lists a word's spellings as an entry of its own ("forms"); the headword shows them. */
    private fun TermEntity.isFormsList(): Boolean = definitionTags?.split(' ')?.contains("forms") == true

    /**
     * The inflections worth showing: the 連用形 stem is only an intermediate step, so it is
     * listed only when nothing else is.
     */
    fun visibleInflections(inflections: List<Inflection>): List<Inflection> =
        inflections.filter { it != Inflection.STEM }.ifEmpty { inflections }

    /**
     * Whether [group] is a grammar word (の, です, ない): the word classes of its first meaning,
     * from the first dictionary that labels them, are particles, auxiliaries, the copula or
     * conjunctions, and none is a noun, verb, adjective or adverb. Jitendex writes the classes
     * out ("particle"), JMdict as codes ("prt"). Unlabelled words are not grammar words.
     * Nor is one kana found as a form of a word (い of 勧まない, as いる) a word met: it is what is left of one not found.
     */
    fun isGrammarWord(group: LookupGroup): Boolean {
        if (group.note in NOTHING_TO_LEARN) return true
        if (group.inflections.isNotEmpty() && group.source.length == 1 && group.source[0] in 'ぁ'..'ヿ') return true
        val tags = group.sections.firstNotNullOfOrNull { section ->
            section.lines.firstOrNull()?.items?.filterIsInstance<GlossItem.Tag>()?.map { it.text }?.ifEmpty { null }
        } ?: return false
        return tags.any { it in GRAMMAR_CLASSES } && tags.none { it !in GRAMMAR_CLASSES && isContentClass(it) }
    }

    /**
     * Whether [group] is only a letter left over from a word that wasn't found: 血 for the ち of のんちじゅう. One kana with
     * other kana on both sides that are no particles: too doubtful to become a flashcard by itself. [at]: where the match stands in [sentence].
     */
    fun isLeftover(group: LookupGroup, sentence: String, at: Int): Boolean {
        fun inWord(i: Int) = sentence.getOrNull(i)?.let { JapaneseText.isHiragana(it) && !ParticlePlace.isParticle(it) } == true
        return group.source.length == 1 && JapaneseText.isHiragana(group.source[0]) && inWord(at - 1) && inWord(at + 1)
    }

    private fun isContentClass(tag: String): Boolean =
        CONTENT_WORDS.any { tag.contains(it) } || CONTENT_CODE.matches(tag)

    /** ならない of 行かなければならない, and the kanji of a name. */
    private val NOTHING_TO_LEARN = setOf(SentenceNote.MUST, SentenceNote.MUST_NOT, SentenceNote.NAME, SentenceNote.PERSON)

    private val GRAMMAR_CLASSES = setOf(
        // Jitendex's short labels too: "aux-verb" (た) contains "verb", which would make it a content word.
        "particle", "prt", "auxiliary", "aux", "auxiliary verb", "aux-v", "aux-verb", "auxiliary adjective", "aux-adj",
        "copula", "cop", "conjunction", "conj", "助詞", "助動詞", "接続詞",
    )
    private val CONTENT_WORDS = listOf("noun", "verb", "adjective", "adverb", "pronoun", "interjection", "名詞", "動詞", "形容詞", "副詞")
    private val CONTENT_CODE = Regex("n|n-.*|pn|v.*|adj-.*|adv.*|int")
    private const val PREWARM_FOLDED_GROUPS = 6
}

package app.honmani.reader.lookup

import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.DictionaryDao
import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.GlossIndex
import app.honmani.reader.data.dictionary.GlossaryPacker
import app.honmani.reader.data.dictionary.KanjiDao
import app.honmani.reader.data.dictionary.MAX_LOOKUP_TEXTS
import app.honmani.reader.data.dictionary.PREFIX_END
import app.honmani.reader.data.dictionary.TermDao
import app.honmani.reader.data.dictionary.TermEntity
import app.honmani.reader.data.dictionary.TermKey
import app.honmani.reader.data.dictionary.TermMetaDao
import app.honmani.reader.data.dictionary.TermMetaEntity
import app.honmani.reader.data.dictionary.TermRuleKey
import app.honmani.reader.data.difficulty.LexiconLoader
import app.honmani.reader.data.difficulty.Segmenter
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ln

/** A dictionary entry that matches the start of the looked-up text. */
data class LookupEntry(
    val term: TermEntity,
    val dictionary: DictionaryEntity,
    /** The part of the looked-up text this entry covers, as written there. */
    val source: String,
    /** Grammar undone to get from [source] to the entry, from the entry outwards. */
    val inflections: List<Inflection>,
    /** True if [source] matched the entry's written form, false if only its reading. */
    val matchedExpression: Boolean,
    /** True if the book's furigana over [source] gives this entry's reading. */
    val matchesFurigana: Boolean = false,
    /** True if [source] has kana where the dictionary has kanji (日よう日). */
    val mixedSpelling: Boolean = false,
)

/** How common a word is according to one frequency dictionary. */
data class Frequency(
    val dictionaryTitle: String,
    /** As the dictionary shows it ("395", "1㋕"). */
    val display: String,
    /** Lower is more common; null if the dictionary counts occurrences or gives only text. */
    val rank: Double?,
) {
    /** What the badge shows: "#395" for a rank, the dictionary's own text for a count ("4242㋕"). */
    val badge: String get() = if (rank != null) "#$plainDisplay" else plainDisplay

    /** [display] without Jiten's mark for a word written in kana, which reads like a misprint. */
    val plainDisplay: String get() = display.trimEnd('㋕', ' ')

    /** What [rank] means for a learner; null without one. */
    val commonness: Commonness? get() = when {
        rank == null -> null
        rank <= 5_000 -> Commonness.COMMON
        rank <= 15_000 -> Commonness.LESS_COMMON
        else -> Commonness.RARE
    }

    /** "Jiten #395", as on cards; "Corpus 4242" for a count. */
    val label: String get() = "$dictionaryTitle $badge"
}

enum class Commonness { COMMON, LESS_COMMON, RARE }

/** Frequency and pitch accent of one word (written form and reading). */
data class WordMeta(
    /** One per frequency dictionary, in dictionary order. */
    val frequencies: List<Frequency> = emptyList(),
    /** Downstep positions in morae (0: no downstep), from the first pitch dictionary that has them. */
    val pitches: List<Int> = emptyList(),
    /**
     * The best rank of the word written in kana, from lists that mark those (Jiten's "37㋕"), and
     * of the word as the dictionary writes it; null if no list says.
     */
    val kanaRank: Double? = null,
    val writtenRank: Double? = null,
) {
    /** The best rank among the frequency dictionaries, for ordering; null if none ranks the word. */
    val rank: Double? get() = frequencies.mapNotNull { it.rank }.minOrNull()

    companion object {
        val NONE = WordMeta()
    }
}

data class LookupResult(
    /** Best first. */
    val entries: List<LookupEntry>,
    /** False if no dictionary is installed and enabled, so nothing could match. */
    val dictionariesAvailable: Boolean = true,
    /** Frequency and pitch of the entries' words, by [metaKey]. */
    val meta: Map<String, WordMeta> = emptyMap(),
    /** True if a search in English could find more once the gloss index is built ([GlossIndex]). */
    val englishPending: Boolean = false,
    /** What the best entry does in the sentence it was tapped in ([SentenceContext]). */
    val note: SentenceNote? = null,
    /** The best entry stands before な (恰好な宿): its meaning as an adjective is meant. */
    val beforeNa: Boolean = false,
) {
    fun metaOf(expression: String, reading: String): WordMeta = meta[metaKey(expression, reading)] ?: WordMeta.NONE

    /** Length of the longest match, for highlighting it in the book; 0 if nothing matched. */
    val matchedLength: Int get() = entries.firstOrNull()?.source?.length ?: 0
}

/** Written form, reading and dictionary title. */
private typealias Word = Triple<String, String, String>

/** Key of a word's frequency and pitch in [LookupResult.meta]. */
fun metaKey(expression: String, reading: String): String = "$expression\u0000$reading"

/**
 * Finds dictionary entries for the text after a tap, Yomitan-style: every prefix of the text is
 * deinflected, candidates are looked up by written form and reading, entries whose word class
 * does not fit the deinflection are dropped, and the rest are ranked, longest match first.
 * Furigana in the book, if any, ranks the entries with that reading first, above longer matches
 * it contradicts.
 */
class DictionaryLookup(
    private val dictionaryDao: DictionaryDao,
    private val termDao: TermDao,
    private val termMetaDao: TermMetaDao? = null,
    private val kanjiDao: KanjiDao? = null,
    private val glossIndex: GlossIndex? = null,
    /** Where the words of a text end ([app.honmani.reader.data.words.WordMarker.wordEnds]); empty: not known now. */
    private val wordEnds: suspend (String) -> List<Int> = { emptyList() },
) {
    private val mixedSpelling = MixedSpelling(termDao)

    private data class Candidate(
        val source: String,
        val deinflection: Deinflection,
        /** Found only by leaving out a kana that is written ([candidates], 困まる as 困る). */
        val altered: Boolean = false,
    )

    private data class MatchedKey(
        val term: TermRuleKey,
        val dictionary: DictionaryEntity,
        val source: String,
        val inflections: List<Inflection>,
        val matchedExpression: Boolean,
        val matchesFurigana: Boolean,
        val altered: Boolean,
    )

    private data class DictStamp(val id: Long, val priority: Int, val importedAt: Long, val termCount: Int, val metaCount: Int)
    private data class CacheKey(val text: String, val ruby: List<RubySpan>, val maxLength: Int, val dicts: List<DictStamp>, val split: List<Int>)

    private val lookupCache = object : LinkedHashMap<CacheKey, LookupResult>(LOOKUP_CACHE_SIZE, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, LookupResult>): Boolean = size > LOOKUP_CACHE_SIZE
    }

    /**
     * Presets of the dictionaries seen, by id and import time (an id can come back after a
     * delete); an empty array for a dictionary without one.
     */
    private val presets = HashMap<Pair<Long, Long>, ByteArray>()

    private val wordClassesNamed = ConcurrentHashMap<Pair<Long, Long>, Boolean>()

    /** Whether the dictionary gives its verbs and adjectives word classes (not names, not plain glossaries). */
    private suspend fun namesWordClasses(dictionary: DictionaryEntity): Boolean {
        val key = dictionary.id to dictionary.importedAt
        return wordClassesNamed[key] ?: termDao.namesWordClasses(dictionary.id).also { wordClassesNamed[key] = it }
    }

    private suspend fun presetOf(dictionary: DictionaryEntity): ByteArray? {
        val key = dictionary.id to dictionary.importedAt
        val preset = synchronized(presets) { presets[key] }
            ?: (termDao.glossaryPreset(dictionary.id) ?: ByteArray(0)).also { synchronized(presets) { presets[key] = it } }
        return preset.takeIf { it.isNotEmpty() }
    }

    /** [term] with its glossary unpacked, so [Glossary.json] reads it. */
    private suspend fun unpacked(term: TermEntity, dictionary: DictionaryEntity): TermEntity =
        if (term.glossary.isPacked) {
            term.copy(glossary = GlossaryPacker.unpacked(term.glossary, presetOf(dictionary)))
        } else {
            term
        }

    /**
     * The entries of the enabled word dictionaries whose written form or reading is one of
     * [texts], as they stand (no deinflection, glossaries still packed; see [unpack]). One batch
     * of queries per [MAX_LOOKUP_TEXTS] texts, for seeding many words at once.
     */
    suspend fun entriesFor(texts: Collection<String>): List<LookupEntry> {
        val dictionaries = dictionaryDao.enabledReady().associateBy { it.id }
        return texts.distinct().chunked(MAX_LOOKUP_TEXTS)
            .flatMap { termDao.findByExpressionOrReading(it) }
            .distinctBy { it.id }
            .mapNotNull { term ->
                val dictionary = dictionaries[term.dictionaryId] ?: return@mapNotNull null
                LookupEntry(term, dictionary, term.expression, emptyList(), matchedExpression = true)
            }
    }

    /** [entry] with its glossary unpacked, so [Glossary.json] reads it. */
    suspend fun unpack(entry: LookupEntry): LookupEntry = entry.copy(term = unpacked(entry.term, entry.dictionary))

    /**
     * Preloads per-dictionary caches (glossary presets, word-class flags) and touches the term and
     * meta indexes so the first tap in a book does not pay cold SQLite setup costs.
     */
    suspend fun warmUp() {
        val enabled = dictionaryDao.enabledReady()
        val wordDicts = enabled.filter { it.termCount > 0 }
        if (wordDicts.isEmpty()) return
        termDao.probeOne()
        if (enabled.any { it.metaCount > 0 }) termMetaDao?.probeOne()
        for (dict in wordDicts) {
            presetOf(dict)
            namesWordClasses(dict)
        }
    }

    suspend fun lookup(
        text: String,
        ruby: List<RubySpan> = emptyList(),
        maxLength: Int = MAX_SOURCE_LENGTH,
    ): LookupResult {
        val enabledList = dictionaryDao.enabledReady()
        val dictionaries = enabledList.associateBy { it.id }
        // Frequency, pitch and kanji dictionaries alone can't find words.
        if (dictionaries.values.none { it.termCount > 0 }) {
            return LookupResult(emptyList(), dictionariesAvailable = false)
        }
        // Where the words of the text end, as the splitter of the word marks sees it; empty while it isn't loaded.
        val split = wordEnds(text)
        val cacheKey = CacheKey(
            text = text,
            split = split,
            ruby = ruby,
            maxLength = maxLength,
            dicts = enabledList.map { DictStamp(it.id, it.priority, it.importedAt, it.termCount, it.metaCount) },
        )
        synchronized(lookupCache) { lookupCache[cacheKey] }?.let { return it }

        val readingPrefixes = HashMap<String, String?>()
        fun readingPrefix(source: String) =
            readingPrefixes.getOrPut(source) { Furigana.readingPrefix(source, ruby) }

        // The word classes the first dictionary that names any gives a word (expression and reading).
        val firstClasses = HashMap<Pair<String, String>, Pair<DictionaryEntity, Int>>()

        suspend fun matchRuleKeyTerms(
            terms: List<TermRuleKey>,
            candidatesByText: Map<String, List<Candidate>>,
            base: String,
        ): List<MatchedKey> {
            // An entry without word classes borrows those another installed dictionary gives
            // the same word (expression and reading); with none it matches uninflected text only.
            // Not one in kana from a dictionary that names word classes: JMdict's なる without any
            // is the old copula, not the verb another dictionary lists as なる.
            val classesByWord = HashMap<Pair<String, String>, Int>()
            for (term in terms) {
                val classes = WordClass.fromRules(term.rules)
                if (classes == 0) continue
                val word = term.expression to term.reading
                classesByWord.merge(word, classes, Int::or)
                val dictionary = dictionaries[term.dictionaryId] ?: continue
                val (first, firstGiven) = firstClasses[word] ?: (dictionary to 0)
                val byOrder = dictionaryOrder.compare(dictionary, first)
                if (byOrder < 0) firstClasses[word] = dictionary to classes
                if (byOrder == 0) firstClasses[word] = first to (firstGiven or classes)
            }
            return terms.mapNotNull { term ->
                val dictionary = dictionaries[term.dictionaryId] ?: return@mapNotNull null
                val termClasses = WordClass.fromRules(term.rules)
                    .takeIf { it != 0 }
                    ?: classesByWord[term.expression to term.reading]?.takeUnless {
                        term.expression.all(JapaneseText::isKana) && namesWordClasses(dictionary)
                    }
                    // ました and でした when tapped themselves, not 増した or 弟子.
                    ?: when (term.expression) {
                        in POLITE_AUXILIARIES -> WordClass.V5
                        in ADJECTIVAL -> WordClass.ADJ_I
                        else -> 0
                    }
                val matches = (candidatesByText[term.expression].orEmpty().map { it to true }) +
                    (candidatesByText[term.reading].orEmpty().map { it to false })
                matches
                    .filter { (candidate, _) -> candidate.deinflection.fits(termClasses) }
                    .maxWithOrNull(
                        compareBy<Pair<Candidate, Boolean>> { !cutsNextWord(it.first.source, base) }.then(matchOrder),
                    )
                    ?.let { (candidate, matchedExpression) ->
                        MatchedKey(
                            term = term,
                            dictionary = dictionary,
                            source = candidate.source,
                            inflections = candidate.deinflection.inflections,
                            matchedExpression = matchedExpression,
                            matchesFurigana = readingPrefix(candidate.source)?.let { prefix ->
                                Furigana.agrees(prefix, term.reading.ifEmpty { term.expression })
                            } ?: false,
                            altered = candidate.altered,
                        )
                    }
            }
        }

        // Matches light rows (without glossary blobs) across all candidate groups in one batch;
        // strings containing kanji cannot match a phonetic reading, so they skip the reading index.
        suspend fun matchAllKeys(groups: List<Pair<List<Candidate>, String>>): List<List<MatchedKey>> {
            val byText = groups.map { (candidates, _) -> candidates.groupBy { it.deinflection.text } }
            val texts = if (byText.size == 1) byText[0].keys else byText.flatMapTo(LinkedHashSet<String>()) { it.keys }
            if (texts.isEmpty()) return groups.map { emptyList() }
            val allTerms = texts.chunked(MAX_LOOKUP_TEXTS).flatMap { chunk ->
                val readingChunk = chunk.filter { text -> text.codePoints().noneMatch(JapaneseText::isKanji) }
                if (readingChunk.isEmpty()) {
                    termDao.ruleKeysByExpression(chunk)
                } else {
                    termDao.ruleKeysByExpressionAndReading(chunk, readingChunk)
                }
            }.filter { it.dictionaryId in dictionaries }.distinctBy { it.id }
            return groups.indices.map { group ->
                val candidatesByText = byText[group]
                val terms = if (groups.size == 1) {
                    allTerms
                } else {
                    allTerms.filter { it.expression in candidatesByText || it.reading in candidatesByText }
                }
                matchRuleKeyTerms(terms, candidatesByText, groups[group].second)
            }
        }

        // Primary lookup loads full TermEntity rows in a single SQLite round trip (skipping the
        // reading index for kanji candidates), avoiding a second findByIds table lookup.
        val altered = HashSet<Long>()
        suspend fun match(candidates: List<Candidate>, base: String = text): List<LookupEntry> {
            val candidatesByText = candidates.groupBy { it.deinflection.text }
            val texts = candidatesByText.keys
            if (texts.isEmpty()) return emptyList()
            val terms = texts.chunked(MAX_LOOKUP_TEXTS).flatMap { chunk ->
                val readingChunk = chunk.filter { text -> text.codePoints().noneMatch(JapaneseText::isKanji) }
                if (readingChunk.isEmpty()) {
                    termDao.findByExpression(chunk)
                } else {
                    termDao.findByExpressionAndReading(chunk, readingChunk)
                }
            }.filter { it.dictionaryId in dictionaries }.distinctBy { it.id }
            val byId = terms.associateBy { it.id }
            return matchRuleKeyTerms(terms.map(::ruleKey), candidatesByText, base).map { key ->
                if (key.altered) altered += key.term.id
                LookupEntry(
                    term = byId.getValue(key.term.id),
                    dictionary = key.dictionary,
                    source = key.source,
                    inflections = key.inflections,
                    matchedExpression = key.matchedExpression,
                    matchesFurigana = key.matchesFurigana,
                )
            }
        }

        // Only the entries that matched are unpacked.
        suspend fun resolved(matched: List<LookupEntry>) =
            followPointers(matched.map { it.copy(term = unpacked(it.term, it.dictionary)) }) { source, reading ->
                readingPrefix(source)?.let { Furigana.agrees(it, reading) } ?: false
            }

        var matched = match(candidates(text, maxLength))
        // Older books write more okurigana than dictionaries do (驚ろいて, 困まる): if nothing
        // longer than the leading kanji matched, try again without the kana right after them.
        val kanjiEnd = leadingKanjiEnd(text)
        if (kanjiEnd > 0 && (matched.maxOfOrNull { it.source.length } ?: 0) <= kanjiEnd) {
            matched = (matched + match(candidates(text, maxLength, dropKanaAt = kanjiEnd))).distinctBy { it.term.id }
        }
        // 日よう日, きょ年: only where nothing spelled so was found.
        val kanjiRun = text.takeWhile { JapaneseText.isKanji(it.code) }.length
        val reach = if (kanjiRun > 0) kanjiRun else text.takeWhile(JapaneseText::isHiragana).length
        if (maxLength > reach && matched.none { it.source.length > reach && it.term.id !in altered }) {
            val readings = matched.filter { it.source.length == kanjiRun }.mapTo(LinkedHashSet()) { it.term.reading }
            val spelled = mixedSpelling.at(text, readings).filter { it.length <= maxLength }
            if (spelled.isNotEmpty()) {
                val lengths = spelled.associate { it.id to it.length }
                matched = matched + termDao.findByIds(lengths.keys.toList()).mapNotNull { term ->
                    val dictionary = dictionaries[term.dictionaryId] ?: return@mapNotNull null
                    val length = lengths.getValue(term.id)
                    // 日よう日《び》: furigana over the kanji that are left.
                    val over = ruby.filter { it.start < length }
                    if (over.any { it.end > length || it.reading !in term.reading }) return@mapNotNull null
                    LookupEntry(term, dictionary, text.take(length), emptyList(), matchedExpression = false, matchesFurigana = over.isNotEmpty(), mixedSpelling = true)
                }
            }
        }
        var (entries, pointers, notDerived) = resolved(matched)
        // Furigana that is no reading of the word as written names the word meant: 宅 read うち
        // is 家, 本気 read マジ is マジ. Then the furigana's word is looked up too, its longest
        // match only (not every word read like the first kana).
        val byFurigana = match(furiganaCandidates(text, ruby, entries))
        // Hiragana furigana over kanji names a word written in kanji: 宅 read うち is 家, not the
        // prefix うち written in kana, which would otherwise win as matched by its written form.
        // Katakana furigana names the katakana word itself (停車場 read ステーション).
        var kanaOnlyNamed = emptySet<Long>()
        if (byFurigana.isNotEmpty()) {
            val longest = byFurigana.maxOf { it.source.length }
            val (moreEntries, morePointers, moreNotDerived) = resolved(byFurigana.filter { it.source.length == longest })
            val first = ruby.first()
            val hiraganaOverKanji = first.reading.all(JapaneseText::isHiragana) &&
                text.substring(first.start, first.end).codePoints().anyMatch(JapaneseText::isKanji)
            if (hiraganaOverKanji) {
                kanaOnlyNamed = moreEntries
                    .filter { entry -> entry.term.expression.codePoints().noneMatch(JapaneseText::isKanji) }
                    .mapTo(HashSet()) { it.term.id }
            }
            entries = (entries + moreEntries.map { it.copy(matchesFurigana = true) }).distinctBy { it.term.id }
            pointers = pointers + morePointers
            notDerived = notDerived + moreNotDerived
        }
        val meta = meta(entries, dictionaries)
        // The words after each match in kana, to weigh where kana text splits (below).
        // Only kana words participate in cheapest(), so cap each suffix to its leading kana run
        // and stay on light rows (no glossary blobs loaded).
        val kanaEnds = entries.map { it.source }.filter { it.all(JapaneseText::isKana) }.map { it.length }.distinct()
        val nextWords = if (kanaEnds.size < 2 || meta.values.none { it.kanaRank != null }) {
            emptyMap()
        } else {
            val ends = kanaEnds.mapNotNull { end ->
                if (end >= text.length) return@mapNotNull null
                val rest = text.substring(end)
                val kanaLen = leadingKanaLength(rest)
                if (kanaLen == 0) null else Triple(end, rest, minOf(maxLength, kanaLen))
            }
            if (ends.isEmpty()) {
                emptyMap()
            } else {
                val found = matchAllKeys(ends.map { (_, rest, limit) -> candidates(rest, limit) to rest })
                ends.map { it.first }.zip(found).toMap()
            }
        }
        val nextMeta = metaOfWords(nextWords.values.flatten().map { it.term.expression to it.term.reading }.distinct(), dictionaries)
        // An entry the book's furigana contradicts ranks below every entry it agrees with, even a
        // shorter one: 誰が with だれ over 誰 is 誰 + が, not the archaic 誰が (たが). With no
        // entry agreeing, the longest match still comes first.
        val furiganaDecides = entries.any { it.matchesFurigana }
        fun contradicted(entry: LookupEntry) =
            furiganaDecides && !entry.matchesFurigana && readingPrefix(entry.source) != null
        fun metaOfWord(expression: String, reading: String) = metaKey(expression, reading).let { meta[it] ?: nextMeta[it] }
        // In kana a word is as likely as it is common in kana, and somewhat less the more grammar
        // has to be undone: いた is the past of いる, not 板 or 痛. Only with a list that says how
        // common words are in kana.
        val kanaRanks = meta.values.any { it.kanaRank != null }
        // The rank of いる in kana is that of the ichidan verb, not of another dictionary's いる (要る).
        fun ranksThisWord(expression: String, reading: String, rules: String): Boolean {
            val classes = WordClass.fromRules(rules)
            val first = firstClasses[expression to reading]?.second ?: return true
            return classes == 0 || classes and first != 0
        }
        val namesakes = namesakes(entries) { metaOfWord(it.term.expression, it.term.reading)?.kanaRank }
        fun kanaCostOf(
            expression: String,
            reading: String,
            rules: String,
            dictionaryTitle: String,
            source: String,
            matchedExpression: Boolean,
            inflections: List<Inflection>,
        ): Double = when {
            !kanaRanks || !source.all(JapaneseText::isKana) -> 0.0
            DictionaryCatalog.isNames(dictionaryTitle) -> Double.MAX_VALUE
            else -> ln(metaOfWord(expression, reading)?.kanaRank?.takeIf { ranksThisWord(expression, reading, rules) } ?: Segmenter.RARE_RANK.toDouble()) +
                when (Triple(expression, reading, dictionaryTitle)) {
                    in namesakes.first -> -KANA_ENTRY_BONUS + NAMESAKE_COST
                    in namesakes.second -> if (inflections.isEmpty()) -KANA_ENTRY_BONUS else 0.0
                    else -> if (matchedExpression && inflections.isEmpty()) -KANA_ENTRY_BONUS else 0.0
                } +
                Segmenter.inflectionCost(inflections, source.all(Segmenter::isKatakana)) -
                (if (MEANT_IN_KANA[reading] == expression) NAMESAKE_COST else 0.0) -
                // キレる is a word of its own beside 切れる.
                (if (Segmenter.isKatakana(source.first()) && !source.all(Segmenter::isKatakana) && expression.startsWith(source.take(2))) KATAKANA_VERB_BONUS else 0.0)
        }
        fun kanaCost(entry: LookupEntry): Double = kanaCostOf(
            entry.term.expression,
            entry.term.reading,
            entry.term.rules,
            entry.dictionary.title,
            entry.source,
            entry.matchedExpression,
            entry.inflections,
        )
        // The rank of 或る in kana says nothing about 或る.
        fun rankAsWritten(entry: LookupEntry): Double = metaOfWord(entry.term.expression, entry.term.reading)
            ?.let { if (entry.source.all(JapaneseText::isKana)) it.rank else it.writtenRank ?: it.rank } ?: Double.MAX_VALUE
        // In kana, a match ranks below a shorter one when the word after the shorter one runs past
        // its end and the two are more common in kana than the match and the word after it: は +
        // まだ in 私はまだ, not 浜 + だ; が + いた, not 害 + た. Only with kana ranks.
        fun cheapestEntries(found: List<LookupEntry>) = found.filter { it.source.all(JapaneseText::isKana) }
            .groupBy { it.source.length }.mapValues { (_, same) -> same.minOf(::kanaCost) }
        fun cheapestKeys(found: List<MatchedKey>) = found.filter { it.source.all(JapaneseText::isKana) }
            .groupBy { it.source.length }.mapValues { (_, same) ->
                same.minOf {
                    kanaCostOf(it.term.expression, it.term.reading, it.term.rules, it.dictionary.title, it.source, it.matchedExpression, it.inflections)
                }
            }
        val firstCosts = cheapestEntries(entries)
        val nextCosts = nextWords.mapValues { (_, found) -> cheapestKeys(found) }
        val splitInside = firstCosts.keys.filterTo(HashSet()) { long ->
            val withNext = firstCosts.getValue(long) + (nextCosts[long]?.values?.minOrNull() ?: 0.0)
            firstCosts.any { (short, cost) ->
                short < long && nextCosts[short].orEmpty().any { (length, next) -> short + length > long && cost + next < withNext }
            }
        }
        // What [rankedOrder] sorts by, worked out once per entry rather than in every comparison.
        val names = entries.filter { isKatakanaName(it, text, if (kanaRanks) metaOfWord(it.term.expression, it.term.reading)?.kanaRank ?: Double.MAX_VALUE else 0.0) }.mapTo(HashSet()) { it.term.id }
        fun commonInKana(entry: LookupEntry) = (metaOfWord(entry.term.expression, entry.term.reading)?.kanaRank ?: Double.MAX_VALUE) <= COMMON_IN_KANA
        // The splitter takes it for one word as it stands: なに, なんか.
        fun isWholeWord(entry: LookupEntry) =
            entry.source.length == split.firstOrNull() && entry.inflections.isEmpty() && (entry.matchedExpression || commonInKana(entry))
        // いてー is 痛い before いて with a drawn out end.
        val asWritten = entries.filter { it.term.id !in altered }.mapTo(HashSet()) { it.source.length }
        val verbForms = entries.filter { Inflection.NEGATIVE in it.inflections || Inflection.POTENTIAL in it.inflections }.mapTo(HashSet()) { it.source.length }
        val ranked = entries.filter { it.term.id !in names }.map { entry ->
            Ranked(
                entry = entry,
                contradicted = contradicted(entry),
                demoted = !SpokenForms.covers(entry.source) && (cutsNextWord(entry.source, text) || isNumberName(entry) || entry.term.id in altered && entry.source.length in asWritten ||
                    entry.term.expression in OWN_VERB_FIRST && entry.source.length in verbForms || entry.term.id in notDerived || entry.source.length in splitInside && !isWholeWord(entry) ||
                    entry.term.id !in notDerived && !entry.matchesFurigana && isGlued(entry, text, split, entry.term.id in altered, commonInKana(entry))),
                pointer = entry.term.id in pointers,
                kanaOnlyNamed = entry.term.id in kanaOnlyNamed,
                causativeShort = Inflection.CAUSATIVE_SHORT in entry.inflections,
                kanaCost = kanaCost(entry),
                kanaPriority = if (kanaRanks && entry.source.all(JapaneseText::isKana)) entry.dictionary.priority else 0,
                isName = DictionaryCatalog.isNames(entry.dictionary.title),
                rank = rankAsWritten(entry),
            )
        }
        val result = LookupResult(ranked.sortedWith(rankedOrder).map { it.entry }, meta = meta)
        synchronized(lookupCache) { lookupCache[cacheKey] = result }
        return result
    }

    /**
     * Searches the dictionaries for [query] as typed so far ([SearchQuery]: Japanese, romaji also
     * half typed, wildcards). The words it spells out come first, then other script and
     * deinflected forms, then words that start with it (or match its pattern); each tier the
     * more common word first. At most about [maxWords] words start with the query.
     */
    suspend fun search(query: String, maxWords: Int = MAX_SEARCH_WORDS): LookupResult {
        val dictionaries = dictionaryDao.enabledReady().associateBy { it.id }
        if (dictionaries.values.none { it.termCount > 0 }) {
            return LookupResult(emptyList(), dictionariesAvailable = false)
        }
        val parsed = SearchQuery.parse(query)
        // Latin letters are searched both as romaji and as English: "neko" spells 猫, "cat" means it.
        val english = if (glossIndex != null) EnglishQuery.parse(query) else null
        if (parsed.isEmpty && english == null) return LookupResult(emptyList())

        val tiers = HashMap<Long, Int>()
        val found = ArrayList<LookupEntry>()
        parsed.exact.forEachIndexed { index, text ->
            for (entry in lookup(text, maxLength = text.codePointCount(0, text.length)).entries) {
                // Only the whole text: た is no result for たべる.
                if (entry.source != text) continue
                val tier = if (index == 0 && entry.inflections.isEmpty()) TIER_EXACT else TIER_VARIANT
                if (entry.term.id !in tiers) found += entry
                tiers.merge(entry.term.id, tier, ::minOf)
            }
        }

        val source = query.trim()
        // Romaji without its long vowels: "tokyo" is 東京 (とうきょう), below what it spells exactly.
        val longVowelTerms = parsed.longVowels.chunked(MAX_LOOKUP_TEXTS)
            .flatMap { termDao.findByExpressionOrReading(it) }
            .filter { it.dictionaryId in dictionaries && it.id !in tiers }
            .distinctBy { it.id }
        val longVowelForms = parsed.longVowels.toHashSet()
        val longVowelEntries = longVowelTerms.map { term ->
            tiers[term.id] = TIER_LONG_VOWEL
            val dictionary = dictionaries.getValue(term.dictionaryId)
            LookupEntry(
                term = unpacked(term, dictionary),
                dictionary = dictionary,
                source = source,
                inflections = emptyList(),
                matchedExpression = term.expression in longVowelForms,
            )
        }

        val known = (found + longVowelEntries).mapTo(HashSet()) { it.term.expression to it.term.reading }
        val keys = buildList {
            for (prefix in parsed.prefixes) {
                addAll(termDao.keysByExpressionRange(prefix, prefix + PREFIX_END, SEARCH_KEY_LIMIT))
                addAll(termDao.keysByReadingRange(prefix, prefix + PREFIX_END, SEARCH_KEY_LIMIT))
            }
            for (pattern in parsed.patterns) {
                addAll(termDao.keysByExpressionPattern(pattern, SEARCH_KEY_LIMIT))
                addAll(termDao.keysByReadingPattern(pattern, SEARCH_KEY_LIMIT))
            }
        }.filter { it.dictionaryId in dictionaries && it.id !in tiers && (it.expression to it.reading) !in known }
            .distinctBy { it.id }
        // Ranked on light rows; only the words shown are loaded and unpacked.
        val keyMeta = metaOfWords(keys.map { it.expression to it.reading }.distinct(), dictionaries)
        val keyOrder = compareBy<TermKey> { keyMeta[metaKey(it.expression, it.reading)]?.rank ?: Double.MAX_VALUE }
            .thenBy { DictionaryCatalog.isNames(dictionaries.getValue(it.dictionaryId).title) }
            .thenBy { it.expression.length }
            .thenBy(dictionaryOrder) { dictionaries.getValue(it.dictionaryId) }
            .thenByDescending { it.score }
        val words = keys.sortedWith(keyOrder).map { it.expression to it.reading }.distinct().take(maxWords).toHashSet()
        val started = keys.filter { (it.expression to it.reading) in words }.map { it.id }
            .chunked(MAX_LOOKUP_TEXTS)
            .flatMap { termDao.findByIds(it) }
            .map { term ->
                val dictionary = dictionaries.getValue(term.dictionaryId)
                LookupEntry(
                    term = unpacked(term, dictionary),
                    dictionary = dictionary,
                    source = source,
                    inflections = emptyList(),
                    matchedExpression = parsed.patterns.isNotEmpty() || parsed.prefixes.any { term.expression.startsWith(it) },
                )
            }
        val (startedEntries, pointers, _) = followPointers(longVowelEntries + started) { _, _ -> false }

        val englishEntries = if (english != null) englishSearch(english, dictionaries, source, tiers, maxWords) else emptyList()
        val entries = found + startedEntries + englishEntries
        val meta = meta(entries, dictionaries)
        val order = compareBy<LookupEntry> { tiers[it.term.id] ?: TIER_PREFIX }
            .thenBy { it.term.id in pointers }
            .thenBy { meta[metaKey(it.term.expression, it.term.reading)]?.rank ?: Double.MAX_VALUE }
            .thenBy { DictionaryCatalog.isNames(it.dictionary.title) }
            .thenBy { it.inflections.size }
            .thenBy { it.term.expression.length }
            .then(entryOrder)
        val englishPending = english != null && glossIndex != null &&
            dictionaries.values.filter { it.termCount > 0 }.let { glossIndex.indexed(it.map(DictionaryEntity::id)).size < it.size }
        return LookupResult(entries.sortedWith(order).distinctBy { it.term.id }, meta = meta, englishPending = englishPending)
    }

    /**
     * Entries whose glosses contain [query]'s words ([GlossIndex]), not already in [tiers]: the
     * most common words among them are read and ranked by how well their glosses fit
     * ([EnglishQuery.fit]); at most [maxWords] words. Adds their tiers to [tiers].
     */
    private suspend fun englishSearch(
        query: EnglishQuery,
        dictionaries: Map<Long, DictionaryEntity>,
        source: String,
        tiers: MutableMap<Long, Int>,
        maxWords: Int,
    ): List<LookupEntry> {
        val index = glossIndex ?: return emptyList()
        val ids = index.search(query.match, dictionaries.keys, ENGLISH_ID_LIMIT).filter { it !in tiers }
        if (ids.isEmpty()) return emptyList()
        val keys = ids.chunked(MAX_LOOKUP_TEXTS).flatMap { termDao.keysByIds(it) }.filter { it.dictionaryId in dictionaries }
        // Light rows first: only the more common words are read in full and fitted.
        val keyMeta = metaOfWords(keys.map { it.expression to it.reading }.distinct(), dictionaries)
        val keyOrder = compareBy<TermKey> { keyMeta[metaKey(it.expression, it.reading)]?.rank ?: Double.MAX_VALUE }
            .thenBy { DictionaryCatalog.isNames(dictionaries.getValue(it.dictionaryId).title) }
            .thenByDescending { it.score }
            .thenBy { it.expression.length }
        val candidates = keys.sortedWith(keyOrder).map { it.expression to it.reading }.distinct()
            .take(ENGLISH_CANDIDATE_WORDS).toHashSet()
        val fitted = keys.filter { (it.expression to it.reading) in candidates }.map { it.id }
            .chunked(MAX_LOOKUP_TEXTS)
            .flatMap { termDao.findByIds(it) }
            .map { term ->
                val dictionary = dictionaries.getValue(term.dictionaryId)
                val entry = LookupEntry(
                    term = unpacked(term, dictionary),
                    dictionary = dictionary,
                    source = source,
                    inflections = emptyList(),
                    matchedExpression = false,
                )
                entry to query.fit(GlossaryFormatter.format(entry.term.glossary.json).map { it.glosses })
            }
        val bestFit = HashMap<Pair<String, String>, Int>()
        for ((entry, fit) in fitted) bestFit.merge(entry.term.expression to entry.term.reading, fit, ::minOf)
        val words = bestFit.keys.sortedWith(
            compareBy<Pair<String, String>> { bestFit.getValue(it) }
                .thenBy { keyMeta[metaKey(it.first, it.second)]?.rank ?: Double.MAX_VALUE },
        ).take(maxWords).toHashSet()
        return fitted.filter { (entry, _) -> entry.term.expression to entry.term.reading in words }.map { (entry, fit) ->
            tiers[entry.term.id] = when (fit) {
                EnglishQuery.Fit.FIRST_EXACT -> TIER_GLOSS_FIRST_EXACT
                EnglishQuery.Fit.EXACT -> TIER_GLOSS_EXACT
                EnglishQuery.Fit.FIRST_WORD -> TIER_GLOSS_WORD
                else -> TIER_GLOSS
            }
            entry
        }
    }

    /**
     * [entries] with each pointer entry ([Redirect]) replaced by the entries it points to in the
     * same dictionary, matched as the pointer was: 生れた shows 生まれる's definitions, not
     * "⟶ 生れる". Also returns the ids of pointers whose target is missing, and of entries only
     * named as the lemma of a conjugated form they do not conjugate to here: あるか as a form of
     * 歩く (before another ending), あれ as one of 或る.
     */
    private suspend fun followPointers(
        entries: List<LookupEntry>,
        matchesFurigana: (source: String, reading: String) -> Boolean,
    ): Triple<List<LookupEntry>, Set<Long>, Set<Long>> {
        val targets = entries
            .mapNotNull { entry -> Redirect.target(entry.term.sequence, entry.term.glossary)?.let { entry.term.id to it } }
            .toMap()
        if (targets.isEmpty()) return Triple(entries, emptySet(), emptySet())
        val found = targets.values.map { it.word }.distinct().chunked(MAX_LOOKUP_TEXTS)
            .flatMap { termDao.findByExpression(it) }
        val unresolved = HashSet<Long>()
        val resolved = entries.flatMap { entry ->
            val target = targets[entry.term.id] ?: return@flatMap listOf(Resolved(entry, viaPointer = false, conjugated = false))
            val sequence = entry.term.sequence
            val terms = found
                .filter {
                    it.dictionaryId == entry.term.dictionaryId && it.expression == target.word &&
                        (sequence == null || sequence >= 0 || it.sequence == -sequence)
                }
                .map { unpacked(it, entry.dictionary) }
                // One step only: a pointer to a pointer is left alone.
                .filter { Redirect.target(it.sequence, it.glossary) == null }
            if (terms.isEmpty()) {
                unresolved += entry.term.id
                listOf(Resolved(entry, viaPointer = false, conjugated = false))
            } else {
                terms.map { term ->
                    val found = entry.copy(
                        term = term,
                        matchesFurigana = matchesFurigana(entry.source, term.reading.ifEmpty { term.expression }),
                    )
                    Resolved(found, viaPointer = true, conjugated = target.conjugated)
                }
            }
        }
        // A target the text also matched directly shows once, preferably as matched directly
        // (食べた as 食べる's past form rather than as the form-of entry's lemma).
        val order = compareBy<Resolved> { it.conjugated }
            .thenByDescending { it.entry.source.length }
            .thenBy { it.viaPointer }
            .thenBy(entryOrder) { it.entry }
        val distinct = resolved.sortedWith(order).distinctBy { it.entry.term.id }
        return Triple(
            distinct.map { it.entry },
            unresolved,
            distinct.filter { it.conjugated }.mapTo(HashSet()) { it.entry.term.id },
        )
    }

    /** A tap lookup's entry with what [rankedOrder] sorts it by. */
    private class Ranked(
        val entry: LookupEntry,
        /** The book's furigana contradicts it while it agrees with another entry. */
        val contradicted: Boolean,
        /** Ends inside the next word, is a lemma its form-of entry doesn't conjugate to, or a kana split beats it. */
        val demoted: Boolean,
        /** A pointer whose target is missing. */
        val pointer: Boolean,
        val kanaOnlyNamed: Boolean,
        val causativeShort: Boolean,
        val kanaCost: Double,
        val kanaPriority: Int,
        val isName: Boolean,
        val rank: Double,
    )

    /** An entry after [followPointers]; [conjugated]: named by the entry of a conjugated form. */
    private class Resolved(val entry: LookupEntry, val viaPointer: Boolean, val conjugated: Boolean)

    /**
     * What the enabled kanji dictionaries say about the kanji in [text], by character; the
     * first dictionary (by order) that has a character wins.
     */
    suspend fun kanji(text: String): Map<String, KanjiInfo> {
        val dao = kanjiDao ?: return emptyMap()
        val characters = JapaneseText.kanjiIn(text).take(MAX_LOOKUP_TEXTS)
        if (characters.isEmpty()) return emptyMap()
        val dictionaries = dictionaryDao.enabledReady().filter { it.kanjiCount > 0 }.associateBy { it.id }
        if (dictionaries.isEmpty()) return emptyMap()
        return dao.find(characters)
            .filter { it.dictionaryId in dictionaries }
            .groupBy { it.character }
            .mapValues { (_, rows) ->
                val row = rows.minWith(compareBy(dictionaryOrder) { dictionaries.getValue(it.dictionaryId) })
                KanjiInfo.from(row, dictionaries.getValue(row.dictionaryId))
            }
    }

    /** The jōyō kanji with their school grade ([KanjiInfo.grade]), by grade and how common they are; empty without a kanji dictionary. */
    suspend fun everydayKanji(): List<Pair<String, Int>> {
        val dao = kanjiDao ?: return emptyList()
        for (dictionary in dictionaryDao.enabledReady().filter { it.kanjiCount > 0 }.sortedWith(dictionaryOrder)) {
            val kanji = dao.graded(dictionary.id).map { KanjiInfo.from(it, dictionary) }
                .filter { it.level == KanjiInfo.Level.SCHOOL || it.level == KanjiInfo.Level.JOUYOU }
            if (kanji.isEmpty()) continue
            return kanji.sortedWith(compareBy({ it.grade }, { it.frequency ?: Int.MAX_VALUE })).map { it.character to it.grade!! }
        }
        return emptyList()
    }

    /**
     * How common each of [words] (written form and reading) is according to the first enabled
     * frequency dictionary, by [metaKey]; words it has no entry for are left out, and so is
     * everything while no frequency dictionary is installed. One batch of queries for all words.
     */
    suspend fun frequencies(words: List<Pair<String, String>>): Map<String, Frequency> {
        if (words.isEmpty()) return emptyMap()
        val dictionaries = dictionaryDao.enabledReady().associateBy { it.id }
        return metaOfWords(words.distinct(), dictionaries).mapNotNull { (key, meta) ->
            meta.frequencies.firstOrNull()?.let { key to it }
        }.toMap()
    }

    /** The word's pitch accents (see [WordMeta.pitches]); empty without a pitch dictionary that has it. */
    suspend fun pitches(expression: String, reading: String): List<Int> {
        val dictionaries = dictionaryDao.enabledReady().associateBy { it.id }
        val words = listOf(expression to reading)
        return withPitchOfKanji(words, metaOfWords(words, dictionaries), dictionaries).values.firstOrNull()?.pitches.orEmpty()
    }

    /** Frequency and pitch of each word among [entries], from the enabled meta dictionaries. */
    private suspend fun meta(
        entries: List<LookupEntry>,
        dictionaries: Map<Long, DictionaryEntity>,
    ): Map<String, WordMeta> {
        val words = entries.map { it.term.expression to it.term.reading }.distinct()
        return withPitchOfKanji(words, metaOfWords(words, dictionaries), dictionaries)
    }

    /**
     * [meta] with the pitch of the [words] written in kana that a pitch dictionary lists only in kanji (しかし as 然し),
     * where all their written forms agree on it.
     */
    private suspend fun withPitchOfKanji(
        words: List<Pair<String, String>>,
        meta: Map<String, WordMeta>,
        dictionaries: Map<Long, DictionaryEntity>,
    ): Map<String, WordMeta> {
        val pitched = dictionaries.values.any { it.metaCount > 0 }
        val missing = words.filter { (expression, reading) -> pitched && expression == reading && meta[metaKey(expression, reading)]?.pitches.isNullOrEmpty() }
            .map { it.first }.distinct().take(MAX_LOOKUP_TEXTS)
        if (missing.isEmpty()) return meta
        val spellings = termDao.otherSpellings(missing).groupBy({ it.reading }, { it.expression })
        if (spellings.isEmpty()) return meta
        val written = metaOfWords(spellings.flatMap { (kana, forms) -> forms.map { it to kana } }, dictionaries)
        val found = HashMap(meta)
        for ((kana, forms) in spellings) {
            val pitches = forms.mapNotNull { form -> written[metaKey(form, kana)]?.pitches?.ifEmpty { null } }.distinct().singleOrNull() ?: continue
            val key = metaKey(kana, kana)
            found[key] = (found[key] ?: WordMeta.NONE).copy(pitches = pitches)
        }
        return found
    }

    private suspend fun metaOfWords(
        words: List<Pair<String, String>>,
        dictionaries: Map<Long, DictionaryEntity>,
    ): Map<String, WordMeta> {
        val dao = termMetaDao ?: return emptyMap()
        if (words.isEmpty() || dictionaries.values.none { it.metaCount > 0 }) return emptyMap()
        val rows = words.map { it.first }.distinct().chunked(MAX_LOOKUP_TEXTS)
            .flatMap { dao.find(it) }
            .filter { it.dictionaryId in dictionaries }
        if (rows.isEmpty()) return emptyMap()
        val byExpression = rows.groupBy { it.expression }
        return words.associate { (expression, reading) ->
            val matching = byExpression[expression].orEmpty().filter { it.reading == null || it.reading == reading }
            val meta = wordMeta(matching, dictionaries)
            // Kanjium knows これ and それ in kana only as the call ("hey!").
            metaKey(expression, reading) to if (expression in FLAT_IN_KANA && meta.pitches == listOf(1)) meta.copy(pitches = listOf(0)) else meta
        }.filterValues { it != WordMeta.NONE }
    }

    private fun wordMeta(
        rows: List<TermMetaEntity>,
        dictionaries: Map<Long, DictionaryEntity>,
    ): WordMeta {
        if (rows.isEmpty()) return WordMeta.NONE
        val byDictionary = rows.groupBy { dictionaries.getValue(it.dictionaryId) }.toSortedMap(dictionaryOrder)
        val frequencies = byDictionary.mapNotNull { (dictionary, dictionaryRows) ->
            val frequency = dictionaryRows.filter { it.kind == TermMetaEntity.Kind.FREQUENCY }
                // A row for this reading says more than one for any reading; then the most common.
                .sortedWith(
                    compareBy<TermMetaEntity> { it.reading == null }.thenBy {
                        if (dictionary.ranksFrequency) it.value ?: Double.MAX_VALUE else -(it.value ?: 0.0)
                    },
                )
                .firstOrNull() ?: return@mapNotNull null
            val display = frequency.display ?: frequency.value?.let(::formatNumber) ?: return@mapNotNull null
            Frequency(dictionary.title, display, frequency.value.takeIf { dictionary.ranksFrequency })
        }
        val pitches = byDictionary.values.firstNotNullOfOrNull { dictionaryRows ->
            dictionaryRows.filter { it.kind == TermMetaEntity.Kind.PITCH }
                .flatMap { row -> row.pitches.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() } }
                .distinct()
                .ifEmpty { null }
        }.orEmpty()
        val (kana, written) = rows
            .filter { it.kind == TermMetaEntity.Kind.FREQUENCY && it.value != null && dictionaries.getValue(it.dictionaryId).ranksFrequency }
            .partition { LexiconLoader.isKanaRank(it.display) }
        return WordMeta(frequencies, pitches, kana.minOfOrNull { it.value!! }, written.minOfOrNull { it.value!! })
    }

    /** Whether lower frequency values of this dictionary mean more common words. */
    private val DictionaryEntity.ranksFrequency: Boolean
        get() = frequencyMode != DictionaryEntity.OCCURRENCE_BASED

    private fun formatNumber(value: Double): String =
        if (value == Math.floor(value) && value < 1e15) value.toLong().toString() else value.toString()

    /**
     * Candidates for the furigana's own word, when furigana starts [text] and none of the
     * [entries] that hold its base agrees with it: the furigana followed by the hiragana after the
     * base (失策 read しま + った is しまった), matched as the base and that hiragana. None if the
     * furigana is not all kana (emphasis dots, glosses).
     */
    private fun furiganaCandidates(text: String, ruby: List<RubySpan>, entries: List<LookupEntry>): List<Candidate> {
        val first = ruby.firstOrNull()?.takeIf { it.start == 0 && it.end <= text.length } ?: return emptyList()
        if (entries.any { it.source.length >= first.end && it.matchesFurigana }) return emptyList()
        if (!first.reading.all(JapaneseText::isKana)) return emptyList()
        // An old or voiced way to say the word as it is written is no other word: 太鼓 read だいこ is たいこ, not 大根.
        val said = Furigana.unvoiced(first.reading)
        if (entries.any { it.matchedExpression && it.source.length >= first.end && Furigana.unvoiced(it.term.reading).startsWith(said) }) return emptyList()
        var kanaEnd = first.end
        while (kanaEnd < text.length && JapaneseText.isHiragana(text[kanaEnd]) && ruby.none { it.start == kanaEnd }) kanaEnd++
        // Katakana furigana as written too: dictionaries read ステーション in katakana.
        val readings = setOf(first.reading, JapaneseText.toHiragana(first.reading))
        return (kanaEnd downTo first.end).flatMap { end ->
            readings.flatMap { reading ->
                Deinflector.deinflect(reading + text.substring(first.end, end)).map { Candidate(text.substring(0, end), it) }
            }
        }
    }

    private fun ruleKey(term: TermEntity) =
        TermRuleKey(term.id, term.dictionaryId, term.expression, term.reading, term.rules)

    /** Number of leading kana characters at the start of [text]. */
    private fun leadingKanaLength(text: String): Int {
        var i = 0
        while (i < text.length && JapaneseText.isKana(text[i])) i++
        return i
    }

    /**
     * Where the kana after the kanji that start [text] begin (as a UTF-16 index), or 0 if [text]
     * does not start with kanji followed by a hiragana that could be okurigana: a particle (私は)
     * is none.
     */
    private fun leadingKanjiEnd(text: String): Int {
        var end = 0
        while (end < text.length) {
            val codePoint = text.codePointAt(end)
            if (!JapaneseText.isKanji(codePoint) && codePoint != '々'.code) break
            end += Character.charCount(codePoint)
        }
        val okurigana = end > 0 && end < text.length && JapaneseText.isHiragana(text[end]) && text[end] !in PARTICLES
        return if (okurigana) end else 0
    }

    /**
     * Prefixes of [text] (whole code points, longest first) with their deinflections, each also
     * normalized ([JapaneseText.normalize]), in hiragana and without emphasis
     * ([JapaneseText.emphaticForms]). With [dropKanaAt] (a UTF-16 index of a kana), only the
     * prefixes that go past it, without that kana.
     */
    private fun candidates(text: String, maxLength: Int, dropKanaAt: Int? = null): List<Candidate> {
        val codePoints = text.codePoints().toArray()
        val drop = dropKanaAt?.let { text.codePointCount(0, it) }
        val ends = (minOf(codePoints.size, maxLength) downTo 1)
            .filter { String(codePoints, 0, it).isNotBlank() }
            // At least one more kana after the dropped one (困ま alone is no 困), and only kana.
            .filter { end ->
                drop == null ||
                    end > drop + 1 && (drop + 1 until end).all {
                        Character.isBmpCodePoint(codePoints[it]) && JapaneseText.isHiragana(codePoints[it].toChar())
                    }
            }
        return ends.flatMap { end ->
            val written = String(codePoints, 0, end)
            val looked = if (drop == null) written else String(codePoints, 0, drop) + String(codePoints, drop + 1, end - drop - 1)
            // A clipped word (痛っ) ends the text or comes before punctuation, never before more kana.
            val clipped = end == codePoints.size || !isWordCharacter(codePoints[end])
            val number = NumberWords.written(looked)
            val variants = if (number != null) setOf(number) else buildSet {
                val normalized = JapaneseText.normalize(looked)
                add(looked)
                add(normalized)
                SpokenForms.usual(normalized)?.let(::add)
                // Only on the text as written: katakana words in hiragana would lose their ー
                // (ノート is no のと).
                addAll(JapaneseText.emphaticForms(normalized, clipped))
                // Katakana words (ハマる) also in hiragana, but not after kanji: 赤シ is no 赤し.
                if (JapaneseText.containsKatakana(normalized) && normalized.codePoints().noneMatch(JapaneseText::isKanji)) {
                    add(JapaneseText.toHiragana(normalized))
                }
            }
            variants.filter { it.isNotBlank() }
                .flatMap { variant -> Deinflector.deinflect(variant).map { Candidate(written, it, altered = drop != null) } }
        }
    }

    /**
     * Whether [source] at the start of [text] surely ends inside another word: before a small kana
     * (琴柱 in ことじゃ), or with the first half of です, から or こと (もので in ものです, いすか in
     * いすから, いたこ in いたこと, たこ in 見たことがある tapped on た). Such a match ranks below the shorter ones.
     */
    private fun cutsNextWord(source: String, text: String): Boolean {
        // The rest of the text after [source], read in place.
        val at = source.length
        if (at >= text.length) return false
        val next = text[at]
        return next in SMALL_KANA || when (source.last()) {
            'で' -> DESU.matchesAt(text, at)
            'か' -> source.length > 1 && next == 'ら' && !text.startsWith("らし", at)
            'こ' -> source.length >= 2 && next == 'と' && source[source.length - 2] in "たる"
            // わけないじゃん: じゃん, not では.
            'ゃ' -> next == 'ん' && source.length > 2 && source.endsWith("じゃ")
            // なくした + らしい, 連れて + いらっしゃい, して + いい.
            'ら' -> source.length > 2 && source[source.length - 2] in "ただ" && RASHII.any { text.startsWith(it, at) }
            'い' -> source.length > 2 && source[source.length - 2] in "てで" && (next == 'い' || text.startsWith("らっしゃ", at) || text.startsWith("ただ", at))
            // 役立つ + ため; an old った else (言つた).
            // 寂しくて + たまらない, 送って + いただく.
            'た' -> source.length > 2 && (source[source.length - 2] == 'つ' && next == 'め' || source.endsWith("てた") && text.startsWith("まら", at) || (source.endsWith("ていた") || source.endsWith("でいた")) && next == 'だ')
            'り' -> source.length > 2 && source[source.length - 2] == 'あ' && text.startsWith("がと", at)
            else -> false
        }
    }

    /**
     * Whether [entry] runs over the end of the first word of [text] ([split]) though it isn't written like that: a word
     * found by its reading (になって read as 担って, はどう as 波動) or by leaving out a kana (俺から as 俺ら). Phrases the
     * dictionary writes as the text does (それに, 気がする) or that are common in kana (のように) stay. Nor may a match end between two kanji of a word (その事 in その事実).
     */
    private fun isGlued(entry: LookupEntry, text: String, split: List<Int>, altered: Boolean, commonInKana: Boolean): Boolean {
        if (entry.source in WITH_PARTICLE) return true
        val end = entry.source.length
        // の + バス, no 伸ばす; ペン + が, no ペン画.
        if (crossesScript(entry.source) && !JapaneseText.containsKatakana(entry.term.expression)) return true
        if (!entry.matchedExpression && entry.source.last() in PARTICLES && crossesScript(entry.source)) return true
        if (split.isEmpty() || end <= split.first()) return false
        if (altered || !entry.matchedExpression && !commonInKana && entry.source.all(JapaneseText::isKana)) return true
        return end < text.length && end !in split && isKanjiAt(text, end - 1) && isKanjiAt(text, end) && entry.source.none { it in NUMBERS }
    }

    /**
     * Whether [text] starts with a name or foreign word in katakana that [entry] only sounds like: トム is no 富む, ロドリゴ no
     * 六, メアリー no "merely" (listed as an odd spelling). [kanaRank]: how common the entry's word is in kana.
     */
    private fun isKatakanaName(entry: LookupEntry, text: String, kanaRank: Double): Boolean {
        val run = text.indexOfFirst { !Segmenter.isKatakana(it) }.let { if (it < 0) text.length else it }
        val length = entry.source.length
        if (run < 2 || entry.matchesFurigana) return false
        if (length < run) return length == 1 || !entry.matchedExpression || text[length] == 'ー' || run - length == 1
        if (entry.term.score < 0 && entry.matchedExpression && kanaRank > RARE_IN_KANA) return true
        // カッコいい is no name: it goes on in hiragana.
        return length == run && !JapaneseText.containsKatakana(entry.term.expression) && entry.term.rules.isNotEmpty() && !JapaneseText.containsKatakana(entry.term.reading) &&
            kanaRank > RARE_IN_KANA
    }

    private fun crossesScript(source: String): Boolean =
        source.length > 1 && (source.first() in PARTICLES && Segmenter.isKatakana(source[1]) || source.last() in PARTICLES && Segmenter.isKatakana(source[source.length - 2]) && source[source.length - 2] != 'ー')

    private fun isKanjiAt(text: String, index: Int): Boolean = JapaneseText.isKanji(text[index].code)

    /**
     * Entries written in kana that only share their spelling with an everyday word usually written so too: こと, "a particle
     * indicating a command", beside 事, なる beside 成る. A frequency list counts them as one; the dictionary's own score
     * tells which one it rates common. The namesakes and the everyday words, by written form, reading and dictionary title.
     */
    private fun namesakes(entries: List<LookupEntry>, kanaRank: (LookupEntry) -> Double?): Pair<Set<Word>, Set<Word>> {
        val plain = entries.filter { it.source.all(JapaneseText::isKana) && it.inflections.isEmpty() }
        val namesakes = HashSet<Word>()
        val everyday = HashSet<Word>()
        for ((word, same) in plain.filter { it.matchedExpression }.groupBy(::wordOf)) {
            // The past た is no 田.
            val rank = kanaRank(same.first())?.takeIf { word.first != "た" } ?: continue
            val score = same.maxOf { it.term.score }
            val meant = plain.filter {
                !it.matchedExpression && it.dictionary.id == same.first().dictionary.id && it.source == same.first().source && kanaRank(it) == rank &&
                    (it.term.score > score || MEANT_IN_KANA[word.first] == it.term.expression)
            }
            if (meant.isEmpty()) continue
            namesakes += word
            meant.mapTo(everyday, ::wordOf)
        }
        return namesakes to everyday
    }

    private fun wordOf(entry: LookupEntry): Word = Triple(entry.term.expression, entry.term.reading, entry.dictionary.title)

    private fun isWordCharacter(codePoint: Int): Boolean =
        JapaneseText.isKanji(codePoint) || codePoint == '々'.code ||
            (Character.isBmpCodePoint(codePoint) && JapaneseText.isKana(codePoint.toChar()))

    private fun Deinflection.fits(termClasses: Int): Boolean =
        conditions == WordClass.ANY || conditions and termClasses != 0

    private companion object {
        /** Inflect as verbs in -す; dictionaries give them no verb class. */
        val POLITE_AUXILIARIES = setOf("ます", "です")

        /** Take rough endings (素人みてえ, かもしんねえ); dictionaries give them no adjective class. */
        val ADJECTIVAL = setOf("みたい", "かもしんない", "かも知んない", "かもしれない", "かも知れない")

        /**
         * Search tiers: the query as typed, its other forms, with unwritten long vowels; words
         * with the query as the gloss of their first meaning, of another meaning; words starting
         * with it; words with the query's words in the first meaning, elsewhere.
         */
        const val TIER_EXACT = 0
        const val TIER_VARIANT = 1
        const val TIER_LONG_VOWEL = 2
        const val TIER_GLOSS_FIRST_EXACT = 3
        const val TIER_GLOSS_EXACT = 4
        const val TIER_PREFIX = 5
        const val TIER_GLOSS_WORD = 6
        const val TIER_GLOSS = 7

        /** Entries an English search reads from the gloss index, and words of them it reads in full. */
        const val ENGLISH_ID_LIMIT = 2_000
        const val ENGLISH_CANDIDATE_WORDS = 150

        /** Words a search shows at most (besides the ones it spells out). */
        const val MAX_SEARCH_WORDS = 50

        /** Light rows a search reads per prefix or pattern and column, to rank by frequency. */
        const val SEARCH_KEY_LIMIT = 200

        /**
         * For an entry written as the kana text, uninflected: lists that split text automatically
         * count such words (なんか, いと) too rarely. Tuned on 12 Aozora Bunko works.
         */
        const val KANA_ENTRY_BONUS = 2.0

        const val KATAKANA_VERB_BONUS = 8.0

        /** For a kana entry that is only a namesake ([namesakes]): behind the everyday word, before rarer ones. */
        const val NAMESAKE_COST = 0.5

        /** Everyday words written in kana that the dictionary rates no higher than another of the same sound, by reading. */
        val MEANT_IN_KANA = mapOf("もの" to "物", "ない" to "無い", "やめる" to "止める", "でる" to "出る", "かむ" to "噛む", "さらす" to "晒す")

        /** Up to this rank a word is commonly written in kana (担う is at 63,097). */
        const val COMMON_IN_KANA = 2_000.0

        /** From this rank on a word is hardly ever written in kana (富む is at 53,430). */
        const val RARE_IN_KANA = 20_000.0

        /** Set phrases that are nearly always just the verb: 知らなかった is 知る, "unknown" comes second. */
        val OWN_VERB_FIRST = setOf("知らない", "切れない", "得ない", "食える", "行ける", "いける")

        val RASHII = listOf("しい", "しく", "しか", "しき", "しさ")

        /** Listed as words of their own (こんにちは, かの) but in a text nearly always a word and its particle. */
        val WITH_PARTICLE = setOf("今日は", "彼の", "ここの", "それを", "ところを", "は行")

        const val NUMBERS = "0123456789０１２３４５６７８９〇一二三四五六七八九十百千万何数"

        /** Matches the tap bridge's scan length. */
        const val MAX_SOURCE_LENGTH = 20

        /** Recent tap lookups kept in memory so re-tapping common words returns instantly. */
        private const val LOOKUP_CACHE_SIZE = 64
        private val FLAT_IN_KANA = setOf("これ", "それ")

        /** Kana that never start a word, nor stretch the one before (先生ー, だめぇ). */
        const val SMALL_KANA = "ゃゅょャュョ"

        /** What follows で in です and its forms, but not a word after で (飲んですぐ). */
        val DESU = Regex("しょ|した|す(?:$|[^ぁ-ん]|[かがけさしぜぞとなねのよわ])")

        /** Hiragana after a kanji that are particles rather than okurigana. */
        const val PARTICLES = "はがをにへとでものや"

        /** Dictionaries in the order the user ranks them: priority, then title. */
        val dictionaryOrder: Comparator<DictionaryEntity> =
            compareBy<DictionaryEntity>({ it.priority }, { it.title })

        /**
         * Better match for one term: longer source, then fewer inflections, then written form.
         * Fed to `maxWithOrNull`, so the best match compares greatest (hence the descending
         * inflection count).
         */
        val matchOrder: Comparator<Pair<Candidate, Boolean>> =
            compareBy<Pair<Candidate, Boolean>> { it.first.source.length }
                .thenByDescending { it.first.deinflection.inflections.size }
                .thenBy { it.second }

        /**
         * The order of a tap lookup's entries: those the furigana contradicts last; then those
         * [Ranked.demoted]; the longer match first; a pointer whose target is missing says nothing
         * itself; the furigana's reading first, a kana-only word named by hiragana furigana
         * over kanji after; the short causative (読ます) after other readings of the same text:
         * its ます forms are also polite forms, and in fewer steps, so しました would be 占む,
         * いました 忌む; in kana the more likely word ([Ranked.kanaCost]); fewer inflections; as
         * common in kana is mostly the same word, written なる in one dictionary and 成る in
         * another: the reader's first dictionary; the written form matched first; a name
         * (JMnedict) after the ordinary words of the same match, however the dictionaries are
         * ordered: a surname is rarely what the reader wants from a common word; the more common
         * word first (by the frequency dictionaries, if any are installed); then [entryOrder].
         */
        private val rankedOrder = Comparator<Ranked> { a, b ->
            var order = a.contradicted.compareTo(b.contradicted)
            if (order == 0) order = a.demoted.compareTo(b.demoted)
            if (order == 0) order = b.entry.source.length.compareTo(a.entry.source.length)
            if (order == 0) order = a.pointer.compareTo(b.pointer)
            if (order == 0) order = b.entry.matchesFurigana.compareTo(a.entry.matchesFurigana)
            if (order == 0) order = a.kanaOnlyNamed.compareTo(b.kanaOnlyNamed)
            if (order == 0) order = a.causativeShort.compareTo(b.causativeShort)
            if (order == 0) order = a.kanaCost.compareTo(b.kanaCost)
            if (order == 0) order = a.entry.inflections.size.compareTo(b.entry.inflections.size)
            if (order == 0) order = a.kanaPriority.compareTo(b.kanaPriority)
            if (order == 0) order = b.entry.matchedExpression.compareTo(a.entry.matchedExpression)
            if (order == 0) order = a.isName.compareTo(b.isName)
            if (order == 0) order = a.rank.compareTo(b.rank)
            if (order == 0) order = entryOrder.compare(a.entry, b.entry)
            order
        }

        /** 四五人 in a book counts people, though it is somebody's name, too. */
        private val COUNTED = Regex("[一二三四五六七八九十百千万]{2,}[人年月日時分秒円本冊枚個回度歳才匹頭羽階番]?")

        private fun isNumberName(entry: LookupEntry) = DictionaryCatalog.isNames(entry.dictionary.title) && COUNTED.matches(entry.source)

        val entryOrder: Comparator<LookupEntry> =
            compareByDescending<LookupEntry> { it.source.length }
                .thenByDescending { it.matchesFurigana }
                .thenBy { it.inflections.size }
                .thenByDescending { it.matchedExpression }
                .thenBy { it.dictionary.priority }
                .thenBy { it.dictionary.title }
                .thenByDescending { it.term.score }
                .thenBy { it.term.sequence ?: Long.MAX_VALUE }
                .thenBy { it.term.id }
    }
}

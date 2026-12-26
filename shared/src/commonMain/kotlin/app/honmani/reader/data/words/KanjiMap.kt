package app.honmani.reader.data.words

import app.honmani.reader.lookup.JapaneseText

/** How far the reader is with a kanji, by the best known word it is in. */
enum class KanjiState { UNSEEN, MET, LEARNING, KNOWN }

/** A kanji of the map; [words] are the reader's words with it, the best known first. */
data class MappedKanji(val character: String, val state: KanjiState, val words: List<String> = emptyList())

/** The kanji of a school [grade] (1 to 6, 8: the rest of the jōyō kanji), or null for others met in books. */
data class KanjiGroup(val grade: Int?, val kanji: List<MappedKanji>) {
    val met: Int get() = kanji.count { it.state != KanjiState.UNSEEN }
    val known: Int get() = kanji.count { it.state == KanjiState.KNOWN }
}

/**
 * The jōyō kanji by school grade and what the reader's reading has made of them: a kanji is known
 * once a word written with it is, being learned while such a word was looked up, and met once
 * read in any word. Kanji outside the list follow in a group of their own, once met.
 */
data class KanjiMap(val groups: List<KanjiGroup>) {
    private val everyday = groups.filter { it.grade != null }

    /** Of the jōyō kanji. */
    val total: Int = everyday.sumOf { it.kanji.size }
    val met: Int = everyday.sumOf { it.met }
    val known: Int = everyday.sumOf { it.known }

    companion object {
        /** The grade KANJIDIC gives the jōyō kanji of secondary school. */
        const val SECONDARY = 8

        /** Words named for a kanji. */
        const val WORDS = 12

        /** [grades]: the jōyō kanji with their grade, in the order they are to be shown. */
        fun of(grades: List<Pair<String, Int>>, knowledge: WordKnowledge): KanjiMap {
            val words = HashMap<String, MutableMap<String, KanjiState>>()
            fun add(word: String, state: KanjiState) {
                for (kanji in JapaneseText.kanjiIn(word)) words.getOrPut(kanji) { LinkedHashMap() }.merge(word, state, ::maxOf)
            }
            for ((word, read) in knowledge.read) {
                if (knowledge.isIgnored(word)) continue
                // Being learned beats having been read often: it was looked up again.
                val state = when {
                    word in knowledge.learning -> KanjiState.LEARNING
                    read.reads >= WordProgress.KNOWN -> KanjiState.KNOWN
                    else -> KanjiState.MET
                }
                add(word, state)
            }
            for (word in knowledge.learning) add(word, KanjiState.LEARNING)
            for (word in knowledge.known) add(word, KanjiState.KNOWN)

            fun mapped(character: String): MappedKanji {
                val own = words[character].orEmpty()
                return MappedKanji(
                    character,
                    own.values.maxOrNull() ?: KanjiState.UNSEEN,
                    own.entries.sortedWith(
                        compareByDescending<Map.Entry<String, KanjiState>> { it.value }
                            .thenByDescending { knowledge.read[it.key]?.reads ?: 0 }
                            .thenBy { it.key.length },
                    ).take(WORDS).map { it.key },
                )
            }

            val listed = grades.mapTo(HashSet()) { it.first }
            val school = grades.groupBy({ it.second }, { mapped(it.first) }).toSortedMap().map { (grade, kanji) -> KanjiGroup(grade, kanji) }
            val others = words.keys.filter { it !in listed }.map(::mapped)
                .sortedWith(compareByDescending<MappedKanji> { it.state }.thenBy { it.character })
            return KanjiMap(school + listOfNotNull(KanjiGroup(null, others).takeIf { others.isNotEmpty() }))
        }
    }
}

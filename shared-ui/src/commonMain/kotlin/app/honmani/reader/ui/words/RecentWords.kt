package app.honmani.reader.ui.words

import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.lookup.JapaneseText

/** A single kana: a tap that missed the word, or a particle. */
internal fun isLooseKana(word: WordEntity): Boolean = word.expression.length == 1 && JapaneseText.isKana(word.expression[0])

/** The words looked up last, newest first. */
internal fun recentlyLookedUp(words: List<WordEntity>): List<WordEntity> = words
    .filter { it.lookupCount > 0 && !isLooseKana(it) }
    .sortedByDescending { it.lastLookedUpAt }
    .take(RECENT_WORDS)

private const val RECENT_WORDS = 12

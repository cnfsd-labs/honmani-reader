package app.honmani.reader.ui.words

import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.ReviewState
import app.honmani.reader.data.words.WordEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class WordKindTest {
    private val word = WordEntity(
        expression = "猫", reading = "ねこ", gloss = "", lookupCount = 1, firstLookedUpAt = 0, lastLookedUpAt = 0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0, rankKey = 0.0,
    )

    private fun kinds(word: WordEntity, card: ReviewCardEntity?, due: Boolean = false) = WordKind.entries.filter { it.has(word, card, due) }

    @Test
    fun eachWordIsFoundUnderWhatItIs() {
        val card = ReviewCardEntity(wordId = 1, due = 0, addedAt = 0)
        assertEquals(listOf(WordKind.NEW), kinds(word, null))
        assertEquals(listOf(WordKind.NEW, WordKind.STARRED), kinds(word.copy(starred = true), card.copy(state = ReviewState.NEW)))
        assertEquals(listOf(WordKind.DUE, WordKind.FORGOTTEN), kinds(word, card.copy(state = ReviewState.REVIEW, lapses = 3), due = true))
        assertEquals(listOf(WordKind.PAUSED), kinds(word, card.copy(state = ReviewState.SUSPENDED, lapses = 2)))
    }
}

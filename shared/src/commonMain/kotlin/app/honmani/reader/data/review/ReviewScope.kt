package app.honmani.reader.data.review

import app.honmani.reader.data.words.WordEntity

/** What a review session draws from (the chips on the Review card); [Due] by default. */
sealed interface ReviewScope {
    /** The cards due today, then new words up to the day's limit. */
    data object Due : ReviewScope

    /** The cards due today only: no new words are started. */
    data object DueOnly : ReviewScope

    /** Words that come up in the book being read. */
    data object ThisBook : ReviewScope

    /** Words that come up in a book of the library. */
    data class Book(val id: Long, val title: String) : ReviewScope

    /** The words of an Anki deck added to Honmani ([app.honmani.reader.data.decks.DeckStore]), new ones in its order. */
    data class Deck(val id: String, val name: String) : ReviewScope

    data object Starred : ReviewScope

    /** Every word in Learning. */
    data object AllLearning : ReviewScope
}

/** The cards of a scope: [due] today, and [more] that are new or would be reviewed early. [later]: new words the day's limit keeps for other days. */
data class ScopeCount(val due: Int, val more: Int, val later: Int = 0) {
    val total: Int get() = due + more
}

/** The words a session could take, read once to count several scopes ([ReviewSession.start]'s rule). */
class ReviewPool(
    private val due: List<WordEntity>,
    private val new: List<WordEntity>,
    private val ahead: List<WordEntity>,
    private val newLeft: Int,
    /** Words of decks that wait to be started, as they would be saved. */
    private val inDecks: List<WordEntity> = emptyList(),
) {
    /** [decks] and [early] as in [ReviewFilter]. */
    fun count(decks: Boolean = false, early: Boolean = true, accepts: (WordEntity) -> Boolean): ScopeCount {
        val fresh = new.count(accepts) + if (decks) inDecks.count(accepts) else 0
        val today = minOf(newLeft, fresh)
        return ScopeCount(due.count(accepts), today + if (early) ahead.count(accepts) else 0, later = fresh - today)
    }
}

/**
 * The words a scope other than [ReviewScope.Due] and [ReviewScope.DueOnly] takes ([accepts]), and how new cards are
 * ordered ([score] of a word by how it is written; null: as without a scope).
 */
class ReviewFilter(
    val score: ((String) -> Double)? = null,
    /** Words still waiting in an Anki deck are started too, if they are accepted. */
    val decks: Boolean = false,
    /** Learning words not due yet are reviewed early. */
    val early: Boolean = true,
    /** The id of the one deck whose waiting words are started; null: of any. */
    val deck: String? = null,
    val accepts: (WordEntity) -> Boolean,
)

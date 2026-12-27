package app.honmani.reader.ui.review

import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.data.review.ScopeCount

/** The chip chosen on the Review page, the library's books for "A book…", and what a tap on a chip does. */
class ReviewScopeChoice(
    val scope: ReviewScope = ReviewScope.Due,
    val books: List<BookEntity> = emptyList(),
    /** Reads the words once and counts any scope's cards; null: no counts. */
    val counter: (suspend () -> suspend (ReviewScope) -> ScopeCount)? = null,
    val onChange: (ReviewScope) -> Unit = {},
)

package app.honmani.reader.ui.review

/** What a review with nothing (more) to do offers next: back to reading. */
sealed interface ReadNext {
    /** The book read last, still being read. */
    data class Continue(val bookId: Long, val title: String) : ReadNext

    /** No book yet: the sample book, as the empty library offers. */
    data object Sample : ReadNext

    /** Books, none being read: the library. */
    data object Library : ReadNext
}

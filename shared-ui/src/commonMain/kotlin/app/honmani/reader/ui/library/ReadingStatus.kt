package app.honmani.reader.ui.library

/** Where the reader is with a book, for the library's quick filters. */
enum class ReadingStatus {
    NOT_STARTED,
    READING,
    FINISHED,
    ;

    companion object {
        /**
         * ttu's progress is where the last page starts, so a book read to the end stays just
         * below 100%; from [FINISHED_PROGRESS] on it counts as finished. Books can also be marked.
         */
        const val FINISHED_PROGRESS = 0.98f

        fun of(progress: Float, finishedAt: Long?): ReadingStatus = when {
            finishedAt != null || progress >= FINISHED_PROGRESS -> FINISHED
            progress > 0f -> READING
            else -> NOT_STARTED
        }
    }
}

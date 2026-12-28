package app.honmani.reader.data.library

/** The library's order. */
enum class LibrarySort {
    /** Last opened first, then last added: the order the database gives. */
    RECENT,

    /** Closest to a little above the reader's skill first, as "Books that fit you" in Progress. */
    BEST_FIT,
    EASIEST,
    HARDEST,
    TITLE,
    AUTHOR,

    /** Newest in the library first. */
    ADDED,
    ;

    companion object {
        fun fromName(name: String?): LibrarySort = entries.firstOrNull { it.name == name } ?: RECENT
    }
}

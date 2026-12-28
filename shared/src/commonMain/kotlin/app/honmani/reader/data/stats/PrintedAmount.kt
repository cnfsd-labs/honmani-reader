package app.honmani.reader.data.stats

import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Characters read as paper: what a Japanese paperback (文庫本) would hold them on. */
sealed interface PrintedAmount {
    data class Pages(val count: Int) : PrintedAmount

    /** [tenths]: 28 is 2.8 paperbacks. */
    data class Books(val tenths: Long) : PrintedAmount

    companion object {
        /** About 40 characters by 15 lines. */
        const val PAGE_CHARACTERS = 600
        const val BOOK_PAGES = 200

        /** Null for less than half a page. */
        fun of(characters: Long): PrintedAmount? {
            val pages = characters.toDouble() / PAGE_CHARACTERS
            return when {
                pages < 0.5 -> null
                pages.roundToInt() < BOOK_PAGES -> Pages(pages.roundToInt())
                else -> Books((pages / BOOK_PAGES * 10).roundToLong())
            }
        }
    }
}

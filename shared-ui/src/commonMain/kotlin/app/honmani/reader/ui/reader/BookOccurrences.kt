package app.honmani.reader.ui.reader

import androidx.compose.runtime.compositionLocalOf
import app.honmani.reader.data.difficulty.BookUses
import app.honmani.reader.lookup.LookupGroup

/**
 * The open book for the lookup panel's "N× in this book": how often a word occurs in it
 * ([count], null while unknown; see `BookWordCounts`) and the in-book search for the form it is
 * written in most, or its stem ([onSearch]).
 */
class BookOccurrences(
    val count: suspend (word: LookupGroup) -> BookUses?,
    val onSearch: (form: String) -> Unit,
)

/** The open book's counts; null (no book open, the setting off, the pop-up lookup) shows no line. */
val LocalBookOccurrences = compositionLocalOf<BookOccurrences?> { null }

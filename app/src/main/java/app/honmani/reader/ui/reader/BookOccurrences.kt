package app.honmani.reader.ui.reader

import androidx.compose.runtime.compositionLocalOf

/**
 * The open book for the lookup panel's "N× in this book": how often a word occurs in it
 * ([count], null while unknown; see `BookWordCounts`) and the in-book search for it ([onSearch]).
 */
class BookOccurrences(val count: suspend (expression: String) -> Int?, val onSearch: (expression: String) -> Unit)

/** The open book's counts; null (no book open, the setting off, the pop-up lookup) shows no line. */
val LocalBookOccurrences = compositionLocalOf<BookOccurrences?> { null }

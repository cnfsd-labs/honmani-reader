package app.honmani.reader.ui.search

import android.content.Intent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Requests that open a place in the app: the launcher's "Search" and "Review" shortcuts, the
 * widget's buttons, and links from the lookup window. The activity passes its intent on, and the
 * tabs open the place once they are on screen.
 */
class SearchRequests {
    private val requests = Channel<Unit>(Channel.CONFLATED)

    private val reviews = Channel<Unit>(Channel.CONFLATED)

    private val ankiSettings = Channel<Unit>(Channel.CONFLATED)

    private val dictionaries = Channel<Unit>(Channel.CONFLATED)

    private val books = Channel<Long>(Channel.CONFLATED)

    private val progress = Channel<Unit>(Channel.CONFLATED)

    val received: Flow<Unit> = requests.receiveAsFlow()

    val reviewReceived: Flow<Unit> = reviews.receiveAsFlow()

    /** "Open card settings" in the dialog about the reader's own note type (here or in the lookup window). */
    val ankiSettingsReceived: Flow<Unit> = ankiSettings.receiveAsFlow()

    /** "Open dictionaries" from the lookup window when no dictionaries are installed. */
    val dictionariesReceived: Flow<Unit> = dictionaries.receiveAsFlow()

    fun openDictionaries() {
        dictionaries.trySend(Unit)
    }

    /** The home-screen widget's "Continue reading": the book (its id) to open in the reader. */
    val bookReceived: Flow<Long> = books.receiveAsFlow()

    /** The home-screen widget's "Set a goal in Progress": the Progress tab, where the goal is set. */
    val progressReceived: Flow<Unit> = progress.receiveAsFlow()

    /** Takes [intent] if it is one of these requests; true if it was. */
    fun receive(intent: Intent?): Boolean {
        when (intent?.action) {
            ACTION_SEARCH -> requests.trySend(Unit)
            ACTION_REVIEW -> reviews.trySend(Unit)
            ACTION_ANKI_SETTINGS -> ankiSettings.trySend(Unit)
            ACTION_DICTIONARIES -> dictionaries.trySend(Unit)
            ACTION_PROGRESS -> progress.trySend(Unit)
            ACTION_OPEN_BOOK -> {
                // Reopened from the recent apps: the book was opened already.
                if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return true
                val id = intent.getLongExtra(EXTRA_BOOK_ID, -1L)
                if (id >= 0) books.trySend(id)
            }
            else -> return false
        }
        return true
    }

    companion object {
        const val ACTION_SEARCH = "app.honmani.reader.action.SEARCH"
        const val ACTION_REVIEW = "app.honmani.reader.action.REVIEW"
        const val ACTION_ANKI_SETTINGS = "app.honmani.reader.action.ANKI_SETTINGS"
        const val ACTION_DICTIONARIES = "app.honmani.reader.action.DICTIONARIES"
        const val ACTION_PROGRESS = "app.honmani.reader.action.PROGRESS"
        const val ACTION_OPEN_BOOK = "app.honmani.reader.action.OPEN_BOOK"
        const val EXTRA_BOOK_ID = "app.honmani.reader.extra.BOOK_ID"
    }
}

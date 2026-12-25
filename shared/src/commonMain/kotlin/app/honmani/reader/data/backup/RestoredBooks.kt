package app.honmani.reader.data.backup

import app.honmani.reader.data.readStored
import app.honmani.reader.data.writeTextAtomically
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A book from a backup that isn't in the library: its statistics and lookups are kept under [id],
 * a negative id no library book has, until a book with the same content hash ([key]) is added.
 * [details] is null for books the backup only knew by their statistics (removed from the library
 * before it was made); they wait for nothing, but keep their id so a second restore of the same
 * backup finds them.
 */
@Serializable
data class WaitingBook(val key: String, val id: Long, val details: BackupBookDetails? = null)

/**
 * A reading position from a backup, for ttu when the book next opens. [savedAt] (ms) is about when
 * it was read, so progress sync takes the server's position instead when that is newer.
 */
@Serializable
data class RestoredPosition(val characters: Long, val progress: Float, val savedAt: Long = 0)

/**
 * What a restore left to do once books are back: books waiting to be added again, and reading
 * positions to give ttu (which keeps its own) when each book opens. In app storage, as JSON.
 */
class RestoredBooks(private val file: File) {
    @Serializable
    private data class State(
        val waiting: List<WaitingBook> = emptyList(),
        val positions: Map<String, RestoredPosition> = emptyMap(),
    )

    private val lock = Any()
    private var loaded: State? = null
    @Volatile
    private var positionsKnownEmpty = false
    private val changes = MutableStateFlow(0)

    /** Reads the stored file once; call off the main thread so [hasPositions] is instant later. */
    fun preload() {
        synchronized(lock) { current() }
    }

    /** False when the file has already been loaded and holds no pending reading positions. */
    fun hasPositions(): Boolean = !positionsKnownEmpty

    /** Waiting books' difficulty by their [WaitingBook.id], for the skill until they are back. */
    val scores: Flow<Map<Long, Int>> = changes.map {
        synchronized(lock) { current() }.waiting
            .mapNotNull { book -> book.details?.score?.takeIf { it > 0 }?.let { book.id to it } }
            .toMap()
    }.flowOn(Dispatchers.IO)

    fun waiting(): List<WaitingBook> = synchronized(lock) { current().waiting }

    /**
     * Adds [books] to the waiting ones (replacing any with the same key). Throws if that can't be saved:
     * the transaction around it is then undone, so no statistics stay under ids no book is known by
     * (the next restore would give those ids to other books).
     */
    fun addWaiting(books: Collection<WaitingBook>) {
        if (books.isEmpty()) return
        val saved = update { state ->
            val keys = books.mapTo(HashSet()) { it.key }
            state.copy(waiting = state.waiting.filter { it.key !in keys } + books)
        }
        if (!saved) throw IOException("Could not write ${file.name}")
    }

    /** The waiting book with content hash [hash], still waiting; null if there is none. */
    fun find(hash: String): WaitingBook? =
        synchronized(lock) { current().waiting.firstOrNull { it.key == hash && it.details != null } }

    /** [book] is back in the library: it no longer waits. */
    fun remove(book: WaitingBook) {
        update { state -> state.copy(waiting = state.waiting - book) }
    }

    fun setPosition(hash: String, position: RestoredPosition) {
        update { it.copy(positions = it.positions + (hash to position)) }
    }

    /** Drops the position waiting for the book with content hash [hash] (the book was removed). */
    fun forgetPosition(hash: String) {
        update { state -> if (hash in state.positions) state.copy(positions = state.positions - hash) else state }
    }

    /** The position to give ttu for the book with content hash [hash], once. */
    fun takePosition(hash: String): RestoredPosition? {
        var taken: RestoredPosition? = null
        // Taken even if the file keeps it (full storage): else every open would jump back to it.
        update(evenIfUnsaved = true) { state ->
            taken = state.positions[hash]
            if (taken == null) state else state.copy(positions = state.positions - hash)
        }
        return taken
    }

    /** False if the change could not be written. */
    private fun update(evenIfUnsaved: Boolean = false, change: (State) -> State): Boolean {
        var saved = true
        val changed = synchronized(lock) {
            val before = current()
            val after = change(before)
            if (after == before) return@synchronized false
            // Memory follows the file: a change that could not be written (full storage) is dropped.
            saved = save(after)
            if (!saved && !evenIfUnsaved) return@synchronized false
            loaded = after
            positionsKnownEmpty = after.positions.isEmpty()
            true
        }
        if (changed) changes.update { it + 1 }
        return saved
    }

    /** Under [lock]. */
    private fun current(): State = loaded ?: load().also {
        loaded = it
        positionsKnownEmpty = it.positions.isEmpty()
    }

    private fun load(): State = readStored(file, State()) { json.decodeFromString(State.serializer(), it.readText()) }

    /** True if [state] is in the file. */
    private fun save(state: State): Boolean = try {
        writeTextAtomically(file, json.encodeToString(State.serializer(), state))
    } catch (e: IOException) {
        HonmaniLog.w("Honmani.files", "Could not write ${file.name}", e)
        false
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

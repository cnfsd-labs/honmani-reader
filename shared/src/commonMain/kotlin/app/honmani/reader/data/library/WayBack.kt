package app.honmani.reader.data.library

import app.honmani.reader.platform.KeyValueStore
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where the reader was before they jumped in a book (a search hit, the slider, a chapter): the way back to it stays until
 * they have read on at the new place, also after the book was closed. Of the last jump only, on this device.
 * All places are ttu's characters.
 */
class WayBack(private val store: KeyValueStore) {
    /** The reader was at [characters] of [total] in the book ttu calls [ttuId] and jumped to [landed]. */
    data class Place(val ttuId: Long, val characters: Long, val total: Long, val landed: Long)

    private val _place = MutableStateFlow(read())
    val place: StateFlow<Place?> = _place.asStateFlow()

    /** The book [ttuId] jumps [from] a place [to] another. A second jump before reading on keeps the first place: there the reader was reading. */
    fun jumped(ttuId: Long, from: Long, to: Long, total: Long) {
        val before = place.value?.takeIf { it.ttuId == ttuId && abs(from - it.landed) < READ_ON }
        val origin = before?.characters ?: from
        write(if (abs(origin - to) < near(total)) null else Place(ttuId, origin, total, to))
    }

    /** The way back to offer with the book [ttuId] open at [here]; null when there is none, or nothing to go back for. */
    fun from(ttuId: Long, here: Long): Place? =
        place.value?.takeIf { it.ttuId == ttuId && abs(here - it.characters) >= near(it.total) && abs(here - it.landed) < READ_ON }

    fun clear() = write(null)

    private fun write(place: Place?) {
        if (place == _place.value) return
        _place.value = place
        store.edit {
            if (place == null) remove(KEY) else putString(KEY, listOf(place.ttuId, place.characters, place.total, place.landed).joinToString(" "))
        }
    }

    private fun read(): Place? = store.getString(KEY, null)?.split(' ')?.mapNotNull(String::toLongOrNull)
        ?.takeIf { it.size == 4 }?.let { (ttuId, characters, total, landed) -> Place(ttuId, characters, total, landed) }

    companion object {
        /** Read this far from where a jump landed, the reader has settled there: some ten pages of a phone. */
        const val READ_ON = 3_000L

        /** Closer than this is the same place: about two pages, less in a short story, where they are half of it. */
        fun near(total: Long): Long = (total / 20).coerceIn(50, 500)

        private const val KEY = "jumped_from"
    }
}

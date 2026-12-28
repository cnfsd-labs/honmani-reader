package app.honmani.reader.data.manga

import app.honmani.reader.data.writeTextAtomically
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Where a chapter from a server is on the manga shelf. */
@Serializable
data class ServerChapter(
    val series: String,
    val chapter: String,
    /** The catalogue it came from, and its address there. */
    val catalog: Long = 0,
    val url: String = "",
    /** The place both sides were at last (see [MangaPositions]). */
    val place: Int = 0,
)

/** A series on a server whose new chapters come by themselves. */
@Serializable
data class FollowedSeries(val catalog: Long, val url: String, val title: String)

/** What was taken from the reader's manga servers, and what is to come; kept in [file]. */
class MangaServerNotes(private val file: File) {
    @Serializable
    data class Notes(
        /** The chapters downloaded, also those deleted since. */
        val taken: Map<String, ServerChapter> = emptyMap(),
        /** Not new: on the server when its series began to be followed, or a file that cannot be read. */
        val seen: Set<String> = emptySet(),
        val followed: List<FollowedSeries> = emptyList(),
    )

    private val _state = MutableStateFlow(read())
    val state: StateFlow<Notes> = _state.asStateFlow()

    @Synchronized
    fun change(transform: (Notes) -> Notes) {
        val next = transform(_state.value)
        if (next == _state.value) return
        _state.value = next
        if (!writeTextAtomically(file, json.encodeToString(Notes.serializer(), next))) HonmaniLog.w(TAG, "Could not save what came from servers")
    }

    private fun read(): Notes = try {
        if (file.isFile) json.decodeFromString(Notes.serializer(), file.readText()) else Notes()
    } catch (e: Exception) {
        HonmaniLog.w(TAG, "Could not read what came from servers", e)
        Notes()
    }

    private companion object {
        const val TAG = "Honmani.manga.servers"
        val json = Json { ignoreUnknownKeys = true }
    }
}

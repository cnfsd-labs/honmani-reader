package app.honmani.reader.data.manga

import app.honmani.reader.data.opds.OpdsClient
import app.honmani.reader.data.opds.OpdsException
import app.honmani.reader.data.opds.OpdsServer
import app.honmani.reader.data.sync.PartialMd5
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * The page a chapter is at on the server it came from, with the login the catalogue already has. A place is the page
 * counted from one, one more than the last page for a chapter read to its end, and 0 for one not begun.
 *
 * - Komga: a chapter's Readium progression (its own page address wants PATCH, which Java's client cannot send).
 * - Kavita: the KOReader sync it serves for the key in its catalogue's address; a chapter is known by its file.
 */
class MangaPositions(private val client: OpdsClient, private val device: String, private val deviceId: () -> String) {
    /** Whether the server the file at [url] came from keeps places. */
    fun supports(url: String): Boolean = KOMGA.containsMatchIn(url) || KAVITA.containsMatchIn(url)

    /** The place on the server; null if it does not know the chapter (any more). */
    suspend fun read(server: OpdsServer, url: String, file: File, pageCount: Int): Int? = try {
        KOMGA.find(url)?.let { match ->
            val (base, book) = match.destructured
            val progress = json(client.bytes(server, "$base/api/v1/books/$book", MAX_ANSWER))["readProgress"] as? JsonObject
            when {
                progress == null -> 0
                progress["completed"]?.jsonPrimitive?.booleanOrNull == true -> pageCount + 1
                else -> progress["page"]?.jsonPrimitive?.intOrNull ?: 0
            }
        } ?: kavita(server)?.let { base ->
            val id = withContext(Dispatchers.IO) { PartialMd5.of(file) }
            val place = json(client.bytes(server, "$base/syncs/progress/$id", MAX_ANSWER))["progress"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
            // The first page is where Kavita has every chapter nobody opened.
            if (place <= 1) 0 else place.coerceAtMost(pageCount + 1)
        }
    } catch (e: OpdsException) {
        if (e.reason == OpdsException.Reason.NOT_A_CATALOGUE) null else throw e
    }

    suspend fun write(server: OpdsServer, url: String, file: File, place: Int, pageCount: Int) {
        KOMGA.find(url)?.let { match ->
            val (base, book) = match.destructured
            if (place == 0) return client.delete(server, "$base/api/v1/books/$book/read-progress")
            val body = buildJsonObject {
                put("modified", Instant.now().toString())
                putJsonObject("device") {
                    put("id", deviceId())
                    put("name", device)
                }
                putJsonObject("locator") {
                    put("href", "")
                    put("type", "image/jpeg")
                    // The last page finishes it.
                    putJsonObject("locations") { put("position", place.coerceIn(1, pageCount)) }
                }
            }
            return client.put(server, "$base/api/v1/books/$book/progression", body.toString())
        }
        val base = kavita(server) ?: return
        val body = buildJsonObject {
            put("document", withContext(Dispatchers.IO) { PartialMd5.of(file) })
            put("progress", place.coerceAtLeast(1).toString())
            put("percentage", (place - 1).coerceAtLeast(0).toDouble() / pageCount.coerceAtLeast(1))
            put("device", device)
            put("device_id", deviceId())
        }
        client.put(server, "$base/syncs/progress", body.toString())
    }

    /** By the catalogue's address, as the key may have changed since the chapter was downloaded. */
    private fun kavita(server: OpdsServer): String? = KAVITA.find(server.url)?.let { "${it.groupValues[1]}/api/koreader/${it.groupValues[2]}" }

    private fun json(bytes: ByteArray): JsonObject = try {
        Json.parseToJsonElement(bytes.decodeToString()).jsonObject
    } catch (e: IllegalArgumentException) {
        throw OpdsException(OpdsException.Reason.NOT_A_CATALOGUE, "Not a place", e)
    }

    companion object {
        private const val MAX_ANSWER = 1 shl 20
        private val KOMGA = Regex("^(https?://.+)/opds/v[0-9.]+/books/([^/]+)/file(?:/|$)")
        private val KAVITA = Regex("^(https?://.+)/api/opds/([^/?]+)")

        /** [chapter]'s place on this device. */
        fun placeOf(chapter: MangaChapter): Int = when {
            chapter.status == MangaReadStatus.COMPLETED -> chapter.pageCount + 1
            chapter.status == MangaReadStatus.UNREAD && chapter.lastPage == 0 -> 0
            else -> chapter.lastPage + 1
        }

        /**
         * The place to go on from. What only one side changed since both were at [last] counts, also when it went back;
         * when both changed it, the one further on.
         */
        fun merged(here: Int, there: Int, last: Int): Int = when {
            there == last -> here
            here == last -> there
            else -> maxOf(here, there)
        }
    }
}

package app.honmani.reader.anki

import app.honmani.reader.data.TooLargeException
import app.honmani.reader.data.net.USER_AGENT
import app.honmani.reader.data.readBytesAtMost
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Talks to Anki Desktop via the AnkiConnect plugin (HTTP JSON-RPC v6 on loopback only).
 *
 * All operations degrade cleanly when Anki Desktop is closed or unreachable: queries return
 * `null` or empty collections instead of throwing. Only Honmani's own note types may be created
 * or updated; user custom note types are strictly read-only.
 */
class AnkiConnect(
    val host: String = DEFAULT_HOST,
    val port: Int = DEFAULT_PORT,
) : AnkiApi {
    init {
        require(host == DEFAULT_HOST || host.equals("localhost", ignoreCase = true)) {
            "AnkiConnect only allows loopback hosts ($DEFAULT_HOST or localhost), got: $host"
        }
        require(port in 1..65535) { "Invalid AnkiConnect port: $port" }
    }

    private val endpoint = "http://$host:$port"
    private val modelIdToName = ConcurrentHashMap<Long, String>()
    private val modelNameToId = ConcurrentHashMap<String, Long>()
    private val deckIdToName = ConcurrentHashMap<Long, String>()

    private data class RpcResponse(val ok: Boolean, val result: JsonElement? = null)

    /** True if AnkiConnect is reachable and speaks at least protocol version 6. */
    fun isAvailable(): Boolean {
        val response = invoke("version")
        return response.ok && (response.result?.jsonPrimitive?.intOrNull ?: 0) >= API_VERSION
    }

    override fun packageName(): String? = if (isAvailable()) PACKAGE_NAME else null

    override fun hasPermission(): Boolean = true

    override fun noteTypeExists(id: Long): Boolean {
        val names = fetchModelNames() ?: return false
        val name = modelIdToName[id] ?: return false
        return name in names
    }

    override fun noteTypes(): List<AnkiNoteTypeInfo> {
        val names = fetchModelNames() ?: return emptyList()
        return names.map { name ->
            val id = modelIdFor(name)
            AnkiNoteTypeInfo(id, name, fetchFieldNames(name))
        }
    }

    override fun findNoteType(name: String, fields: List<String>): Long? {
        val names = fetchModelNames() ?: return null
        for (modelName in names) {
            val sameName = modelName == name || modelName.startsWith("$name-")
            if (sameName && fetchFieldNames(modelName) == fields) {
                return modelIdFor(modelName)
            }
        }
        return null
    }

    override fun addNoteType(
        name: String,
        fields: List<String>,
        cardName: String,
        front: String,
        back: String,
        css: String,
    ): Long? {
        if (!isHonmaniModel(name)) return null
        val params = buildJsonObject {
            put("modelName", name)
            putJsonArray("inOrderFields") { fields.forEach { add(it) } }
            put("css", css)
            putJsonArray("cardTemplates") {
                add(
                    buildJsonObject {
                        put("Name", cardName)
                        put("Front", front)
                        put("Back", back)
                    },
                )
            }
        }
        val response = invoke("createModel", params)
        if (!response.ok) return null
        return modelIdFor(name)
    }

    override fun addField(noteType: Long, name: String): Boolean {
        val modelName = resolveModelName(noteType) ?: return false
        if (!isHonmaniModel(modelName)) return false
        val params = buildJsonObject {
            put("modelName", modelName)
            put("fieldName", name)
        }
        return invoke("modelFieldAdd", params).ok
    }

    override fun cardFront(noteType: Long): String? {
        val modelName = resolveModelName(noteType) ?: return null
        val response = invoke("modelTemplates", buildJsonObject { put("modelName", modelName) })
        if (!response.ok) return null
        val templates = response.result as? JsonObject ?: return null
        val first = templates.values.firstOrNull() as? JsonObject ?: return null
        return first["Front"]?.jsonPrimitive?.contentOrNull
    }

    override fun setCard(noteType: Long, cardName: String, front: String, back: String): Boolean {
        val modelName = resolveModelName(noteType) ?: return false
        if (!isHonmaniModel(modelName)) return false
        val params = buildJsonObject {
            putJsonObject("model") {
                put("name", modelName)
                putJsonObject("templates") {
                    putJsonObject(cardName) {
                        put("Front", front)
                        put("Back", back)
                    }
                }
            }
        }
        return invoke("updateModelTemplates", params).ok
    }

    override fun deck(name: String): Long? {
        val response = invoke("createDeck", buildJsonObject { put("deck", name) })
        if (!response.ok) return null
        val id = response.result?.jsonPrimitive?.longOrNull ?: return null
        deckIdToName[id] = name
        return id
    }

    override fun deckNames(): List<String> {
        val response = invoke("deckNames")
        if (!response.ok) return emptyList()
        return runCatching {
            response.result?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        }.getOrDefault(emptyList())
    }

    override fun findNote(noteType: Long, first: String, second: String): Long? {
        val modelName = resolveModelName(noteType) ?: return null
        val names = fetchFieldNames(modelName)
        if (names.isEmpty()) return null
        val query = "note:\"${escapeQuery(modelName)}\" \"${escapeQuery(names[0])}:${escapeQuery(AnkiCard.plainText(first))}\""
        val found = queryNotes(query) ?: return null
        return found.firstOrNull { it.fields.getOrNull(0) == first && it.fields.getOrNull(1) == second }?.id
    }

    override fun findNotes(noteType: Long, index: Int, value: String): List<AnkiNote> {
        val modelName = resolveModelName(noteType) ?: return emptyList()
        val fieldName = fetchFieldNames(modelName).getOrNull(index) ?: return emptyList()
        val query = "note:\"${escapeQuery(modelName)}\" \"${escapeQuery(fieldName)}:${escapeQuery(AnkiCard.plainText(value))}\""
        return queryNotes(query).orEmpty().filter { it.fields.getOrNull(index) == value }
    }

    override fun addNote(noteType: Long, deck: Long, fields: List<String>, tags: Set<String>): Long? {
        val modelName = resolveModelName(noteType) ?: return null
        val deckName = deckIdToName[deck] ?: return null
        val names = fetchFieldNames(modelName)
        if (names.isEmpty()) return null
        val params = buildJsonObject {
            putJsonObject("note") {
                put("deckName", deckName)
                put("modelName", modelName)
                putJsonObject("fields") {
                    names.forEachIndexed { i, fieldName ->
                        put(fieldName, fields.getOrElse(i) { "" })
                    }
                }
                putJsonObject("options") {
                    put("allowDuplicate", true)
                }
                putJsonArray("tags") {
                    tags.forEach { add(it) }
                }
            }
        }
        val response = invoke("addNote", params)
        if (!response.ok) return null
        return response.result?.jsonPrimitive?.longOrNull
    }

    override fun deleteNote(note: Long): Boolean =
        invoke("deleteNotes", buildJsonObject { putJsonArray("notes") { add(note) } }).ok

    override fun addSound(file: File, preferredName: String): String? {
        val stored = storeMedia(file, preferredName) ?: return null
        return "[sound:$stored]"
    }

    override fun addImage(file: File, preferredName: String): String? {
        val stored = storeMedia(file, preferredName) ?: return null
        return "<img src=\"$stored\">"
    }

    override fun existingNotes(ids: Collection<Long>): Set<Long>? {
        val unique = ids.distinct()
        if (unique.isEmpty()) return emptySet()
        val found = LinkedHashSet<Long>()
        for (chunk in unique.chunked(NOTE_CHUNK)) {
            val response = invoke("notesInfo", buildJsonObject {
                putJsonArray("notes") { chunk.forEach { add(it) } }
            })
            if (!response.ok) return null
            val array = runCatching { response.result?.jsonArray }.getOrNull() ?: return null
            for (element in array) {
                val id = (element as? JsonObject)?.get("noteId")?.jsonPrimitive?.longOrNull
                if (id != null) found += id
            }
        }
        return found
    }

    override fun notes(noteType: Long): List<AnkiNote>? {
        val modelName = resolveModelName(noteType) ?: return null
        return queryNotes("note:\"${escapeQuery(modelName)}\"")
    }

    override fun deckNotes(deck: String): List<AnkiNote>? =
        queryNotes("deck:\"${escapeQuery(deck)}\"")

    override fun deckNoteIds(deck: String, search: String): Set<Long>? =
        findNoteIds("deck:\"${escapeQuery(deck)}\" $search")?.toSet()

    override fun fieldNames(noteType: Long): List<String> {
        val modelName = resolveModelName(noteType) ?: return emptyList()
        return fetchFieldNames(modelName)
    }

    private fun storeMedia(file: File, preferredName: String): String? {
        if (!file.isFile) return null
        val bytes = try {
            file.readBytes()
        } catch (_: IOException) {
            return null
        }
        val filename = if ('.' in preferredName || file.extension.isEmpty()) {
            preferredName
        } else {
            "$preferredName.${file.extension}"
        }
        val params = buildJsonObject {
            put("filename", filename)
            put("data", Base64.getEncoder().encodeToString(bytes))
        }
        val response = invoke("storeMediaFile", params)
        if (!response.ok) return null
        return response.result?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotEmpty() } ?: filename
    }

    private fun fetchModelNames(): List<String>? {
        val response = invoke("modelNames")
        if (!response.ok) return null
        val names = runCatching {
            response.result?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }
        }.getOrNull() ?: return null
        names.forEach { modelIdFor(it) }
        return names
    }

    private fun fetchFieldNames(modelName: String): List<String> {
        val response = invoke("modelFieldNames", buildJsonObject { put("modelName", modelName) })
        if (!response.ok) return emptyList()
        return runCatching {
            response.result?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun findNoteIds(query: String): List<Long>? {
        val response = invoke("findNotes", buildJsonObject { put("query", query) })
        if (!response.ok) return null
        return runCatching { response.result?.jsonArray?.mapNotNull { it.jsonPrimitive.longOrNull } }.getOrNull()
    }

    private fun queryNotes(query: String): List<AnkiNote>? {
        val ids = findNoteIds(query) ?: return null
        if (ids.isEmpty()) return emptyList()
        val notes = ArrayList<AnkiNote>(ids.size)
        for (chunk in ids.chunked(NOTE_CHUNK)) {
            val infoResponse = invoke("notesInfo", buildJsonObject {
                putJsonArray("notes") { chunk.forEach { add(it) } }
            })
            if (!infoResponse.ok) return null
            val array = runCatching { infoResponse.result?.jsonArray }.getOrNull() ?: return null
            for (element in array) {
                val obj = element as? JsonObject ?: continue
                val id = obj["noteId"]?.jsonPrimitive?.longOrNull ?: continue
                val modelName = obj["modelName"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fieldsObj = obj["fields"] as? JsonObject ?: continue
                val ordered = fieldsObj.entries.mapNotNull { (_, v) ->
                    val fieldObj = v as? JsonObject ?: return@mapNotNull null
                    val order = fieldObj["order"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE
                    val value = fieldObj["value"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    order to value
                }.sortedBy { it.first }.map { it.second }
                notes += AnkiNote(id, modelIdFor(modelName), ordered)
            }
        }
        return notes
    }

    private fun resolveModelName(noteType: Long): String? {
        modelIdToName[noteType]?.let { return it }
        fetchModelNames()
        return modelIdToName[noteType]
    }

    private fun modelIdFor(name: String): Long {
        modelNameToId[name]?.let { return it }
        val id = when (name) {
            AnkiCard.NOTE_TYPE -> AnkiCard.MODEL.id
            SentenceCard.NOTE_TYPE -> SentenceCard.MODEL.id
            else -> stableId("model:$name")
        }
        modelNameToId[name] = id
        modelIdToName[id] = name
        return id
    }

    private fun isHonmaniModel(name: String): Boolean =
        name == AnkiCard.NOTE_TYPE || name.startsWith("${AnkiCard.NOTE_TYPE}-") ||
            name == SentenceCard.NOTE_TYPE || name.startsWith("${SentenceCard.NOTE_TYPE}-")

    private fun escapeQuery(text: String): String =
        text.replace("\\", "\\\\").replace("\"", "\\\"").replace("*", "\\*").replace("_", "\\_")

    private fun invoke(action: String, params: JsonObject? = null): RpcResponse {
        val payload = buildJsonObject {
            put("action", action)
            put("version", API_VERSION)
            if (params != null) put("params", params)
        }.toString()
        val connection = try {
            URL(endpoint).openConnection() as HttpURLConnection
        } catch (_: IOException) {
            return RpcResponse(ok = false)
        }
        return try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) return RpcResponse(ok = false)
            val body = connection.inputStream.use { it.readBytesAtMost(MAX_RESPONSE_BYTES).toString(Charsets.UTF_8) }
            val json = Json.parseToJsonElement(body).jsonObject
            val error = json["error"]
            if (error != null && error !is JsonNull) return RpcResponse(ok = false)
            RpcResponse(ok = true, result = json["result"])
        } catch (_: IOException) {
            RpcResponse(ok = false)
        } catch (_: TooLargeException) {
            RpcResponse(ok = false)
        } catch (_: SerializationException) {
            RpcResponse(ok = false)
        } catch (_: IllegalArgumentException) {
            RpcResponse(ok = false)
        } finally {
            connection.disconnect()
        }
    }

    private fun stableId(key: String): Long {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray(Charsets.UTF_8))
        val hash = digest.take(8).fold(0L) { acc, byte -> (acc shl 8) or (byte.toLong() and 0xFF) } and Long.MAX_VALUE
        return if (hash == 0L) 1L else hash
    }

    companion object {
        const val DEFAULT_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 8765
        const val API_VERSION = 6
        const val PACKAGE_NAME = "anki-connect"
        const val CONNECT_TIMEOUT_MS = 1_500
        const val READ_TIMEOUT_MS = 5_000
        private const val NOTE_CHUNK = 100
        private const val MAX_RESPONSE_BYTES = 16 * 1024 * 1024
    }
}

package app.honmani.reader.anki

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AnkiConnectTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var server: FakeAnkiConnectServer
    private lateinit var client: AnkiConnect

    @Before
    fun setUp() {
        server = FakeAnkiConnectServer()
        server.start()
        client = AnkiConnect(port = server.port)
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonLoopbackHost() {
        AnkiConnect(host = "192.168.1.5", port = 8765)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsExternalHostname() {
        AnkiConnect(host = "example.com", port = 8765)
    }

    @Test
    fun acceptsLocalhostAndLoopback() {
        val local = AnkiConnect(host = "localhost", port = server.port)
        assertTrue(local.isAvailable())
        assertTrue(client.isAvailable())
        assertEquals(AnkiConnect.PACKAGE_NAME, client.packageName())
        assertTrue(client.hasPermission())
    }

    @Test
    fun offlineServerDegradesCleanlyWithoutCrashing() {
        server.close()
        assertFalse(client.isAvailable())
        assertNull(client.packageName())
        assertEquals(emptyList<String>(), client.deckNames())
        assertEquals(emptyList<AnkiNoteTypeInfo>(), client.noteTypes())
        assertNull(client.deck("Honmani"))
        assertNull(client.existingNotes(listOf(1L, 2L)))
        assertNull(client.notes(AnkiCard.MODEL.id))
        assertNull(client.deckNotes("Honmani"))
    }

    @Test
    fun createsDecksListsModelsAndAddsHonmaniNoteWithMedia() {
        val deckId = client.deck("Japanese::Honmani")
        assertNotNull(deckId)
        assertTrue("Japanese::Honmani" in client.deckNames())

        val modelId = client.addNoteType(
            name = AnkiCard.NOTE_TYPE,
            fields = AnkiCard.FIELDS,
            cardName = AnkiCard.CARD_NAME,
            front = AnkiCard.FRONT,
            back = AnkiCard.BACK,
            css = AnkiCard.CSS,
        )
        assertNotNull(modelId)
        assertTrue(client.noteTypeExists(modelId!!))
        assertEquals(modelId, client.findNoteType(AnkiCard.MODEL))
        assertEquals(AnkiCard.FIELDS, client.fieldNames(modelId))

        val soundFile = folder.newFile("word.mp3").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val soundRef = client.addSound(soundFile, "honmani_word")
        assertEquals("[sound:honmani_word.mp3]", soundRef)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), server.media["honmani_word.mp3"])

        val imageFile = folder.newFile("panel.png").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
        val imageRef = client.addImage(imageFile, "honmani_panel")
        assertEquals("<img src=\"honmani_panel.png\">", imageRef)
        assertArrayEquals(byteArrayOf(9, 8, 7, 6), server.media["honmani_panel.png"])

        val content = CardContent(
            expression = "猫",
            reading = "ねこ",
            senses = listOf(listOf("cat")),
            sentence = "猫が鳴いた。",
            surfaceStart = 0,
            surfaceEnd = 1,
            pictureFile = imageFile,
        )
        val fields = AnkiCard.fields(content, wordAudio = soundRef!!, picture = imageRef!!)
        val noteId = client.addNote(modelId, deckId!!, fields, setOf(AnkiCard.TAG))
        assertNotNull(noteId)

        // Duplicate detection via findNote & existingNotes.
        assertEquals(noteId, client.findNote(modelId, fields[0], fields[1]))
        assertEquals(setOf(noteId!!), client.existingNotes(listOf(noteId, 999_999L)))
        assertEquals(1, client.notes(modelId)?.size)
        assertEquals(1, client.deckNotes("Japanese::Honmani")?.size)
        assertEquals(imageRef, client.notes(modelId)?.single()?.fields?.get(AnkiCard.FIELDS.indexOf(AnkiCard.PICTURE)))
    }

    @Test
    fun neverCreatesOrModifiesCustomUserNoteTypes_andMapsLapisJpmnGenericPresets() {
        val lapisFields = listOf(
            "Expression", "ExpressionFurigana", "ExpressionReading", "ExpressionAudio",
            "MainDefinition", "Sentence", "SentenceFurigana", "SentenceAudio", "Picture",
            "Frequency", "MiscInfo",
        )
        val jpmnFields = listOf(
            "Word", "WordReading", "WordReadingHiragana", "WordAudio",
            "PrimaryDefinition", "Sentence", "SentenceReading", "SentenceAudio", "Picture",
            "Frequency",
        )
        val genericFields = listOf("Word", "Reading", "Meaning", "Sentence", "Picture")
        server.models["Lapis"] = lapisFields.toMutableList()
        server.models["JP Mining Note"] = jpmnFields.toMutableList()
        server.models["MyVocab"] = genericFields.toMutableList()

        val types = client.noteTypes()
        val lapis = types.first { it.name == "Lapis" }
        val jpmn = types.first { it.name == "JP Mining Note" }
        val generic = types.first { it.name == "MyVocab" }

        // Preset detection maps Picture on Lapis, JPMN, and generic note types.
        val lapisGuess = MappingPresets.detect(lapis.fields)
        assertEquals(PresetName.LAPIS, lapisGuess.preset)
        assertEquals(CardSource.PICTURE, lapisGuess.mapping.sources["Picture"])

        val jpmnGuess = MappingPresets.detect(jpmn.fields)
        assertEquals(PresetName.JPMN, jpmnGuess.preset)
        assertEquals(CardSource.PICTURE, jpmnGuess.mapping.sources["Picture"])

        val genericGuess = MappingPresets.detect(generic.fields)
        assertNull(genericGuess.preset)
        assertEquals(CardSource.PICTURE, genericGuess.mapping.sources["Picture"])

        // Strictly read-only for non-Honmani note types.
        assertNull(client.addNoteType("Lapis", lapisFields, "Card 1", "", "", ""))
        assertFalse(client.addField(lapis.id, "ExtraField"))
        assertFalse(client.setCard(lapis.id, "Card 1", "Front", "Back"))
        assertFalse("modelFieldAdd" in server.actionsSeen)
        assertFalse("updateModelTemplates" in server.actionsSeen)

        // Adding a note to a custom user note type works without modifying its schema.
        val deckId = client.deck("Mining")!!
        val content = CardContent(
            expression = "犬",
            reading = "いぬ",
            senses = listOf(listOf("dog")),
            sentence = "犬が走る。",
            surfaceStart = 0,
            surfaceEnd = 1,
        )
        val fields = lapisGuess.mapping.fill(lapis.fields, content, "[sound:w.mp3]", "", "<img src=\"p.png\">")
        val noteId = client.addNote(lapis.id, deckId, fields, setOf("honmani"))
        assertNotNull(noteId)
        val found = client.findNotes(lapis.id, 0, "犬")
        assertEquals(1, found.size)
        assertEquals("<img src=\"p.png\">", found.single().fields[lapis.fields.indexOf("Picture")])
    }

    /** Minimal in-process HTTP server speaking AnkiConnect v6 JSON-RPC over loopback. */
    private class FakeAnkiConnectServer : AutoCloseable {
        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val port: Int get() = socket.localPort

        private val nextId = AtomicLong(1000L)
        val decks = LinkedHashMap<String, Long>().apply { put("Default", 1L) }
        val models = LinkedHashMap<String, MutableList<String>>()
        val media = LinkedHashMap<String, ByteArray>()
        val actionsSeen = CopyOnWriteArrayList<String>()

        private data class StoredNote(
            val id: Long,
            val deckName: String,
            val modelName: String,
            val fields: List<Pair<String, String>>,
        )

        private val notes = ArrayList<StoredNote>()

        @Volatile
        private var running = true
        private var worker: Thread? = null

        fun start() {
            worker = thread(isDaemon = true, name = "fake-ankiconnect") {
                while (running) {
                    val client = try {
                        socket.accept()
                    } catch (_: SocketException) {
                        break
                    }
                    if (!running) {
                        try { client.close() } catch (_: Exception) {}
                        break
                    }
                    try {
                        handle(client)
                    } catch (_: Exception) {
                        // Ignore transient client errors in test server.
                    } finally {
                        try { client.close() } catch (_: Exception) {}
                    }
                }
            }
        }

        private fun handle(client: java.net.Socket) {
            val input = BufferedInputStream(client.getInputStream())
            val headerBytes = ByteArrayOutputStream()
            var prev = -1
            var crlfCount = 0
            while (true) {
                val b = input.read()
                if (b < 0) return
                headerBytes.write(b)
                if (b == '\n'.code && prev == '\r'.code) {
                    crlfCount++
                    if (crlfCount == 2) break
                } else if (b != '\r'.code) {
                    crlfCount = 0
                }
                prev = b
            }
            val headers = headerBytes.toString(Charsets.UTF_8.name())
            val contentLength = headers.lineSequence()
                .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
            val bodyBytes = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(bodyBytes, offset, contentLength - offset)
                if (read < 0) break
                offset += read
            }
            val req = Json.parseToJsonElement(bodyBytes.decodeToString()).jsonObject
            val action = req["action"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val params = req["params"] as? JsonObject ?: JsonObject(emptyMap())
            actionsSeen += action

            val (result, error) = synchronized(this) { dispatch(action, params) }
            val responseBody = buildJsonObject {
                put("result", result)
                if (error == null) put("error", JsonNull) else put("error", error)
            }.toString().toByteArray(Charsets.UTF_8)

            val out = client.getOutputStream()
            val status = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${responseBody.size}\r\nConnection: close\r\n\r\n"
            out.write(status.toByteArray(Charsets.US_ASCII))
            out.write(responseBody)
            out.flush()
        }

        private fun dispatch(action: String, params: JsonObject): Pair<JsonElement, String?> = when (action) {
            "version" -> JsonPrimitive(6) to null
            "deckNames" -> buildJsonArray { decks.keys.forEach { add(it) } } to null
            "createDeck" -> {
                val name = params["deck"]!!.jsonPrimitive.content
                val id = decks.getOrPut(name) { nextId.incrementAndGet() }
                JsonPrimitive(id) to null
            }
            "modelNames" -> buildJsonArray { models.keys.forEach { add(it) } } to null
            "modelFieldNames" -> {
                val name = params["modelName"]!!.jsonPrimitive.content
                val fields = models[name] ?: return JsonNull to "model not found"
                buildJsonArray { fields.forEach { add(it) } } to null
            }
            "createModel" -> {
                val name = params["modelName"]!!.jsonPrimitive.content
                val fields = params["inOrderFields"]!!.jsonArray.map { it.jsonPrimitive.content }
                models[name] = fields.toMutableList()
                buildJsonObject { put("name", name); put("id", nextId.incrementAndGet()) } to null
            }
            "storeMediaFile" -> {
                val filename = params["filename"]!!.jsonPrimitive.content
                val data = Base64.getDecoder().decode(params["data"]!!.jsonPrimitive.content)
                media[filename] = data
                JsonPrimitive(filename) to null
            }
            "addNote" -> {
                val note = params["note"]!!.jsonObject
                val deckName = note["deckName"]!!.jsonPrimitive.content
                val modelName = note["modelName"]!!.jsonPrimitive.content
                val modelFields = models[modelName] ?: return JsonNull to "model not found"
                val fieldMap = note["fields"]!!.jsonObject
                val ordered = modelFields.map { field -> field to (fieldMap[field]?.jsonPrimitive?.contentOrNull.orEmpty()) }
                val id = nextId.incrementAndGet()
                notes += StoredNote(id, deckName, modelName, ordered)
                JsonPrimitive(id) to null
            }
            "findNotes" -> {
                val query = params["query"]!!.jsonPrimitive.content
                val matched = notes.filter { note -> matchesQuery(note, query) }.map { it.id }
                buildJsonArray { matched.forEach { add(it) } } to null
            }
            "notesInfo" -> {
                val ids = params["notes"]!!.jsonArray.map { it.jsonPrimitive.long }
                buildJsonArray {
                    for (id in ids) {
                        val note = notes.firstOrNull { it.id == id }
                        if (note == null) {
                            add(buildJsonObject {})
                        } else {
                            add(
                                buildJsonObject {
                                    put("noteId", note.id)
                                    put("modelName", note.modelName)
                                    putJsonObject("fields") {
                                        note.fields.forEachIndexed { i, (fieldName, value) ->
                                            putJsonObject(fieldName) {
                                                put("value", value)
                                                put("order", i)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                } to null
            }
            else -> JsonNull to "unsupported action: $action"
        }

        private fun matchesQuery(note: StoredNote, query: String): Boolean {
            if (query.startsWith("deck:\"")) {
                val deck = query.removePrefix("deck:\"").substringBefore("\"")
                return note.deckName == deck || note.deckName.startsWith("$deck::")
            }
            if (query.startsWith("note:\"")) {
                val model = query.removePrefix("note:\"").substringBefore("\"")
                if (note.modelName != model) return false
                val rest = query.substringAfter("note:\"$model\"").trim()
                if (rest.isEmpty()) return true
                val inner = rest.removePrefix("\"").removeSuffix("\"")
                val fieldName = inner.substringBefore(':')
                val wanted = inner.substringAfter(':')
                val actual = note.fields.firstOrNull { it.first == fieldName }?.second ?: return false
                return AnkiCard.plainText(actual) == wanted
            }
            return true
        }

        override fun close() {
            running = false
            try { socket.close() } catch (_: Exception) {}
            worker?.join(5_000)
        }
    }
}

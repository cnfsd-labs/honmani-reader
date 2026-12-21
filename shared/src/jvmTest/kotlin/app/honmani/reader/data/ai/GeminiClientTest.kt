package app.honmani.reader.data.ai

import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiClientTest {

    private lateinit var server: FakeGeminiServer
    private lateinit var store: InMemoryKeyValueStore
    private lateinit var settings: AiSettings
    private lateinit var networkLog: NetworkLog
    private lateinit var client: GeminiClient

    @Before
    fun setUp() {
        server = FakeGeminiServer()
        server.start()
        store = InMemoryKeyValueStore()
        settings = AiSettings(store, FakeCipher())
        networkLog = NetworkLog()
        client = GeminiClient(
            settings = settings,
            baseUrl = "http://127.0.0.1:${server.port}",
            allowHttp = true,
            networkLog = networkLog,
        )
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun disabledSettingsMakeZeroRequests() = runBlocking {
        settings.setApiKey("AIzaSecretKey")
        // enabled defaults to false

        val result = client.explainSentence(AiSentenceContext("テスト。"))
        assertEquals(AiResult.Failure(AiError.Disabled), result)
        assertTrue(server.requests.isEmpty())
        assertTrue(networkLog.entries().isEmpty())

        val vision = client.readMangaBubble(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))
        assertEquals(AiResult.Failure(AiError.Disabled), vision)
        assertTrue(server.requests.isEmpty())

        val test = client.testConnection()
        assertEquals(AiResult.Failure(AiError.Disabled), test)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun missingKeyReturnsMissingKeyWithoutRequest() = runBlocking {
        settings.setEnabled(true)

        val result = client.testConnection()
        assertEquals(AiResult.Failure(AiError.MissingKey), result)
        assertTrue(server.requests.isEmpty())
        assertTrue(networkLog.entries().isEmpty())
    }

    @Test
    fun refusesPlainHttpWhenAllowHttpIsFalse() = runBlocking {
        settings.setEnabled(true)
        settings.setApiKey("AIzaSecretKey")
        val strictClient = GeminiClient(
            settings = settings,
            baseUrl = "http://127.0.0.1:${server.port}",
            allowHttp = false,
            networkLog = networkLog,
        )

        val result = strictClient.testConnection()
        assertTrue(result is AiResult.Failure && result.error is AiError.Network)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun sendsApiKeyOnlyInHeaderAndLogsWithoutLeakingKey() = runBlocking {
        val secretKey = "AIzaVerySecretKey987"
        settings.setEnabled(true)
        settings.setApiKey(secretKey)
        server.nextStatus = 200
        server.nextBody = validResponse("OK")

        val result = client.testConnection()
        assertEquals(AiResult.Success("OK"), result)

        val req = server.requests.single()
        assertEquals("POST", req.method)
        assertEquals("/v1beta/models/${AiSettings.DEFAULT_MODEL}:generateContent", req.path)
        assertFalse("URL must not contain API key", req.path.contains(secretKey))
        assertFalse("URL must not contain query string", req.path.contains("?key="))
        assertEquals(secretKey, req.headers["x-goog-api-key"])

        val payload = Json.parseToJsonElement(req.body).jsonObject
        val text = payload["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0]
            .jsonObject["text"]!!.jsonPrimitive.content
        assertEquals("Reply with OK.", text)
        assertEquals(256, payload["generationConfig"]!!.jsonObject["maxOutputTokens"]!!.jsonPrimitive.intOrNull)

        val logEntry = networkLog.entries().single()
        assertEquals(NetworkPurpose.AI_EXPLAIN, logEntry.purpose)
        assertEquals(200, logEntry.status)
        assertFalse("Network log must not leak API key", logEntry.line().contains(secretKey))
    }

    @Test
    fun explainSentenceSendsBoundedContextQuestionAndHistory() = runBlocking {
        settings.setEnabled(true)
        settings.setApiKey("AIzaSecretKey")
        server.nextBody = validResponse("Part 1. ", "Part 2.")

        val context = AiSentenceContext(
            selectedSentence = "本を読んでいます。",
            beforeSentences = listOf("too-old", "b1", "b2", "b3"),
            afterSentences = listOf("a1", "a2", "a3", "too-far"),
            targetWord = "読む",
        )
        val history = listOf(
            AiTurn("user", "What is the verb tense?"),
            AiTurn("model", "It is progressive (ている)."),
        )
        val result = client.explainSentence(
            context = context,
            userQuestion = "Is it polite?",
            history = history,
        )
        assertEquals(AiResult.Success("Part 1. Part 2."), result)

        val body = Json.parseToJsonElement(server.requests.single().body).jsonObject
        assertNotNull(body["system_instruction"])
        val contents = body["contents"]!!.jsonArray
        assertEquals(listOf("user", "model", "user"), contents.map { it.jsonObject["role"]!!.jsonPrimitive.content })

        val firstText = contents[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(firstText.contains("本を読んでいます。"))
        assertTrue(firstText.contains("b1") && firstText.contains("b3"))
        assertFalse("Dropped distant before sentence", firstText.contains("too-old"))
        assertTrue(firstText.contains("a1") && firstText.contains("a3"))
        assertFalse("Dropped distant after sentence", firstText.contains("too-far"))
        assertTrue(firstText.contains("読む"))

        fun texts(index: Int) = contents[index].jsonObject["parts"]!!.jsonArray.map { it.jsonObject["text"]!!.jsonPrimitive.content }
        assertEquals("What is the verb tense?", texts(0).last())
        assertEquals(listOf("It is progressive (ている)."), texts(1))
        assertEquals(listOf("Is it polite?"), texts(2))
    }

    @Test
    fun speakersAlternateHoweverALongChatIsCut() = runBlocking {
        settings.setEnabled(true)
        settings.setApiKey("AIzaSecretKey")
        val chat = (1..7).flatMap { listOf(AiTurn("user", "q$it"), AiTurn("model", "a$it")) }
        for (history in listOf(chat, chat.drop(1), chat.dropLast(1))) {
            client.explainSentence(AiSentenceContext("猫。"), userQuestion = "last", history = history)
            val roles = Json.parseToJsonElement(server.requests.last().body).jsonObject["contents"]!!.jsonArray
                .map { it.jsonObject["role"]!!.jsonPrimitive.content }
            assertEquals("user", roles.first())
            assertEquals("user", roles.last())
            assertTrue(roles.zipWithNext().all { (a, b) -> a != b })
        }
    }

    @Test
    fun thinkingIsNotPartOfTheAnswerAndAMistypedKeyIsNamed() = runBlocking {
        settings.setEnabled(true)
        settings.setApiKey("AIzaSecretKey")
        server.nextBody = """{"candidates":[{"content":{"parts":[{"text":"Hmm…","thought":true},{"text":"A cat."}]}}]}"""
        assertEquals(AiResult.Success("A cat."), client.explainSentence(AiSentenceContext("猫。")))

        server.nextBody = """{"candidates":[{"content":{},"finishReason":"MAX_TOKENS"}]}"""
        assertTrue(client.testConnection() is AiResult.Success)

        server.nextStatus = 400
        server.nextBody = """{"error":{"message":"API key not valid.","details":[{"reason":"API_KEY_INVALID"}]}}"""
        assertEquals(AiResult.Failure(AiError.Unauthorized), client.testConnection())
    }

    @Test
    fun readMangaBubbleSendsInlineJpegBase64() = runBlocking {
        settings.setEnabled(true)
        settings.setApiKey("AIzaSecretKey")
        server.nextBody = validResponse("おはよう！")

        val empty = client.readMangaBubble(byteArrayOf())
        assertEquals(AiResult.Failure(AiError.InvalidResponse), empty)
        assertTrue(server.requests.isEmpty())

        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x01, 0x02)
        val result = client.readMangaBubble(fakeJpeg)
        assertEquals(AiResult.Success("おはよう！"), result)

        val body = Json.parseToJsonElement(server.requests.single().body).jsonObject
        val parts = body["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray
        val inlineData = parts[1].jsonObject["inline_data"]!!.jsonObject
        assertEquals("image/jpeg", inlineData["mime_type"]!!.jsonPrimitive.content)
        assertEquals(Base64.getEncoder().encodeToString(fakeJpeg), inlineData["data"]!!.jsonPrimitive.content)
    }

    @Test
    fun mapsHttpErrorsAndBlockedOrInvalidResponses() = runBlocking {
        val secretKey = "AIzaEchoTestKey"
        settings.setEnabled(true)
        settings.setApiKey(secretKey)

        server.nextStatus = 401
        server.nextBody = """{"error":{"message":"Invalid key"}}"""
        assertEquals(AiResult.Failure(AiError.Unauthorized), client.testConnection())

        server.nextStatus = 403
        server.nextBody = """{"error":{"message":"API has not been enabled","status":"PERMISSION_DENIED","details":[{"reason":"SERVICE_DISABLED"}]}}"""
        assertEquals(AiResult.Failure(AiError.ApiNotEnabled), client.testConnection())

        server.nextStatus = 403
        server.nextBody = """{"error":{"message":"Generative Language API has not been used in project 123"}}"""
        assertEquals(AiResult.Failure(AiError.ApiNotEnabled), client.testConnection())

        server.nextStatus = 403
        server.nextBody = """{"error":{"message":"Caller does not have permission"}}"""
        assertEquals(AiResult.Failure(AiError.Unauthorized), client.testConnection())

        server.nextStatus = 429
        server.nextBody = """{"error":{"message":"Quota exceeded"}}"""
        assertEquals(AiResult.Failure(AiError.RateLimited), client.testConnection())

        server.nextStatus = 500
        server.nextBody = """{"error":{"message":"Oops $secretKey"}}"""
        val serverFailure = client.testConnection() as AiResult.Failure
        val serverError = serverFailure.error as AiError.Server
        assertEquals(500, serverError.status)
        assertFalse(serverError.message.contains(secretKey))

        server.nextStatus = 200
        server.nextBody = """{"candidates":[]}"""
        // Key and model work, which is all the test is about; an explanation needs text.
        assertEquals(AiResult.Success(""), client.testConnection())
        val context = AiSentenceContext(selectedSentence = "今日は。", beforeSentences = emptyList(), afterSentences = emptyList(), targetWord = "今日")
        assertEquals(AiResult.Failure(AiError.EmptyOrBlocked), client.explainSentence(context))

        server.nextStatus = 200
        server.nextBody = """{"promptFeedback":{"blockReason":"SAFETY"}}"""
        assertEquals(AiResult.Failure(AiError.EmptyOrBlocked), client.explainSentence(context))

        server.nextStatus = 200
        server.nextBody = "{not json"
        assertEquals(AiResult.Failure(AiError.InvalidResponse), client.testConnection())

        server.nextStatus = 200
        server.nextBody = "x".repeat(GeminiClient.MAX_RESPONSE_BYTES + 10)
        assertEquals(AiResult.Failure(AiError.InvalidResponse), client.testConnection())
    }

    private fun validResponse(vararg parts: String): String {
        val partsJson = parts.joinToString(",") { text -> """{"text":"$text"}""" }
        return """{"candidates":[{"content":{"role":"model","parts":[$partsJson]},"finishReason":"STOP"}]}"""
    }

    private data class RecordedRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private class FakeGeminiServer : AutoCloseable {
        private val socket = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
        val port: Int get() = socket.localPort
        val requests = CopyOnWriteArrayList<RecordedRequest>()

        @Volatile var nextStatus: Int = 200
        @Volatile var nextBody: String = "{}"
        @Volatile private var running = true
        private var acceptThread: Thread? = null

        fun start() {
            acceptThread = thread(isDaemon = true, name = "fake-gemini-server") {
                while (running) {
                    val client = try {
                        socket.accept()
                    } catch (_: SocketException) {
                        break
                    }
                    client.use {
                        try {
                            handle(it)
                        } catch (_: java.io.IOException) {
                            // Client closed early after rejecting an oversized response.
                        }
                    }
                }
            }
        }

        private fun handle(client: java.net.Socket) {
            val input = BufferedInputStream(client.getInputStream())
            val requestLine = readLine(input) ?: return
            val lineParts = requestLine.split(' ')
            val method = lineParts.getOrNull(0).orEmpty()
            val path = lineParts.getOrNull(1).orEmpty()

            val headers = LinkedHashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val bodyBytes = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(bodyBytes, offset, contentLength - offset)
                if (read < 0) break
                offset += read
            }

            requests += RecordedRequest(
                method = method,
                path = path,
                headers = headers,
                body = String(bodyBytes, 0, offset, Charsets.UTF_8),
            )

            val responseBytes = nextBody.toByteArray(Charsets.UTF_8)
            val status = nextStatus
            val output = client.getOutputStream()
            val head = "HTTP/1.1 $status OK\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${responseBytes.size}\r\n" +
                "Connection: close\r\n\r\n"
            output.write(head.toByteArray(Charsets.US_ASCII))
            output.write(responseBytes)
            output.flush()
        }

        private fun readLine(input: BufferedInputStream): String? {
            val buf = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b < 0) return if (buf.size() == 0) null else buf.toString(Charsets.ISO_8859_1.name())
                if (b == '\n'.code) break
                if (b != '\r'.code) buf.write(b)
            }
            return buf.toString(Charsets.ISO_8859_1.name())
        }

        override fun close() {
            running = false
            socket.close()
            acceptThread?.join(2000)
        }
    }
}

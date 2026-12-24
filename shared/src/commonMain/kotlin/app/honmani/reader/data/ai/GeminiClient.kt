package app.honmani.reader.data.ai

import app.honmani.reader.data.TooLargeException
import app.honmani.reader.data.net.USER_AGENT
import app.honmani.reader.data.readBytesAtMost
import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One conversational turn sent to or received from the explanation endpoint. */
data class AiTurn(
    val role: String,
    val text: String,
)

/** Outcome of an AI request. */
sealed class AiResult {
    data class Success(val text: String) : AiResult()
    data class Failure(val error: AiError) : AiResult()
}

/** [error] for callers that take a failed [kotlin.Result]. */
class AiVisionException(val error: AiError) : IOException("AI Vision: $error")

/** Structured failure reasons returned by [GeminiClient]. */
sealed class AiError {
    data object Disabled : AiError()
    data object MissingKey : AiError()
    data object Unauthorized : AiError()
    data object ApiNotEnabled : AiError()
    data object RateLimited : AiError()
    data class Network(val message: String) : AiError()
    data class Server(val status: Int, val message: String) : AiError()
    data object EmptyOrBlocked : AiError()
    data object InvalidResponse : AiError()
}

/**
 * Minimal REST client for the optional BYOK Gemini endpoint.
 *
 * Security invariants:
 * - Returns [AiError.Disabled] without opening a socket when [AiSettings.enabled] is `false`.
 * - Sends the API key exclusively in the `x-goog-api-key` header, never as a URL query parameter.
 * - Disables redirects so the key header is never forwarded to another host.
 * - Requires HTTPS unless [allowHttp] is explicitly enabled for local tests.
 * - Caps response bodies at [MAX_RESPONSE_BYTES] (256 KB).
 */
class GeminiClient(
    private val settings: AiSettings,
    baseUrl: String = DEFAULT_BASE_URL,
    private val allowHttp: Boolean = false,
    private val networkLog: NetworkLog = NetworkLog.shared,
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
) {
    private val normalizedBaseUrl: String = baseUrl.trim().trimEnd('/')

    /**
     * Explains [context] for a Japanese learner, optionally answering [userQuestion] and
     * continuing prior [history] turns. Always bounds [context] via [AiContextBuilder].
     */
    suspend fun explainSentence(
        context: AiSentenceContext,
        userQuestion: String? = null,
        history: List<AiTurn> = emptyList(),
    ): AiResult {
        val bounded = AiContextBuilder.build(
            selectedSentence = context.selectedSentence,
            beforeSentences = context.beforeSentences,
            afterSentences = context.afterSentences,
            targetWord = context.targetWord,
        )
        if (bounded.selectedSentence.isEmpty()) {
            return AiResult.Failure(AiError.InvalidResponse)
        }

        val cleanQuestion = userQuestion?.trim()?.take(MAX_QUESTION_CHARS)?.ifEmpty { null }
        val cleanHistory = history
            .mapNotNull { turn ->
                val text = turn.text.trim().take(MAX_HISTORY_TURN_CHARS)
                if (text.isEmpty()) return@mapNotNull null
                val role = if (turn.role == ROLE_MODEL) ROLE_MODEL else ROLE_USER
                AiTurn(role, text)
            }
            .takeLast(MAX_HISTORY_TURNS)

        val contextPrompt = buildString {
            if (bounded.beforeSentences.isNotEmpty()) {
                appendLine("Before:")
                bounded.beforeSentences.forEach { appendLine(it) }
                appendLine()
            }
            appendLine("Selected:")
            appendLine(bounded.selectedSentence)
            if (bounded.afterSentences.isNotEmpty()) {
                appendLine()
                appendLine("After:")
                bounded.afterSentences.forEach { appendLine(it) }
            }
            if (bounded.targetWord != null) {
                appendLine()
                append("Focus word: ").appendLine(bounded.targetWord)
            }
            if (cleanQuestion != null && cleanHistory.isEmpty()) {
                appendLine()
                append("Question: ").append(cleanQuestion)
            }
        }.trim()

        val turns = buildList {
            add(AiTurn(ROLE_USER, contextPrompt))
            addAll(cleanHistory)
            if (cleanQuestion != null && cleanHistory.isNotEmpty()) add(AiTurn(ROLE_USER, cleanQuestion))
        }

        // Thinking counts towards maxOutputTokens, so the limits leave room for more than the answer.
        val payload = GenerateContentRequest(
            systemInstruction = ContentDto(
                parts = listOf(PartDto(text = EXPLAIN_SYSTEM_INSTRUCTION)),
            ),
            contents = alternating(turns),
            generationConfig = GenerationConfigDto(
                temperature = 0.3,
                maxOutputTokens = 4096,
            ),
        )
        return postGenerateContent(payload)
    }

    /** Sends a JPEG crop of a manga speech bubble and asks only for the exact Japanese text. */
    suspend fun readMangaBubble(jpegBytes: ByteArray): AiResult {
        if (!settings.enabled.value) return AiResult.Failure(AiError.Disabled)
        if (settings.resolveApiKey()?.trim().isNullOrEmpty()) return AiResult.Failure(AiError.MissingKey)
        if (jpegBytes.isEmpty() || jpegBytes.size > MAX_IMAGE_BYTES) return AiResult.Failure(AiError.InvalidResponse)

        val encoded = Base64.getEncoder().encodeToString(jpegBytes)
        val payload = GenerateContentRequest(
            contents = listOf(
                ContentDto(
                    role = ROLE_USER,
                    parts = listOf(
                        PartDto(text = MANGA_BUBBLE_PROMPT),
                        PartDto(
                            inlineData = InlineDataDto(
                                mimeType = MIME_JPEG,
                                data = encoded,
                            ),
                        ),
                    ),
                ),
            ),
            generationConfig = GenerationConfigDto(
                temperature = 0.0,
                maxOutputTokens = 2048,
            ),
        )
        return postGenerateContent(payload)
    }

    /** Lightweight connectivity and key verification request. */
    suspend fun testConnection(): AiResult {
        val payload = GenerateContentRequest(
            contents = listOf(
                ContentDto(
                    role = ROLE_USER,
                    parts = listOf(PartDto(text = TEST_PROMPT)),
                ),
            ),
            generationConfig = GenerationConfigDto(
                temperature = 0.0,
                maxOutputTokens = 256,
            ),
        )
        val result = postGenerateContent(payload)
        // An answer without text (a model that spent it all on thinking) still proves key and model work.
        return if (result == AiResult.Failure(AiError.EmptyOrBlocked)) AiResult.Success("") else result
    }

    /** One message per speaker in turn: the API rejects two of the same role in a row. */
    private fun alternating(turns: List<AiTurn>): List<ContentDto> {
        val merged = ArrayList<ContentDto>()
        for (turn in turns) {
            val part = PartDto(text = turn.text)
            val last = merged.lastOrNull()
            if (last?.role == turn.role) {
                merged[merged.lastIndex] = last.copy(parts = last.parts + part)
            } else {
                merged.add(ContentDto(role = turn.role, parts = listOf(part)))
            }
        }
        return merged
    }

    private suspend fun postGenerateContent(payload: GenerateContentRequest): AiResult {
        if (!settings.enabled.value) return AiResult.Failure(AiError.Disabled)
        val apiKey = settings.resolveApiKey()?.trim()?.ifEmpty { null }
            ?: return AiResult.Failure(AiError.MissingKey)

        if (!isValidBaseUrl(normalizedBaseUrl, allowHttp)) {
            return AiResult.Failure(AiError.Network("HTTPS endpoint required"))
        }

        val model = AiSettings.sanitizeModel(settings.model.value)
        val sanitizedUrl = "$normalizedBaseUrl/v1beta/models/$model:generateContent"
        val bodyBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)

        return withContext(Dispatchers.IO) {
            val connection = try {
                URL(sanitizedUrl).openConnection() as HttpURLConnection
            } catch (e: IOException) {
                networkLog.failed(NetworkPurpose.AI_EXPLAIN, sanitizedUrl, e)
                return@withContext AiResult.Failure(AiError.Network(networkMessage(e, apiKey)))
            }

            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.instanceFollowRedirects = false
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.setRequestProperty(API_KEY_HEADER, apiKey)
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")

                connection.outputStream.use { it.write(bodyBytes) }

                val status = connection.responseCode
                networkLog.answered(
                    purpose = NetworkPurpose.AI_EXPLAIN,
                    url = sanitizedUrl,
                    status = status,
                    bytes = connection.contentLengthLong,
                )

                if (status !in 200..299) {
                    val errorBody = try {
                        connection.errorStream
                            ?.use { it.readBytesAtMost(MAX_ERROR_BYTES).toString(Charsets.UTF_8) }
                            .orEmpty()
                    } catch (e: TooLargeException) {
                        ""
                    }
                    return@withContext AiResult.Failure(mapHttpError(status, errorBody, apiKey))
                }

                val responseText = connection.inputStream.use {
                    it.readBytesAtMost(MAX_RESPONSE_BYTES).toString(Charsets.UTF_8)
                }
                parseSuccessResponse(responseText)
            } catch (e: TooLargeException) {
                AiResult.Failure(AiError.InvalidResponse)
            } catch (e: IOException) {
                networkLog.failed(NetworkPurpose.AI_EXPLAIN, sanitizedUrl, e)
                AiResult.Failure(AiError.Network(networkMessage(e, apiKey)))
            } catch (e: SerializationException) {
                AiResult.Failure(AiError.InvalidResponse)
            } catch (e: IllegalArgumentException) {
                AiResult.Failure(AiError.InvalidResponse)
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun parseSuccessResponse(responseText: String): AiResult {
        val response = json.decodeFromString<GenerateContentResponse>(responseText)
        if (response.promptFeedback?.blockReason != null) {
            return AiResult.Failure(AiError.EmptyOrBlocked)
        }
        val candidate = response.candidates.firstOrNull()
            ?: return AiResult.Failure(AiError.EmptyOrBlocked)
        val combined = candidate.content?.parts
            ?.filterNot { it.thought }
            ?.mapNotNull { it.text }
            ?.joinToString(separator = "")
            ?.trim()
            .orEmpty()
        if (combined.isEmpty()) {
            return AiResult.Failure(AiError.EmptyOrBlocked)
        }
        return AiResult.Success(combined)
    }

    private fun mapHttpError(status: Int, errorBody: String, apiKey: String): AiError = when (status) {
        // A mistyped key is a 400 here, with this reason in the body.
        400 -> if ("API_KEY_INVALID" in errorBody) {
            AiError.Unauthorized
        } else {
            AiError.Server(status, extractErrorMessage(errorBody, apiKey))
        }
        401 -> AiError.Unauthorized
        403 -> if (isApiNotEnabled(errorBody)) AiError.ApiNotEnabled else AiError.Unauthorized
        429 -> AiError.RateLimited
        else -> AiError.Server(status, extractErrorMessage(errorBody, apiKey))
    }

    private fun isApiNotEnabled(errorBody: String): Boolean =
        "SERVICE_DISABLED" in errorBody ||
            errorBody.contains("not been used in project", ignoreCase = true) ||
            errorBody.contains("API has not been enabled", ignoreCase = true)

    private fun extractErrorMessage(errorBody: String, apiKey: String): String {
        if (errorBody.isBlank()) return ""
        val raw = try {
            json.decodeFromString<ErrorEnvelopeDto>(errorBody).error?.message.orEmpty()
        } catch (e: SerializationException) {
            ""
        } catch (e: IllegalArgumentException) {
            ""
        }
        return scrubKey(raw, apiKey).take(MAX_ERROR_DETAIL_CHARS)
    }

    private fun networkMessage(error: IOException, apiKey: String): String =
        scrubKey(error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName, apiKey)

    private fun scrubKey(text: String, apiKey: String): String =
        if (apiKey.isNotEmpty()) text.replace(apiKey, "[redacted]") else text

    private fun isValidBaseUrl(url: String, allowHttp: Boolean): Boolean {
        if (url.isEmpty() || '?' in url || '#' in url) return false
        return url.startsWith("https://", ignoreCase = true) ||
            (allowHttp && url.startsWith("http://", ignoreCase = true))
    }

    @Serializable
    private data class GenerateContentRequest(
        @SerialName("system_instruction") val systemInstruction: ContentDto? = null,
        val contents: List<ContentDto>,
        val generationConfig: GenerationConfigDto? = null,
    )

    @Serializable
    private data class ContentDto(
        val role: String? = null,
        val parts: List<PartDto> = emptyList(),
    )

    @Serializable
    private data class PartDto(
        val text: String? = null,
        @SerialName("inline_data") val inlineData: InlineDataDto? = null,
        /** The model's reasoning, not part of the answer. */
        val thought: Boolean = false,
    )

    @Serializable
    private data class InlineDataDto(
        @SerialName("mime_type") val mimeType: String,
        val data: String,
    )

    @Serializable
    private data class GenerationConfigDto(
        val temperature: Double? = null,
        val maxOutputTokens: Int? = null,
    )

    @Serializable
    private data class GenerateContentResponse(
        val candidates: List<CandidateDto> = emptyList(),
        val promptFeedback: PromptFeedbackDto? = null,
    )

    @Serializable
    private data class PromptFeedbackDto(
        val blockReason: String? = null,
    )

    @Serializable
    private data class CandidateDto(
        val content: ContentDto? = null,
        val finishReason: String? = null,
    )

    @Serializable
    private data class ErrorEnvelopeDto(
        val error: ErrorBodyDto? = null,
    )

    @Serializable
    private data class ErrorBodyDto(
        val message: String? = null,
        val status: String? = null,
    )

    companion object {
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com"
        const val API_KEY_HEADER = "x-goog-api-key"
        const val DEFAULT_CONNECT_TIMEOUT_MS = 15_000
        const val DEFAULT_READ_TIMEOUT_MS = 30_000
        const val MAX_RESPONSE_BYTES = 256 * 1024
        const val MAX_ERROR_BYTES = 64 * 1024
        const val MAX_IMAGE_BYTES = 2 * 1024 * 1024
        const val MAX_QUESTION_CHARS = 500
        const val MAX_HISTORY_TURNS = 8
        const val MAX_HISTORY_TURN_CHARS = 1_500
        private const val MAX_ERROR_DETAIL_CHARS = 300

        const val ROLE_USER = "user"
        const val ROLE_MODEL = "model"
        private const val MIME_JPEG = "image/jpeg"
        private const val TEST_PROMPT = "Reply with OK."

        private const val EXPLAIN_SYSTEM_INSTRUCTION =
            "You are a concise Japanese reading tutor. Explain the meaning of the selected " +
                "sentence naturally in English, break down key grammar, particles, contractions, " +
                "and conjugations (keeping Japanese words/forms intact), and note any nuance " +
                "from the surrounding sentences when helpful. Keep explanations brief, clear, " +
                "and easy to read on a mobile screen using short headings or bullet points."

        private const val MANGA_BUBBLE_PROMPT =
            "Transcribe only the exact Japanese text visible in this manga speech bubble. " +
                "Do not translate, explain, romanize, or add any commentary."

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }
    }
}

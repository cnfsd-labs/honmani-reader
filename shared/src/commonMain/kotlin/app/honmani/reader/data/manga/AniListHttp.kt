package app.honmani.reader.data.manga

import app.honmani.reader.data.net.USER_AGENT
import app.honmani.reader.data.readBytesAtMost
import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.text.Normalizer
import java.util.Locale
import kotlinx.serialization.json.JsonObject

/** The server asked for a pause of [seconds]. */
class ServerBusyException(val seconds: Long) : IOException("Too many requests")

/** AniList no longer takes the sign-in: it ended, or the reader took it back there. */
class SignInEndedException : IOException("The sign-in was refused")

/** Requests to AniList (https://docs.anilist.co), and only ever to it: a redirect elsewhere is not followed. */
internal class AniListHttp(
    private val purpose: NetworkPurpose,
    private val networkLog: NetworkLog,
    private val api: String = API,
) {
    /** Asks the API [query]; with the reader's [token] if it is about their list. */
    fun ask(query: String, variables: JsonObject, token: String? = null): String {
        val body = JsonObject(mapOf("query" to kotlinx.serialization.json.JsonPrimitive(query), "variables" to variables)).toString()
        return request(api, MAX_ANSWER_BYTES) {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            outputStream.use { it.write(body.toByteArray()) }
        }.decodeToString()
    }

    fun request(url: String, maxBytes: Int, prepare: HttpURLConnection.() -> Unit = {}): ByteArray {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            val status = try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.prepare()
                connection.responseCode
            } catch (e: IOException) {
                networkLog.failed(purpose, url, e)
                throw e
            }
            networkLog.answered(purpose, url, status, connection.contentLengthLong)
            if (status == 429) throw ServerBusyException(connection.getHeaderField("Retry-After")?.toLongOrNull() ?: 60)
            // A wrong or old token is a 400 or 401 "Invalid token"; 403 means the whole API is switched off for a while.
            if (status == HttpURLConnection.HTTP_UNAUTHORIZED) throw SignInEndedException()
            if (status != HttpURLConnection.HTTP_OK) {
                val answer = connection.errorStream?.use { runCatching { it.readBytesAtMost(MAX_ANSWER_BYTES).decodeToString() }.getOrNull() }.orEmpty()
                if (status == HttpURLConnection.HTTP_BAD_REQUEST && "invalid token" in answer.lowercase(Locale.ROOT)) throw SignInEndedException()
                throw IOException("The server answered $status")
            }
            return connection.inputStream.use { it.readBytesAtMost(maxBytes) }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val API = "https://graphql.anilist.co"
        private const val MAX_ANSWER_BYTES = 512 * 1024
        private const val TIMEOUT_MS = 15_000
        private val BRACKETED = Regex("""\([^)]*\)|\[[^\]]*\]|【[^】]*】""")

        /** [title] as letters and digits only, and without a note in brackets such as a scan group's or "(Raw)". */
        fun plain(title: String): String {
            val text = Normalizer.normalize(title, Normalizer.Form.NFKC)
            fun letters(of: String) = of.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
            return letters(text.replace(BRACKETED, " ")).ifEmpty { letters(text) }
        }
    }
}

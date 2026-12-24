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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Where [MangaCoverFinder] looks for covers; a fake stands in for it in tests. */
interface MangaCoverSource {
    /** The address of the cover of the manga called [title], null if none has that title. */
    suspend fun find(title: String): String?

    suspend fun download(url: String): ByteArray
}

/** The server asked for a pause of [seconds]. */
class CoverServerBusyException(val seconds: Long) : IOException("Too many requests")

/**
 * Looks for covers on AniList (https://docs.anilist.co), without a login. A request holds the title and nothing else
 * about the reader. Entries AniList marks as adult and novels are left out.
 */
class AniListCovers(private val networkLog: NetworkLog = NetworkLog.shared) : MangaCoverSource {

    override suspend fun find(title: String): String? = withContext(Dispatchers.IO) {
        val request = buildJsonObject {
            put("query", QUERY)
            putJsonObject("variables") { put("search", title) }
        }.toString()
        val answer = request(API, MAX_ANSWER_BYTES) {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            outputStream.use { it.write(request.toByteArray()) }
        }
        coverIn(answer.decodeToString(), title)
    }

    override suspend fun download(url: String): ByteArray = withContext(Dispatchers.IO) {
        if (!isCoverAddress(url)) throw IOException("Not an AniList address")
        request(url, MangaArchive.MAX_PAGE_BYTES) {}
    }

    private fun request(url: String, maxBytes: Int, prepare: HttpURLConnection.() -> Unit): ByteArray {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            val status = try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                // Only ever to AniList itself.
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.prepare()
                connection.responseCode
            } catch (e: IOException) {
                networkLog.failed(NetworkPurpose.MANGA_COVERS, url, e)
                throw e
            }
            networkLog.answered(NetworkPurpose.MANGA_COVERS, url, status, connection.contentLengthLong)
            if (status == 429) throw CoverServerBusyException(connection.getHeaderField("Retry-After")?.toLongOrNull() ?: 60)
            if (status != HttpURLConnection.HTTP_OK) throw IOException("The server answered $status")
            return connection.inputStream.use { it.readBytesAtMost(maxBytes) }
        } finally {
            connection.disconnect()
        }
    }

    @Serializable
    private data class Answer(val data: Data? = null)

    @Serializable
    private data class Data(val Page: Page? = null)

    @Serializable
    private data class Page(val media: List<Media> = emptyList())

    @Serializable
    private data class Media(
        val title: Title? = null,
        val synonyms: List<String?>? = null,
        val isAdult: Boolean? = null,
        val coverImage: Cover? = null,
    )

    @Serializable
    private data class Title(val romaji: String? = null, val english: String? = null, val native: String? = null)

    @Serializable
    private data class Cover(val extraLarge: String? = null, val large: String? = null)

    companion object {
        const val API = "https://graphql.anilist.co"
        private const val MAX_ANSWER_BYTES = 512 * 1024
        private const val TIMEOUT_MS = 15_000
        private const val QUERY =
            "query(\$search:String){Page(perPage:10){media(search:\$search,type:MANGA,isAdult:false,format_not_in:[NOVEL])" +
                "{title{romaji english native}synonyms isAdult coverImage{extraLarge large}}}}"
        private val json = Json { ignoreUnknownKeys = true }
        private val BRACKETED = Regex("""\([^)]*\)|\[[^\]]*\]|【[^】]*】""")

        /**
         * The cover in AniList's [answer] for [title]. Only an entry of that very title counts: the search also brings
         * sequels and spin-offs, and a wrong cover is worse than the first page.
         */
        internal fun coverIn(answer: String, title: String): String? {
            val wanted = plain(title).ifEmpty { return null }
            val media = try {
                json.decodeFromString(Answer.serializer(), answer).data?.Page?.media
            } catch (e: SerializationException) {
                throw IOException("Unreadable answer", e)
            } ?: throw IOException("Unreadable answer")
            val fitting = media.filter { it.isAdult != true && it.coverImage != null }
            val found = fitting.firstOrNull { entry ->
                listOf(entry.title?.native, entry.title?.romaji, entry.title?.english).any { it != null && plain(it) == wanted }
            } ?: fitting.firstOrNull { entry -> entry.synonyms.orEmpty().any { it != null && plain(it) == wanted } }
            return (found?.coverImage?.extraLarge ?: found?.coverImage?.large)?.takeIf(::isCoverAddress)
        }

        internal fun isCoverAddress(url: String): Boolean {
            val uri = runCatching { URI(url) }.getOrNull() ?: return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            return uri.scheme == "https" && (host == "anilist.co" || host.endsWith(".anilist.co"))
        }

        /** Letters and digits only, and without a note in brackets such as a scan group's or "(Raw)". */
        private fun plain(title: String): String {
            val text = Normalizer.normalize(title, Normalizer.Form.NFKC)
            fun letters(of: String) = of.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
            return letters(text.replace(BRACKETED, " ")).ifEmpty { letters(text) }
        }
    }
}

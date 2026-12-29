package app.honmani.reader.data.manga

import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import java.io.IOException
import java.net.URI
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Where [MangaCoverFinder] looks for covers; a fake stands in for it in tests. */
interface MangaCoverSource {
    /** The address of the cover of the manga called [title], null if none has that title. */
    suspend fun find(title: String): String?

    suspend fun download(url: String): ByteArray
}

/**
 * Looks for covers on AniList (https://docs.anilist.co), without a login. A request holds the title and nothing else
 * about the reader. Entries AniList marks as adult and novels are left out.
 */
class AniListCovers(networkLog: NetworkLog = NetworkLog.shared) : MangaCoverSource {

    private val http = AniListHttp(NetworkPurpose.MANGA_COVERS, networkLog)

    override suspend fun find(title: String): String? = withContext(Dispatchers.IO) {
        coverIn(http.ask(QUERY, buildJsonObject { put("search", title) }), title)
    }

    override suspend fun download(url: String): ByteArray = withContext(Dispatchers.IO) {
        if (!isCoverAddress(url)) throw IOException("Not an AniList address")
        http.request(url, MangaArchive.MAX_PAGE_BYTES)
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
        private const val QUERY =
            "query(\$search:String){Page(perPage:10){media(search:\$search,type:MANGA,isAdult:false,format_not_in:[NOVEL])" +
                "{title{romaji english native}synonyms isAdult coverImage{extraLarge large}}}}"
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * The cover in AniList's [answer] for [title]. Only an entry of that very title counts: the search also brings
         * sequels and spin-offs, and a wrong cover is worse than the first page.
         */
        internal fun coverIn(answer: String, title: String): String? {
            val wanted = AniListHttp.plain(title).ifEmpty { return null }
            val media = try {
                json.decodeFromString(Answer.serializer(), answer).data?.Page?.media
            } catch (e: SerializationException) {
                throw IOException("Unreadable answer", e)
            } ?: throw IOException("Unreadable answer")
            val fitting = media.filter { it.isAdult != true && it.coverImage != null }
            val found = fitting.firstOrNull { entry ->
                listOf(entry.title?.native, entry.title?.romaji, entry.title?.english).any { it != null && AniListHttp.plain(it) == wanted }
            } ?: fitting.firstOrNull { entry -> entry.synonyms.orEmpty().any { it != null && AniListHttp.plain(it) == wanted } }
            return (found?.coverImage?.extraLarge ?: found?.coverImage?.large)?.takeIf(::isCoverAddress)
        }

        internal fun isCoverAddress(url: String): Boolean {
            val uri = runCatching { URI(url) }.getOrNull() ?: return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            return uri.scheme == "https" && (host == "anilist.co" || host.endsWith(".anilist.co"))
        }
    }
}

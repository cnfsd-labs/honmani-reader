package app.honmani.reader.data.manga

import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** How far a manga was read, in whole chapters and volumes. */
@Serializable
data class MangaMark(val chapter: Int = 0, val volume: Int = 0) {
    /** Whether this says something [other] does not know yet. */
    fun isAheadOf(other: MangaMark): Boolean = chapter > other.chapter || volume > other.volume

    fun furthest(other: MangaMark) = MangaMark(maxOf(chapter, other.chapter), maxOf(volume, other.volume))
}

/** A manga as the tracking service knows it. */
data class TrackerManga(
    val id: Int,
    val title: String,
    /** The title in Japanese, if it is another one. */
    val native: String? = null,
    val year: Int? = null,
    val chapters: Int? = null,
    val synonyms: List<String> = emptyList(),
    val english: String? = null,
)

/** What the reader's own list says about one manga; [status] is null if it is not on it. */
data class TrackerEntry(val status: String?, val mark: MangaMark, val chapters: Int?, val volumes: Int?)

/** A list of read manga online; a fake stands in for it in tests. */
interface MangaTracker {
    /** The reader's name there; [SignInEndedException] if [token] is not taken. */
    suspend fun name(token: String): String

    suspend fun search(title: String): List<TrackerManga>

    suspend fun entry(token: String, id: Int): TrackerEntry

    /** Sets the [status], and the numbers of [mark] that are not 0. */
    suspend fun save(token: String, id: Int, mark: MangaMark, status: String)
}

/** AniList as the [MangaTracker]. Titles are searched without the token; entries marked as adult and novels are left out. */
class AniListTracker(networkLog: NetworkLog = NetworkLog.shared, api: String = AniListHttp.API) : MangaTracker {
    private val http = AniListHttp(NetworkPurpose.MANGA_TRACKING, networkLog, api)

    override suspend fun name(token: String): String =
        ask(Answer.serializer(ViewerData.serializer()), "query{Viewer{name}}", token = token).Viewer?.name ?: throw IOException("Unreadable answer")

    override suspend fun search(title: String): List<TrackerManga> {
        val page = ask(Answer.serializer(SearchData.serializer()), SEARCH, buildJsonObject { put("search", title) }).Page
        return page?.media.orEmpty().filter { it.isAdult != true }.mapNotNull { media ->
            val names = media.title ?: return@mapNotNull null
            val main = names.romaji ?: names.english ?: names.native ?: return@mapNotNull null
            TrackerManga(media.id, main, names.native?.takeIf { it != main }, media.startDate?.year, media.chapters, media.synonyms.orEmpty().filterNotNull(), names.english)
        }
    }

    override suspend fun entry(token: String, id: Int): TrackerEntry {
        val media = ask(Answer.serializer(MediaData.serializer()), ENTRY, buildJsonObject { put("id", id) }, token).Media ?: throw IOException("Unreadable answer")
        val own = media.mediaListEntry
        return TrackerEntry(own?.status, MangaMark(own?.progress ?: 0, own?.progressVolumes ?: 0), media.chapters, media.volumes)
    }

    override suspend fun save(token: String, id: Int, mark: MangaMark, status: String) {
        val variables = buildJsonObject {
            put("id", id)
            put("status", status)
            if (mark.chapter > 0) put("chapter", mark.chapter)
            if (mark.volume > 0) put("volume", mark.volume)
        }
        ask(Answer.serializer(SavedData.serializer()), SAVE, variables, token).SaveMediaListEntry ?: throw IOException("Unreadable answer")
    }

    private suspend fun <T> ask(answer: DeserializationStrategy<Answer<T>>, query: String, variables: JsonObject = JsonObject(emptyMap()), token: String? = null): T =
        withContext(Dispatchers.IO) {
            try {
                json.decodeFromString(answer, http.ask(query, variables, token)).data
            } catch (e: SerializationException) {
                throw IOException("Unreadable answer", e)
            } ?: throw IOException("Unreadable answer")
        }

    @Serializable
    private data class Answer<T>(val data: T? = null)

    @Serializable
    private data class ViewerData(val Viewer: Viewer? = null)

    @Serializable
    private data class Viewer(val name: String)

    @Serializable
    private data class SearchData(val Page: Page? = null)

    @Serializable
    private data class Page(val media: List<Media> = emptyList())

    @Serializable
    private data class MediaData(val Media: Media? = null)

    @Serializable
    private data class Media(
        val id: Int = 0,
        val title: Title? = null,
        val synonyms: List<String?>? = null,
        val isAdult: Boolean? = null,
        val chapters: Int? = null,
        val volumes: Int? = null,
        val startDate: Date? = null,
        val mediaListEntry: Entry? = null,
    )

    @Serializable
    private data class Title(val romaji: String? = null, val english: String? = null, val native: String? = null)

    @Serializable
    private data class Date(val year: Int? = null)

    @Serializable
    private data class Entry(val status: String? = null, val progress: Int? = null, val progressVolumes: Int? = null)

    @Serializable
    private data class SavedData(val SaveMediaListEntry: Saved? = null)

    @Serializable
    private data class Saved(val id: Int)

    companion object {
        private const val SEARCH =
            "query(\$search:String){Page(perPage:15){media(search:\$search,type:MANGA,isAdult:false,format_not_in:[NOVEL])" +
                "{id title{romaji english native}synonyms isAdult chapters startDate{year}}}}"
        private const val ENTRY = "query(\$id:Int){Media(id:\$id,type:MANGA){chapters volumes mediaListEntry{status progress progressVolumes}}}"
        private const val SAVE =
            "mutation(\$id:Int,\$status:MediaListStatus,\$chapter:Int,\$volume:Int)" +
                "{SaveMediaListEntry(mediaId:\$id,status:\$status,progress:\$chapter,progressVolumes:\$volume){id}}"
        private val json = Json { ignoreUnknownKeys = true }

        /** The one entry of [found] with one of [titles], main titles before synonyms; null if none or several have it: a wrong one is worse. */
        fun matching(found: List<TrackerManga>, titles: List<String>): TrackerManga? {
            val wanted = titles.map(AniListHttp::plain).filter { it.isNotEmpty() }.toSet()
            fun only(names: (TrackerManga) -> List<String?>) =
                found.filter { manga -> names(manga).any { it != null && AniListHttp.plain(it) in wanted } }
            val main = only { listOf(it.title, it.native, it.english) }
            return if (main.isNotEmpty()) main.singleOrNull() else only { it.synonyms }.singleOrNull()
        }
    }
}

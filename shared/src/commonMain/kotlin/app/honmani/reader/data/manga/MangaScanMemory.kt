package app.honmani.reader.data.manga

import app.honmani.reader.data.readStored
import app.honmani.reader.data.writeTextAtomically
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the last scan of each watched folder found out by opening files, so the next one opens only new and changed
 * ones. Kept in [file] among the cached files: losing it costs one slow scan, nothing else. Used by one scan at a time.
 */
class MangaScanMemory(private val file: File?) {
    @Serializable
    private data class Stored(
        /** Archives by watched folder and entry id. */
        val archives: Map<String, Map<String, ArchiveFacts>> = emptyMap(),
        /** The cover file each series' cover was made from, by series id. */
        val covers: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val covers = HashMap<String, String>()
    private var stored: Stored? = null

    private fun stored(): Stored = stored ?: (file?.let { readStored(it, Stored()) { text -> json.decodeFromString(Stored.serializer(), text.readText()) } } ?: Stored())
        .also {
            stored = it
            covers += it.covers
        }

    fun archivesOf(folderId: String): Map<String, ArchiveFacts> = stored().archives[folderId].orEmpty()

    /** The path of [cover], made by [write] unless it was already made from the cover file [series] has now. */
    fun coverOnce(series: ScannedMangaSeries, cover: File, write: () -> String?): String? {
        stored()
        val stamp = series.coverStamp?.let { "${series.coverHandle}|$it" }
        if (stamp != null && covers[series.seriesId] == stamp && cover.isFile) return cover.absolutePath
        val path = write()
        if (stamp != null && path != null) covers[series.seriesId] = stamp else covers -= series.seriesId
        return path
    }

    /** Keeps what [result] found; folders not in [watched] any more are forgotten. */
    fun remember(result: MangaLibraryScanResult, watched: Set<String>) {
        val before = stored()
        // A folder that could not be listed this time (card taken out) may be back at the next scan.
        val found = if (result.unreadableFolders == 0) result.archives else before.archives[result.watchedFolderId].orEmpty() + result.archives
        val now = Stored((before.archives + (result.watchedFolderId to found)).filterKeys { it in watched }, covers.toMap())
        if (now == before) return
        stored = now
        if (file == null) return
        try {
            writeTextAtomically(file, json.encodeToString(Stored.serializer(), now))
        } catch (e: Exception) {
            HonmaniLog.w("Honmani.manga.folders", "Could not keep what the scan found", e)
        }
    }
}

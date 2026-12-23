package app.honmani.reader.data.manga

import app.honmani.reader.data.readStored
import app.honmani.reader.data.writeTextAtomically
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.Json

/**
 * Atomic disk JSON cache for per-page manga OCR results under
 * `<noBackupDir>/manga-ocr-cache/<safeSeriesId>/<safeChapterKey>/page-<idx>.json`.
 *
 * Purged automatically per chapter when a watched chapter vanishes on disk while reading progress
 * stays preserved in [MangaLibraryStore].
 */
class MangaOcrCache(noBackupDir: File) {
    val cacheDir: File = File(noBackupDir, "manga-ocr-cache")

    /** Returns the cached OCR result for ([seriesId], [chapterKey], [pageIndex]), or null if absent. */
    fun get(seriesId: String, chapterKey: String, pageIndex: Int): MangaPageOcr? {
        if (pageIndex < 0) return null
        val file = pageFile(seriesId, chapterKey, pageIndex)
        return readStored(file, null) {
            json.decodeFromString(MangaPageOcr.serializer(), it.readText())
        }
    }

    /** Atomically writes [page] to the cache. */
    fun put(seriesId: String, chapterKey: String, page: MangaPageOcr): Boolean {
        if (page.pageIndex < 0) return false
        val file = pageFile(seriesId, chapterKey, page.pageIndex)
        val encoded = json.encodeToString(MangaPageOcr.serializer(), page)
        return writeTextAtomically(file, encoded)
    }

    /** Whether any cached OCR page exists for ([seriesId], [chapterKey]). */
    fun hasChapterCache(seriesId: String, chapterKey: String): Boolean {
        val dir = chapterDir(seriesId, chapterKey)
        if (!dir.isDirectory) return false
        return dir.listFiles()?.any { it.isFile && it.name.startsWith("page-") && it.name.endsWith(".json") } == true
    }

    /** Number of cached OCR pages for ([seriesId], [chapterKey]). */
    fun cachedPageCount(seriesId: String, chapterKey: String): Int {
        val dir = chapterDir(seriesId, chapterKey)
        if (!dir.isDirectory) return 0
        return dir.listFiles()?.count { it.isFile && it.name.startsWith("page-") && it.name.endsWith(".json") } ?: 0
    }

    /** Every page kept of a chapter, in order. */
    fun pages(seriesId: String, chapterKey: String): List<MangaPageOcr> =
        chapterDir(seriesId, chapterKey).listFiles().orEmpty()
            .mapNotNull { PAGE_FILE.matchEntire(it.name)?.groupValues?.get(1)?.toIntOrNull() }
            .sorted()
            .mapNotNull { get(seriesId, chapterKey, it) }

    /** Deletes all cached OCR pages for one chapter and prunes its empty parent series directory. */
    fun purgeChapter(seriesId: String, chapterKey: String) {
        val dir = chapterDir(seriesId, chapterKey)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        val series = seriesDir(seriesId)
        if (series.isDirectory && series.list().isNullOrEmpty()) {
            series.delete()
        }
    }

    /** Deletes all cached OCR pages for an entire series. */
    fun purgeSeries(seriesId: String) {
        val series = seriesDir(seriesId)
        if (series.exists()) {
            series.deleteRecursively()
        }
    }

    /** Deletes the entire manga OCR cache directory contents. */
    fun clearAll() {
        if (cacheDir.exists()) {
            cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    /** Total disk usage in bytes across all cached manga OCR files. */
    fun totalBytes(): Long {
        if (!cacheDir.isDirectory) return 0L
        return cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    internal fun seriesDir(seriesId: String): File = File(cacheDir, safeSegment(seriesId))

    internal fun chapterDir(seriesId: String, chapterKey: String): File =
        File(seriesDir(seriesId), safeSegment(chapterKey))

    internal fun pageFile(seriesId: String, chapterKey: String, pageIndex: Int): File =
        File(chapterDir(seriesId, chapterKey), "page-$pageIndex.json")

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        private val PAGE_FILE = Regex("""page-(\d+)\.json""")
        private val SAFE_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")

        /**
         * Produces a cross-platform (Android + Windows) safe directory segment with collision
         * protection whenever sanitization occurs.
         */
        internal fun safeSegment(raw: String): String {
            if (SAFE_REGEX.matches(raw) && raw != "." && raw != "..") {
                return raw
            }
            val cleaned = buildString(minOf(raw.length, 40)) {
                for (ch in raw) {
                    if (length >= 40) break
                    append(if (ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == '-') ch else '_')
                }
            }.trim('_').ifEmpty { "item" }
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(raw.toByteArray(Charsets.UTF_8))
                .take(6)
                .joinToString("") { "%02x".format(it) }
            return "$cleaned-$hash"
        }
    }
}

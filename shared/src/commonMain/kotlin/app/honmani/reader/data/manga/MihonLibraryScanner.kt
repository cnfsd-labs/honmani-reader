package app.honmani.reader.data.manga

import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.TreeEntry
import java.io.File
import java.math.BigDecimal
import java.net.URLDecoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.Serializable

/**
 * Deterministic cross-device series identity derived from NFKC-normalized lowercase title.
 * Never depends on transient Android SAF URIs or local filesystem paths.
 */
object MangaSeriesId {
    private val WHITESPACE = Regex("\\s+")

    /** Normalizes a manga title for stable comparison and ID hashing. */
    fun normalizeTitle(title: String): String {
        val nfkc = Normalizer.normalize(title, Normalizer.Form.NFKC)
        return nfkc.lowercase(Locale.ROOT)
            .replace(WHITESPACE, " ")
            .trim()
    }

    /** Returns a stable 32-char hex identifier for [title]. */
    fun of(title: String): String {
        val normalized = normalizeTitle(title)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Canonical chapter key derivation (`ch:14`, `ch:14.5`, fallback `name:<normalized>`) shared by
 * [MihonLibraryScanner], [MangaLibraryStore], and [TachibkSync].
 */
object MangaChapterKeys {
    private val EXPLICIT_CHAPTER_PATTERNS = listOf(
        Regex("""(?i)(?<![a-z])(?:chapter|chap\.?|ch\.?|episode|ep\.?)\s*(\d+(?:\.\d+)?)"""),
        Regex("""#\s*(\d+(?:\.\d+)?)"""),
        Regex("""第\s*(\d+(?:\.\d+)?)\s*[話章]"""),
        Regex("""(?i)\bc(\d+(?:\.\d+)?)\b"""),
    )
    private val VOLUME_ONLY_PATTERN = Regex("""(?i)\b(?:vol\.?|volume|v\.?)\s*\d+(?:\.\d+)?\b|第\s*\d+(?:\.\d+)?\s*巻""")
    private val STANDALONE_NUMBER_PATTERN = Regex("""(?<!\d)(\d+(?:\.\d+)?)(?!\d)""")
    private val BRACKETED = Regex("""\([^)]*\)|\[[^\]]*\]""")
    private val ARCHIVE_EXT = Regex("""(?i)\.(cbz|zip)$""")

    /** Extracts a chapter number from [comicInfoNumber] or [title], or null if none is present. */
    fun parseChapterNumber(title: String, comicInfoNumber: String? = null): Float? {
        comicInfoNumber?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f }?.let { return it }
        val base = ARCHIVE_EXT.replace(title.trim(), "").trim()
        for (pattern in EXPLICIT_CHAPTER_PATTERNS) {
            val match = pattern.find(base)
            val parsed = match?.groupValues?.getOrNull(1)?.toFloatOrNull()
            if (parsed != null && parsed.isFinite() && parsed >= 0f) return parsed
        }
        // A bare number is the chapter. With a volume marker only one after it counts: in
        // "Mob Psycho 100 Vol. 02 (2019)" neither the title's number nor the year is a chapter.
        val volume = VOLUME_ONLY_PATTERN.find(base)
        val withoutVol = if (volume == null) base else BRACKETED.replace(base.substring(volume.range.last + 1), " ").trim()
        if (withoutVol.isNotEmpty()) {
            val matches = STANDALONE_NUMBER_PATTERN.findAll(withoutVol).toList()
            if (matches.size == 1) {
                val parsed = matches[0].groupValues[1].toFloatOrNull()
                if (parsed != null && parsed.isFinite() && parsed >= 0f) return parsed
            }
        }
        return null
    }

    /** The volume's number in [title] ("Vol. 02", "第2巻"), without leading zeros; null if none is named. */
    fun volumeOf(title: String): String? = VOLUME_ONLY_PATTERN.find(title)?.value
        ?.filter { it.isDigit() || it == '.' }?.trim('.')?.toFloatOrNull()?.let(::formatNumber)

    /** Formats a chapter float cleanly (`14.0f` -> `"14"`, `14.5f` -> `"14.5"`). */
    fun formatNumber(number: Float): String {
        val bd = BigDecimal(number.toString()).stripTrailingZeros()
        val plain = bd.toPlainString()
        return if (plain == "-0") "0" else plain
    }

    /** Derives the canonical chapter key (`ch:14`, `ch:14.5`, or `name:<normalized>`). */
    fun canonicalKey(title: String, chapterNumber: Float?): String {
        if (chapterNumber != null && chapterNumber.isFinite() && chapterNumber >= 0f) {
            return "ch:${formatNumber(chapterNumber)}"
        }
        val base = ARCHIVE_EXT.replace(title.trim(), "")
        val normalized = MangaSeriesId.normalizeTitle(base)
        return "name:$normalized"
    }
}

/** One discovered Mihon `.tachibk` backup file. */
data class ScannedTachibk(
    val id: String,
    val name: String,
    val handle: String,
    val size: Long,
    val modified: Long,
    val localFile: File? = null,
)

/** One discovered chapter file or loose image folder inside a watched manga tree. */
data class ScannedMangaChapter(
    val canonicalChapterKey: String,
    val title: String,
    val chapterNumber: Float?,
    val volume: String?,
    val entryId: String,
    val fileHandle: String,
    val isArchive: Boolean,
    val mokuroEntryId: String? = null,
    val mokuroHandle: String? = null,
    val pageCount: Int = 0,
    val comicInfo: ComicInfo? = null,
    /** The date of its file or folder; 0 if the folder doesn't say. */
    val modified: Long = 0L,
    /** The key it has where chapter numbers start again in each volume. */
    val nameKey: String? = null,
) {
    fun byName() = copy(canonicalChapterKey = nameKey ?: canonicalChapterKey, chapterNumber = null)
}

/** One discovered series inside a watched manga tree. */
data class ScannedMangaSeries(
    val seriesId: String,
    val title: String,
    val altTitles: List<String> = emptyList(),
    val sourceName: String?,
    val folderId: String,
    val coverEntryId: String? = null,
    val coverHandle: String? = null,
    /** Changes when the cover file does; null if the folder doesn't say its size and date. */
    val coverStamp: String? = null,
    val author: String? = null,
    val description: String? = null,
    val chapters: List<ScannedMangaChapter>,
)

private const val MAX_AUTHOR = 200
private const val MAX_DESCRIPTION = 3_000

/** What a chapter archive held when it had this [size] and date: enough to list it again without opening it. */
@Serializable
data class ArchiveFacts(val size: Long, val modified: Long, val pageCount: Int, val comicInfo: ComicInfo? = null)

/** Full result of walking a watched manga [DocumentTree] in place. */
data class MangaLibraryScanResult(
    val watchedFolderId: String,
    val series: List<ScannedMangaSeries>,
    val tachibkFiles: List<ScannedTachibk>,
    val unreadableFolders: Int = 0,
    /** The chapter archives by entry id, to pass to the next scan of the same folder. */
    val archives: Map<String, ArchiveFacts> = emptyMap(),
)

/**
 * In-place scanner for Mihon download folders and generic local manga folders.
 *
 * Automatically supports:
 * - Mihon root (`<Mihon>/downloads/<Source>/<Series>/<Chapter>` + `<Mihon>/autobackup/<backup>.tachibk`)
 * - Mihon downloads (`<Source>/<Series>/<Chapter>` + sibling `../autobackup/<backup>.tachibk` on local FS)
 * - Generic local folders (`<Series>/<Chapter>`)
 * - Both `.cbz`/`.zip` archives and loose image chapter folders
 * - `cover.jpg`/`cover.png`/`cover.webp`, sibling `.mokuro` sidecars, and `ComicInfo.xml`
 *
 * Never copies chapter media files.
 */
object MihonLibraryScanner {
    /** Folder listings kept during a scan; a listing of loose pages can be long. */
    private const val LISTED_FOLDERS = 256

    suspend fun scan(
        tree: DocumentTree,
        watchedFolderId: String,
        readArchiveComicInfo: Boolean = true,
        /** [MangaLibraryScanResult.archives] of the last scan: archives that haven't changed since are not opened again. */
        known: Map<String, ArchiveFacts> = emptyMap(),
    ): MangaLibraryScanResult {
        val reported = ScannedTree(tree, known)
        val result = scanTree(reported, watchedFolderId, readArchiveComicInfo)
        return result.copy(unreadableFolders = reported.unreadable.size, archives = reported.archives)
    }

    /**
     * The tree of one scan. Remembers every folder that could not be listed, at whatever depth (such a scan is
     * incomplete), and the folders listed last: finding out what a folder is asks for the same ones several times,
     * and each listing is slow on Android.
     */
    private class ScannedTree(private val tree: DocumentTree, private val known: Map<String, ArchiveFacts>) : DocumentTree by tree {
        val unreadable = HashSet<String>()
        val archives = HashMap<String, ArchiveFacts>()
        private val listed = object : LinkedHashMap<String, List<TreeEntry>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, List<TreeEntry>>) = size > LISTED_FOLDERS
        }

        override fun children(folderId: String): List<TreeEntry>? {
            listed[folderId]?.let { return it }
            val children = tree.children(folderId)
            if (children == null) unreadable.add(folderId) else listed[folderId] = children
            return children
        }

        /** The facts of archive [entry], from the last scan if it hasn't changed; null if it can't be opened. */
        fun factsOf(entry: TreeEntry): ArchiveFacts? {
            val stamped = entry.size >= 0 && entry.modified > 0
            val facts = known[entry.id]?.takeIf { stamped && it.size == entry.size && it.modified == entry.modified }
                ?: runCatching {
                    MangaArchive.openTreeArchive(tree, entry.id).use { archive ->
                        val comicInfo = archive.readComicInfo()
                        ArchiveFacts(entry.size, entry.modified, archive.pageCount, comicInfo)
                    }
                }.getOrNull()
            if (facts != null && stamped) archives[entry.id] = facts
            return facts
        }
    }

    private suspend fun scanTree(
        tree: ScannedTree,
        watchedFolderId: String,
        readArchiveComicInfo: Boolean,
    ): MangaLibraryScanResult {
        val seriesOut = ArrayList<ScannedMangaSeries>()
        val tachibkOut = ArrayList<ScannedTachibk>()
        val seenTachibkHandles = HashSet<String>()
        var unreadable = 0

        val rootChildren = tree.children(tree.rootId)
        if (rootChildren == null) {
            return MangaLibraryScanResult(
                watchedFolderId = watchedFolderId,
                series = emptyList(),
                tachibkFiles = emptyList(),
                unreadableFolders = 1,
            )
        }

        // Collect any .tachibk files directly under root or inside autobackup/.
        collectTachibkInEntries(tree, rootChildren, tachibkOut, seenTachibkHandles)
        val autobackupFolder = rootChildren.firstOrNull {
            it.isFolder && it.name.equals("autobackup", ignoreCase = true)
        }
        if (autobackupFolder != null) {
            val abChildren = tree.children(autobackupFolder.id)
            if (abChildren == null) {
                unreadable++
            } else {
                collectTachibkInEntries(tree, abChildren, tachibkOut, seenTachibkHandles)
            }
        }

        // Detect Mihon root layout (has downloads/ and/or local/ folders).
        val downloadsFolder = rootChildren.firstOrNull {
            it.isFolder && it.name.equals("downloads", ignoreCase = true)
        }
        val localFolder = rootChildren.firstOrNull {
            it.isFolder && it.name.equals("local", ignoreCase = true)
        }

        if (downloadsFolder != null || localFolder != null) {
            if (downloadsFolder != null) {
                unreadable += scanRootContainer(
                    tree = tree,
                    containerId = downloadsFolder.id,
                    defaultSourceName = null,
                    readArchiveComicInfo = readArchiveComicInfo,
                    out = seriesOut,
                )
            }
            if (localFolder != null) {
                unreadable += scanRootContainer(
                    tree = tree,
                    containerId = localFolder.id,
                    defaultSourceName = "Local",
                    readArchiveComicInfo = readArchiveComicInfo,
                    out = seriesOut,
                )
            }
        } else {
            unreadable += scanRootContainer(
                tree = tree,
                containerId = tree.rootId,
                defaultSourceName = null,
                readArchiveComicInfo = readArchiveComicInfo,
                out = seriesOut,
            )
        }

        // On local filesystems (e.g. JVM desktop / FileDocumentTree), also check sibling autobackup/.
        val rootHandle = runCatching { tree.handleOf(tree.rootId) }.getOrNull()
        val localRoot = MangaArchive.resolveLocalFile(rootHandle)
        if (localRoot != null && localRoot.isDirectory) {
            val candidateDirs = listOfNotNull(
                File(localRoot, "autobackup"),
                localRoot.parentFile?.let { File(it, "autobackup") },
            )
            for (dir in candidateDirs) {
                if (!dir.isDirectory) continue
                dir.listFiles()?.forEach { file ->
                    if (file.isFile && isTachibkFileName(file.name)) {
                        val handle = file.toPath().toAbsolutePath().normalize().toString()
                        if (seenTachibkHandles.add(handle)) {
                            tachibkOut.add(
                                ScannedTachibk(
                                    id = handle,
                                    name = file.name,
                                    handle = handle,
                                    size = file.length(),
                                    modified = file.lastModified(),
                                    localFile = file,
                                ),
                            )
                        }
                    }
                }
            }
        }

        val sortedTachibk = tachibkOut.sortedWith(
            compareByDescending<ScannedTachibk> { it.modified }
                .thenByDescending { it.name },
        )
        return MangaLibraryScanResult(
            watchedFolderId = watchedFolderId,
            series = seriesOut.sortedWith(compareBy(NaturalOrderComparator) { it.title }),
            tachibkFiles = sortedTachibk,
            unreadableFolders = unreadable,
        )
    }

    private suspend fun scanRootContainer(
        tree: ScannedTree,
        containerId: String,
        defaultSourceName: String?,
        readArchiveComicInfo: Boolean,
        out: MutableList<ScannedMangaSeries>,
    ): Int {
        coroutineContext.ensureActive()
        val children = tree.children(containerId) ?: return 1
        var unreadable = 0

        val subFolders = children
            .filter { it.isFolder && !MangaArchive.isIgnoredEntry(it.name) && !it.name.equals("autobackup", ignoreCase = true) }
            .sortedWith(compareBy(NaturalOrderComparator) { it.name })

        // Check if the container itself is one series: it directly holds CBZ or image chapters.
        // PDFs only where nothing else is: next to folders they are more likely papers than manga.
        val directArchives = children.filter {
            !it.isFolder && (MangaArchive.isArchiveFileName(it.name) || subFolders.isEmpty() && MangaArchive.isPdfFileName(it.name))
        }
        val oneSeries = (directArchives.isNotEmpty() || subFolders.any { holdsPages(tree, it.id) }) &&
            subFolders.none { hasDirectChapters(tree, it.id) }
        if (oneSeries) {
            val fallbackName = runCatching { folderNameOf(tree.handleOf(containerId)) }.getOrDefault("").ifBlank { "Manga" }
            val scanned = scanSeriesFolder(
                tree = tree,
                seriesFolderId = containerId,
                seriesFolderName = fallbackName,
                sourceName = defaultSourceName,
                readArchiveComicInfo = readArchiveComicInfo,
            )
            if (scanned != null) out.add(scanned)
            return unreadable
        }

        for (folder in subFolders) {
            coroutineContext.ensureActive()
            val folderChildren = tree.children(folder.id)
            if (folderChildren == null) {
                unreadable++
                continue
            }

            if (isSeriesFolder(tree, folderChildren)) {
                val scanned = scanSeriesFolder(
                    tree = tree,
                    seriesFolderId = folder.id,
                    seriesFolderName = folder.name,
                    sourceName = defaultSourceName,
                    readArchiveComicInfo = readArchiveComicInfo,
                    preloadedChildren = folderChildren,
                )
                if (scanned != null) out.add(scanned)
            } else {
                // Treat folder as <Source> containing <Series>/<Chapter>.
                val seriesDirs = folderChildren
                    .filter { it.isFolder && !MangaArchive.isIgnoredEntry(it.name) }
                    .sortedWith(compareBy(NaturalOrderComparator) { it.name })
                for (seriesDir in seriesDirs) {
                    coroutineContext.ensureActive()
                    val scanned = scanSeriesFolder(
                        tree = tree,
                        seriesFolderId = seriesDir.id,
                        seriesFolderName = seriesDir.name,
                        sourceName = defaultSourceName ?: folder.name,
                        readArchiveComicInfo = readArchiveComicInfo,
                    )
                    if (scanned != null) out.add(scanned)
                }
            }
        }
        return unreadable
    }

    /** Whether the folder directly holds page images, not just a lone series cover. */
    private fun holdsPages(tree: DocumentTree, folderId: String): Boolean =
        tree.children(folderId).orEmpty().any {
            !it.isFolder && MangaArchive.isSupportedImageName(it.name) && !MangaArchive.isCoverImageName(it.name)
        }

    /** The folder's own name from its handle: a path, or a content URI ending in `primary%3AManga%2FTitle`. */
    internal fun folderNameOf(handle: String): String {
        if (!handle.startsWith("content://")) return File(handle).name
        val document = URLDecoder.decode(handle.substringAfterLast('/').replace("+", "%2B"), "UTF-8")
        return document.trimEnd('/').substringAfterLast('/').substringAfterLast(':')
    }

    private fun hasDirectChapters(tree: DocumentTree, folderId: String): Boolean {
        val children = tree.children(folderId) ?: return false
        return isSeriesFolder(tree, children)
    }

    /**
     * A folder is a Series folder if it directly contains `.cbz`/`.zip` chapter archives or PDFs, OR
     * child folders that are loose image chapters (rather than nested series folders).
     */
    private fun isSeriesFolder(tree: DocumentTree, children: List<TreeEntry>): Boolean {
        if (children.any { !it.isFolder && MangaArchive.isChapterFileName(it.name) }) {
            return true
        }
        val childFolders = children.filter { it.isFolder && !MangaArchive.isIgnoredEntry(it.name) }
        return childFolders.any { isLooseImageChapterFolder(tree, it.id) }
    }

    /**
     * A folder is a loose image chapter folder if it directly contains page images (excluding a
     * lone series `cover.*`) and does not contain child archives or chapter subfolders.
     */
    private fun isLooseImageChapterFolder(tree: DocumentTree, folderId: String): Boolean {
        val children = tree.children(folderId) ?: return false
        if (children.any { !it.isFolder && MangaArchive.isChapterFileName(it.name) }) return false
        val nonCoverImages = children.count {
            !it.isFolder && MangaArchive.isSupportedImageName(it.name) && !MangaArchive.isCoverImageName(it.name)
        }
        if (nonCoverImages > 0) return true
        val hasSubFolders = children.any { it.isFolder && !MangaArchive.isIgnoredEntry(it.name) }
        if (hasSubFolders) return false
        return children.any { !it.isFolder && MangaArchive.isSupportedImageName(it.name) }
    }

    private suspend fun scanSeriesFolder(
        tree: ScannedTree,
        seriesFolderId: String,
        seriesFolderName: String,
        sourceName: String?,
        readArchiveComicInfo: Boolean,
        preloadedChildren: List<TreeEntry>? = null,
    ): ScannedMangaSeries? {
        coroutineContext.ensureActive()
        val children = preloadedChildren ?: tree.children(seriesFolderId) ?: return null

        val coverEntry = children.firstOrNull { !it.isFolder && MangaArchive.isCoverImageName(it.name) }
        val seriesComicInfo = children.firstOrNull { !it.isFolder && MangaArchive.isComicInfoName(it.name) }
            ?.let { entry ->
                runCatching { tree.open(entry.id)?.use { ComicInfoParser.parse(it) } }.getOrNull()
            }

        val mokuroByStem = HashMap<String, TreeEntry>()
        for (entry in children) {
            if (!entry.isFolder && MangaArchive.isMokuroFileName(entry.name)) {
                val stem = entry.name.substringBeforeLast('.').lowercase(Locale.ROOT)
                mokuroByStem[stem] = entry
            }
        }

        val chapters = ArrayList<ScannedMangaChapter>()
        for (entry in children) {
            if (MangaArchive.isIgnoredEntry(entry.name)) continue
            if (!entry.isFolder && MangaArchive.isChapterFileName(entry.name)) {
                coroutineContext.ensureActive()
                val baseName = entry.name.substringBeforeLast('.')
                val mokuro = mokuroByStem[baseName.lowercase(Locale.ROOT)]
                val facts = if (readArchiveComicInfo) tree.factsOf(entry) else null
                val comicInfo = facts?.comicInfo
                val title = comicInfo?.title?.takeIf { it.isNotBlank() } ?: baseName
                val chapterNumber = MangaChapterKeys.parseChapterNumber(baseName, comicInfo?.number)
                val canonicalKey = MangaChapterKeys.canonicalKey(baseName, chapterNumber)
                chapters.add(
                    ScannedMangaChapter(
                        canonicalChapterKey = canonicalKey,
                        title = title,
                        chapterNumber = chapterNumber,
                        volume = comicInfo?.volume?.trim()?.ifEmpty { null } ?: MangaChapterKeys.volumeOf(baseName),
                        entryId = entry.id,
                        fileHandle = tree.handleOf(entry.id),
                        isArchive = true,
                        mokuroEntryId = mokuro?.id,
                        mokuroHandle = mokuro?.let { tree.handleOf(it.id) },
                        pageCount = facts?.pageCount ?: 0,
                        comicInfo = comicInfo,
                        modified = entry.modified,
                    ),
                )
            } else if (entry.isFolder && isLooseImageChapterFolder(tree, entry.id)) {
                coroutineContext.ensureActive()
                val chapterChildren = tree.children(entry.id).orEmpty()
                val pageCount = chapterChildren.count {
                    !it.isFolder && MangaArchive.isSupportedImageName(it.name)
                }
                val comicInfo = chapterChildren.firstOrNull { !it.isFolder && MangaArchive.isComicInfoName(it.name) }
                    ?.let { ci ->
                        runCatching { tree.open(ci.id)?.use { ComicInfoParser.parse(it) } }.getOrNull()
                    }
                val mokuro = mokuroByStem[entry.name.lowercase(Locale.ROOT)]
                    ?: chapterChildren.firstOrNull { !it.isFolder && MangaArchive.isMokuroFileName(it.name) }
                val title = comicInfo?.title?.takeIf { it.isNotBlank() } ?: entry.name
                val chapterNumber = MangaChapterKeys.parseChapterNumber(entry.name, comicInfo?.number)
                val canonicalKey = MangaChapterKeys.canonicalKey(entry.name, chapterNumber)
                chapters.add(
                    ScannedMangaChapter(
                        canonicalChapterKey = canonicalKey,
                        title = title,
                        chapterNumber = chapterNumber,
                        volume = comicInfo?.volume?.trim()?.ifEmpty { null } ?: MangaChapterKeys.volumeOf(entry.name),
                        entryId = entry.id,
                        fileHandle = tree.handleOf(entry.id),
                        isArchive = false,
                        mokuroEntryId = mokuro?.id,
                        mokuroHandle = mokuro?.let { tree.handleOf(it.id) },
                        pageCount = pageCount,
                        comicInfo = comicInfo,
                        modified = entry.modified,
                    ),
                )
            }
        }

        if (chapters.isEmpty()) return null

        val sortedChapters = apartByVolume(chapters, children.associate { it.id to it.name }).sortedWith(
            compareBy<ScannedMangaChapter> { it.chapterNumber ?: Float.MAX_VALUE }
                .thenBy(NaturalOrderComparator) { it.title },
        )

        val metaSeriesTitle = seriesComicInfo?.series?.takeIf { it.isNotBlank() }
            ?: sortedChapters.firstNotNullOfOrNull { it.comicInfo?.series?.takeIf { s -> s.isNotBlank() } }
        val canonicalTitle = metaSeriesTitle ?: seriesFolderName
        val altTitles = if (metaSeriesTitle != null && !metaSeriesTitle.equals(seriesFolderName, ignoreCase = true)) {
            listOf(seriesFolderName)
        } else {
            emptyList()
        }

        return ScannedMangaSeries(
            seriesId = MangaSeriesId.of(canonicalTitle),
            title = canonicalTitle,
            altTitles = altTitles,
            sourceName = sourceName,
            folderId = seriesFolderId,
            coverEntryId = coverEntry?.id,
            author = about(seriesComicInfo, sortedChapters) { it.writer }?.take(MAX_AUTHOR),
            description = about(seriesComicInfo, sortedChapters) { it.summary }?.take(MAX_DESCRIPTION),
            coverHandle = coverEntry?.let { tree.handleOf(it.id) },
            coverStamp = coverEntry?.takeIf { it.size >= 0 && it.modified > 0 }?.let { "${it.id}|${it.size}|${it.modified}" },
            chapters = sortedChapters,
        )
    }

    /** What the series' own file says, else the first of its chapters that says it: Mihon writes the same into each. */
    private fun about(series: ComicInfo?, chapters: List<ScannedMangaChapter>, part: (ComicInfo) -> String?): String? =
        (sequenceOf(series) + chapters.asSequence().map { it.comicInfo }).firstNotNullOfOrNull { info -> info?.let(part)?.trim()?.ifEmpty { null } }

    /**
     * Numbers that start again in each volume ("Vol.1 Ch.1", "Vol.2 Ch.1") would give two chapters one key, and
     * only one would be on the shelf: the later volumes' go by their names instead, after the numbered ones. The same
     * chapter from two translators stays one.
     */
    private fun apartByVolume(chapters: List<ScannedMangaChapter>, names: Map<String, String>): List<ScannedMangaChapter> {
        val inOrder = chapters.sortedWith(compareBy(NaturalOrderComparator) { names[it.entryId] ?: it.title })
            .map { it.copy(nameKey = MangaChapterKeys.canonicalKey(names[it.entryId] ?: it.title, null)) }
        val volumes = HashMap<String, String?>()
        val restarts = inOrder.any { chapter ->
            val first = volumes.getOrPut(chapter.canonicalChapterKey) { chapter.volume }
            first != null && chapter.volume != null && first != chapter.volume
        }
        if (!restarts) return inOrder
        // All of a later volume, or its chapters would stand apart: some numbered among the first volume's, some by name.
        val numbered = inOrder.firstNotNullOfOrNull { it.volume }
        return inOrder.map { if (it.volume == null || it.volume == numbered) it else it.byName() }
    }

    private fun collectTachibkInEntries(
        tree: DocumentTree,
        entries: List<TreeEntry>,
        out: MutableList<ScannedTachibk>,
        seenHandles: MutableSet<String>,
    ) {
        for (entry in entries) {
            if (entry.isFolder || !isTachibkFileName(entry.name)) continue
            val handle = tree.handleOf(entry.id)
            if (!seenHandles.add(handle)) continue
            out.add(
                ScannedTachibk(
                    id = entry.id,
                    name = entry.name,
                    handle = handle,
                    size = entry.size,
                    modified = entry.modified,
                    localFile = MangaArchive.resolveLocalFile(handle),
                ),
            )
        }
    }

    /** Returns true for Mihon/Tachiyomi protobuf backups (`.tachibk` or `.proto.gz`). */
    fun isTachibkFileName(name: String): Boolean {
        if (MangaArchive.isIgnoredEntry(name)) return false
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".tachibk") || lower.endsWith(".proto.gz")
    }
}

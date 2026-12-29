/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaSeriesId
import java.io.InputStream
import androidx.compose.ui.graphics.ImageBitmap
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaChapterSource
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaOcrJobStatus
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.manga.MangaSeries
import app.honmani.reader.data.manga.MangaWatchedFolder
import app.honmani.reader.data.manga.MokuroParser
import app.honmani.reader.data.manga.ScannedMangaSeries
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.readBytesAtMost
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.HonmaniContainer
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val IO_TAG = "Honmani.manga.ui"
private const val COVER_MAX_DIMENSION = 360
private const val COVER_JPEG_QUALITY = 82

/** An opened in-place manga chapter source along with any parsed `.mokuro` sidecar pages. */
internal data class OpenedMangaChapter(
    val source: MangaChapterSource,
    val mokuroPages: Map<Int, MangaPageOcr>,
) : AutoCloseable {
    override fun close() {
        runCatching { source.close() }
    }
}

/**
 * Bounded thread-safe LRU bitmap cache so decoded page bitmaps never exhaust RAM: a high-resolution
 * scan or a webtoon strip can be ten times the size of a usual page, so the pixels count too.
 */
internal class MangaBitmapCache<K>(
    private val maxEntries: Int = 8,
    private val maxPixels: Long = 40_000_000,
) {
    private val lock = Any()
    private val map = LinkedHashMap<K, ImageBitmap>(16, 0.75f, true)

    operator fun get(key: K): ImageBitmap? = synchronized(lock) { map[key] }

    fun put(key: K, bitmap: ImageBitmap) {
        synchronized(lock) {
            map[key] = bitmap
            val oldestFirst = map.entries.iterator()
            while (map.size > 1 && (map.size > maxEntries || map.values.sumOf { it.width.toLong() * it.height } > maxPixels)) {
                oldestFirst.next()
                oldestFirst.remove()
            }
        }
    }

    fun clear() {
        synchronized(lock) { map.clear() }
    }
}

/**
 * Loads the pictures of a chapter's pages into [cache], each only once at a time: a page turned to while it is being
 * loaded ahead waits for that instead of starting again.
 */
internal class MangaPageLoader(
    private val cache: MangaBitmapCache<Int>,
    /** Finds the drawing within a page's empty edges; null to show whole pages. */
    private val contentOf: ((ImageBitmap) -> MangaBox?)? = null,
    /** Finds a page's panels; null unless they are read one by one. */
    private val panelsOf: ((ImageBitmap) -> List<MangaBox>)? = null,
    private val decode: (pageIndex: Int) -> ImageBitmap?,
) {
    /** The drawing's part of each loaded page, [WHOLE] where there is no edge to cut. */
    private val contents = ConcurrentHashMap<Int, MangaBox>()
    private val loading = ConcurrentHashMap<Int, Mutex>()
    private val panels = ConcurrentHashMap<Int, List<MangaBox>>()
    private val looking = Mutex()

    /** The page if it is ready to be shown: with its edges found, if they are cut. */
    fun loaded(pageIndex: Int): ImageBitmap? = cache[pageIndex]?.takeIf { contentOf == null || contents.containsKey(pageIndex) }

    /** The part of the page to fit on the screen; null for all of it. */
    fun content(pageIndex: Int): MangaBox? = contents[pageIndex]?.takeIf { it != WHOLE }

    /** The picture of [pageIndex]; null if it can't be read. Blocks its thread while decoding. */
    suspend fun load(pageIndex: Int): ImageBitmap? = loading.getOrPut(pageIndex) { Mutex() }.withLock {
        val page = cache[pageIndex] ?: runCatching { decode(pageIndex) }.getOrNull()?.also { cache.put(pageIndex, it) }
        page?.also { if (contentOf != null) contents.getOrPut(pageIndex) { contentOf(it) ?: WHOLE } }
    }

    /**
     * Loads the pages after [shown] (as many as are shown together, for the next turn), then the one before. The shown
     * ones first: were they still loading, the ones ahead would only take their time.
     */
    suspend fun loadAround(shown: List<Int>, pageCount: Int) {
        val first = shown.minOrNull() ?: return
        val last = shown.max()
        val ahead = (last + 1..last + shown.size.coerceAtMost(2)) + (first - 1)
        for (page in shown + ahead) {
            currentCoroutineContext().ensureActive()
            if (page in 0 until pageCount) load(page)
        }
        // Their panels after them: a page is there to be seen before anything is looked for in it.
        if (panelsOf != null) for (page in shown + ahead) if (page in 0 until pageCount) panels(page)
    }

    fun foundPanels(pageIndex: Int): List<MangaBox>? = panels[pageIndex]

    /** The panels of [pageIndex] in reading order; empty if they aren't asked for or the page can't be read. */
    suspend fun panels(pageIndex: Int): List<MangaBox> {
        val find = panelsOf ?: return emptyList()
        return panels[pageIndex] ?: looking.withLock {
            panels[pageIndex] ?: load(pageIndex)?.let { page -> find(page).also { panels[pageIndex] = it } }.orEmpty()
        }
    }

    private companion object {
        val WHOLE = MangaBox(0f, 0f, 1f, 1f)
    }
}

internal fun mangaCoversDir(dataDir: File): File = File(dataDir, "manga-covers")

/** The picture a series shows on the shelf: the one chosen for it, else its own; null without one. */
internal fun mangaSeriesCover(series: MangaSeries, dataDir: File?): File? =
    series.coverThumbPath?.let(::File)?.takeIf { it.isFile }
        ?: dataDir?.let { mangaCoverFile(it, series.seriesId) }?.takeIf { it.isFile }

internal fun mangaCoverFile(dataDir: File, seriesId: String): File {
    val safeId = seriesId
        .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        .ifEmpty { "series" }
    return File(mangaCoversDir(dataDir), "$safeId.jpg")
}

internal fun resolveExistingLocalFile(handle: String?): File? {
    if (handle.isNullOrBlank()) return null
    if (handle.startsWith("content://") || handle.startsWith("file://")) return null
    val candidate = File(handle)
    return candidate.takeIf { it.exists() }
}

/**
 * Opens a [MangaChapter] strictly in place (zero chapter media copy) via local file or SAF
 * [DocumentTree], and parses any sibling `.mokuro` sidecar file.
 */
internal fun openChapterInPlace(
    chapter: MangaChapter,
    watchedFolders: List<MangaWatchedFolder>,
    openTree: (String) -> DocumentTree?,
): OpenedMangaChapter? {
    val fileHandle = chapter.fileHandle ?: return null
    val localFile = resolveExistingLocalFile(fileHandle)
    if (localFile != null) {
        val source = when {
            chapter.isArchive && localFile.isFile -> MangaArchive.openArchive(localFile)
            !chapter.isArchive && localFile.isDirectory -> MangaArchive.openLooseFolder(localFile)
            localFile.isFile -> MangaArchive.openArchive(localFile)
            localFile.isDirectory -> MangaArchive.openLooseFolder(localFile)
            else -> return null
        }
        val mokuro = loadLocalMokuro(chapter.mokuroHandle, source)
        return OpenedMangaChapter(source = source, mokuroPages = mokuro)
    }

    val folder = watchedFolders.firstOrNull { it.id == chapter.watchedFolderId } ?: return null
    val tree = openTree(folder.treeHandle) ?: return null
    val entryId = findEntryIdByHandle(
        tree = tree,
        targetHandle = fileHandle,
        preferredParentId = chapter.sourceFolderId,
    ) ?: return null

    val source = if (chapter.isArchive) {
        MangaArchive.openTreeArchive(tree, entryId)
    } else {
        MangaArchive.openLooseFolder(tree, entryId)
    }

    val mokuro = loadTreeMokuro(
        tree = tree,
        mokuroHandle = chapter.mokuroHandle,
        seriesFolderId = chapter.sourceFolderId,
        chapterFolderId = if (chapter.isArchive) null else entryId,
        source = source,
    )
    return OpenedMangaChapter(source = source, mokuroPages = mokuro)
}

private fun loadLocalMokuro(
    mokuroHandle: String?,
    source: MangaChapterSource,
): Map<Int, MangaPageOcr> {
    val mokuroFile = resolveExistingLocalFile(mokuroHandle) ?: return emptyMap()
    if (!mokuroFile.isFile) return emptyMap()
    return runCatching {
        val text = mokuroFile.inputStream().use {
            it.readBytesAtMost(MokuroParser.MAX_MOKURO_BYTES).toString(Charsets.UTF_8)
        }
        MokuroParser.parseMapped(text, source.pages.map { it.name })
    }.onFailure {
        HonmaniLog.w(IO_TAG, "Failed to parse local .mokuro sidecar", it)
    }.getOrDefault(emptyMap())
}

private fun loadTreeMokuro(
    tree: DocumentTree,
    mokuroHandle: String?,
    seriesFolderId: String?,
    chapterFolderId: String?,
    source: MangaChapterSource,
): Map<Int, MangaPageOcr> {
    if (mokuroHandle.isNullOrBlank()) return emptyMap()
    val local = resolveExistingLocalFile(mokuroHandle)
    if (local != null && local.isFile) {
        return loadLocalMokuro(mokuroHandle, source)
    }
    val entryId = findEntryIdByHandle(tree, mokuroHandle, seriesFolderId)
        ?: chapterFolderId?.let { findEntryIdByHandle(tree, mokuroHandle, it) }
        ?: return emptyMap()
    return runCatching {
        val text = tree.open(entryId)?.use {
            it.readBytesAtMost(MokuroParser.MAX_MOKURO_BYTES).toString(Charsets.UTF_8)
        } ?: return emptyMap()
        MokuroParser.parseMapped(text, source.pages.map { it.name })
    }.onFailure {
        HonmaniLog.w(IO_TAG, "Failed to parse tree .mokuro sidecar", it)
    }.getOrDefault(emptyMap())
}

/**
 * Resolves a stored [targetHandle] back to its [DocumentTree] entry ID, checking
 * [preferredParentId] first before falling back to a bounded breadth-first walk.
 */
private fun findEntryIdByHandle(
    tree: DocumentTree,
    targetHandle: String,
    preferredParentId: String?,
    maxDepth: Int = 4,
): String? {
    if (!preferredParentId.isNullOrEmpty()) {
        val direct = tree.children(preferredParentId)
        if (direct != null) {
            for (child in direct) {
                val h = runCatching { tree.handleOf(child.id) }.getOrNull()
                if (h == targetHandle) return child.id
            }
        }
    }

    val queue = ArrayDeque<Pair<String, Int>>()
    queue.add(tree.rootId to 0)
    while (queue.isNotEmpty()) {
        val (folderId, depth) = queue.removeFirst()
        val children = tree.children(folderId) ?: continue
        for (child in children) {
            val h = runCatching { tree.handleOf(child.id) }.getOrNull()
            if (h == targetHandle) return child.id
            if (child.isFolder && depth < maxDepth) {
                queue.add(child.id to (depth + 1))
            }
        }
    }
    return null
}

/** Writes a downscaled JPEG cover thumbnail for a scanned series into `<dataDir>/manga-covers/`. */
internal fun writeSeriesCoverThumbnail(
    dataDir: File,
    tree: DocumentTree,
    scanned: ScannedMangaSeries,
): String? {
    val dest = mangaCoverFile(dataDir, scanned.seriesId)
    val coverEntryId = scanned.coverEntryId
    if (coverEntryId != null) {
        val raw = runCatching {
            tree.open(coverEntryId)?.use { it.readBytesAtMost(MangaArchive.MAX_PAGE_BYTES) }
        }.getOrNull()
        if (raw != null && writeDownscaledCover(raw, dest)) {
            return dest.absolutePath
        }
    }
    if (dest.isFile) return dest.absolutePath
    val firstChapter = scanned.chapters.firstOrNull() ?: return null
    val fallbackBytes = runCatching {
        val src = if (firstChapter.isArchive) {
            MangaArchive.openTreeArchive(tree, firstChapter.entryId)
        } else {
            MangaArchive.openLooseFolder(tree, firstChapter.entryId)
        }
        src.use { it.readPageBytes(0) }
    }.getOrNull()
    if (fallbackBytes != null && writeDownscaledCover(fallbackBytes, dest)) {
        return dest.absolutePath
    }
    return null
}

/** Writes a downscaled JPEG cover thumbnail from page 0 of an imported standalone CBZ. */
/**
 * Copies the archive or PDF [fileName] from [input] into the app and puts it on the shelf: as a chapter of [series] if
 * that is known, else of the series its ComicInfo names, else as one of its own.
 */
internal fun importMangaFile(store: MangaLibraryStore, dataDir: File, input: InputStream, fileName: String, series: String? = null): MangaChapter {
    val file = MangaArchive.importStandaloneCbz(input, fileName, dataDir)
    val stem = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim().ifEmpty { "Manga" }
    try {
        return MangaArchive.openArchive(file).use { archive ->
            require(archive.pageCount > 0) { "No pages" }
            val info = archive.readComicInfo()?.let { if (series != null) it.copy(series = series) else it }
            val own = series ?: stem
            val title = info?.series?.takeIf { it.isNotBlank() } ?: own
            val seriesId = store.findSeriesByTitleOrAlt(title, listOf(own))?.seriesId ?: MangaSeriesId.of(title)
            writeStandaloneCoverThumbnail(dataDir, seriesId, archive)
            store.registerStandaloneImport(seriesTitle = own, chapterTitle = stem, cbzFile = file, comicInfo = info, pageCount = archive.pageCount)
        }
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

internal fun writeStandaloneCoverThumbnail(
    dataDir: File,
    seriesId: String,
    source: MangaChapterSource,
): String? {
    val dest = mangaCoverFile(dataDir, seriesId)
    if (dest.isFile) return dest.absolutePath
    val bytes = runCatching { source.readPageBytes(0) }.getOrNull() ?: return null
    return if (writeDownscaledCover(bytes, dest)) dest.absolutePath else null
}

private fun writeDownscaledCover(rawBytes: ByteArray, dest: File): Boolean {
    return runCatching {
        val decoded = PlatformImages.decode(rawBytes, maxDimension = COVER_MAX_DIMENSION) ?: return false
        val encoded = PlatformImages.encodeJpeg(decoded, quality = COVER_JPEG_QUALITY)
        dest.parentFile?.mkdirs()
        val temp = File(dest.parentFile, "${dest.name}.tmp")
        FileOutputStream(temp).use { it.write(encoded) }
        if (!temp.renameTo(dest)) {
            temp.copyTo(dest, overwrite = true)
            temp.delete()
        }
        true
    }.onFailure {
        HonmaniLog.w(IO_TAG, "Failed to write manga cover thumbnail", it)
    }.getOrDefault(false)
}

/**
 * Saves the picture [bytes] as the cover the reader chose and returns its path; null if it is no picture. A new name
 * each time, so the cover on screen changes.
 */
internal fun writeChosenCover(dataDir: File, seriesId: String, bytes: ByteArray): String? =
    writeMarkedCover(dataDir, seriesId, MangaLibraryStore.CHOSEN_COVER, bytes)

/** The same for a cover found online. */
internal fun writeOnlineCover(dataDir: File, seriesId: String, bytes: ByteArray): String? =
    writeMarkedCover(dataDir, seriesId, MangaLibraryStore.ONLINE_COVER, bytes)

private fun writeMarkedCover(dataDir: File, seriesId: String, mark: String, bytes: ByteArray): String? {
    val dest = File(mangaCoversDir(dataDir), mangaCoverFile(dataDir, seriesId).nameWithoutExtension + mark + System.currentTimeMillis() + ".jpg")
    if (!writeDownscaledCover(bytes, dest)) return null
    deleteMarkedCovers(dataDir, seriesId, mark, except = dest)
    return dest.absolutePath
}

internal fun deleteOnlineCovers(dataDir: File) {
    mangaCoversDir(dataDir).listFiles { file -> MangaLibraryStore.isOnlineCover(file.name) }?.forEach { it.delete() }
}

/** Deletes the covers picked by the reader or found online for one series. */
internal fun deleteReplacedCovers(dataDir: File, seriesId: String) {
    deleteMarkedCovers(dataDir, seriesId, MangaLibraryStore.CHOSEN_COVER)
    deleteMarkedCovers(dataDir, seriesId, MangaLibraryStore.ONLINE_COVER)
}

private fun deleteMarkedCovers(dataDir: File, seriesId: String, mark: String, except: File? = null) {
    val prefix = mangaCoverFile(dataDir, seriesId).nameWithoutExtension + mark
    mangaCoversDir(dataDir).listFiles { file -> file.name.startsWith(prefix) && file != except }?.forEach { it.delete() }
}

/** Opens [chapter] and hands the text recognition of its first [pages] to the scheduler; false if it can't be opened. */
internal suspend fun startChapterOcr(container: HonmaniContainer, chapter: MangaChapter, inAdvance: Boolean, pages: Int = Int.MAX_VALUE): Boolean {
    val store = container.mangaLibraryStore
    val opened = withContext(Dispatchers.IO) {
        runCatching { openChapterInPlace(chapter, store.watchedFolders(), container::openDocumentTree) }
            .onFailure { HonmaniLog.w(IO_TAG, "Could not open chapter for OCR", it) }
            .getOrNull()
    }
    if (opened == null || opened.source.pageCount <= 0) {
        opened?.close()
        return false
    }
    val taken = container.mangaOcrScheduler.enqueue(
        seriesId = chapter.seriesId,
        chapterKey = chapter.canonicalChapterKey,
        chapterTitle = chapter.title,
        pageCount = minOf(opened.source.pageCount, pages),
        pageLoader = { page ->
            withContext(Dispatchers.IO) { runCatching { opened.source.decodePage(page) }.getOrNull() }
        },
        mokuroPages = opened.mokuroPages,
        rightToLeft = store.seriesById(chapter.seriesId)?.readingMode != MangaReadingMode.LTR_PAGED,
        inAdvance = inAdvance,
    )
    if (!taken) {
        opened.close()
        return false
    }
    // The chapter's file is closed once the job has ended.
    container.applicationScope.launch {
        try {
            container.mangaOcrScheduler.state.first { state ->
                state.status != MangaOcrJobStatus.RUNNING ||
                    state.seriesId != chapter.seriesId ||
                    state.chapterKey != chapter.canonicalChapterKey
            }
        } finally {
            runCatching { opened.close() }
        }
    }
    return true
}

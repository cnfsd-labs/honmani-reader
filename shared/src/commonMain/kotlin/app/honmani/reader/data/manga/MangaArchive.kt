package app.honmani.reader.data.manga

import app.honmani.reader.data.BoundedInputStream
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.ocr.PdfPageSource
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.ocr.RgbImage
import app.honmani.reader.data.ocr.openPdfPageSource
import app.honmani.reader.data.readBytesAtMost
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.channels.SeekableByteChannel
import java.util.Locale
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Natural numeric comparator (`page_2.jpg` before `page_10.jpg`, `Ch. 2` before `Ch. 10`) that
 * compares arbitrarily long digit runs without `Long` overflow.
 */
object NaturalOrderComparator : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        val lenA = a.length
        val lenB = b.length
        while (i < lenA && j < lenB) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = i
                while (endA < lenA && a[endA].isDigit()) endA++
                var endB = j
                while (endB < lenB && b[endB].isDigit()) endB++

                var startA = i
                while (startA < endA - 1 && a[startA] == '0') startA++
                var startB = j
                while (startB < endB - 1 && b[startB] == '0') startB++

                val sigLenA = endA - startA
                val sigLenB = endB - startB
                if (sigLenA != sigLenB) return sigLenA.compareTo(sigLenB)

                for (k in 0 until sigLenA) {
                    val d = a[startA + k].compareTo(b[startB + k])
                    if (d != 0) return d
                }

                val rawLenA = endA - i
                val rawLenB = endB - j
                if (rawLenA != rawLenB) return rawLenA.compareTo(rawLenB)

                i = endA
                j = endB
            } else {
                val la = ca.lowercaseChar()
                val lb = cb.lowercaseChar()
                if (la != lb) return la.compareTo(lb)
                i++
                j++
            }
        }
        val lengthCmp = (lenA - i).compareTo(lenB - j)
        return if (lengthCmp != 0) lengthCmp else a.compareTo(b)
    }
}

/** Enough for the smallest furigana of a scan, and no more memory than an old phone has. */
const val MAX_PAGE_PIXELS = 16_000_000L

/** Reference to one sorted page inside a manga chapter (archive entry or loose image file). */
data class MangaPageRef(
    val index: Int,
    val name: String,
    val entryId: String,
)

/**
 * In-place reader for a single manga chapter (`.cbz`/`.zip` archive or loose image folder).
 * Never copies watched chapter files to private storage.
 */
interface MangaChapterSource : AutoCloseable {
    val pages: List<MangaPageRef>
    val pageCount: Int get() = pages.size

    fun readComicInfo(): ComicInfo?

    fun readPageBytes(pageIndex: Int): ByteArray?

    fun decodePage(pageIndex: Int, maxDimension: Int = 0): RgbImage? {
        val bytes = readPageBytes(pageIndex) ?: return null
        return PlatformImages.decode(bytes, maxDimension, MAX_PAGE_PIXELS)
    }
}

/**
 * Opens `.cbz`/`.zip` archives and loose image folders in place, with natural numeric page sorting,
 * safe zip entry bounds, and optional standalone `.cbz` import for manually picked files.
 */
object MangaArchive {
    const val MAX_PAGE_BYTES = 32 * 1024 * 1024
    const val MAX_IMPORT_CBZ_BYTES = 512L * 1024 * 1024
    private const val MAX_ZIP_ENTRIES = 10_000
    private const val TAG = "Honmani.manga.archive"

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
    private val ARCHIVE_EXTENSIONS = setOf("cbz", "zip")

    /** The longest side of a PDF's page as a picture: sharp when zoomed, and about what scans have. */
    private const val PDF_PAGE_SIDE = 2_000

    /** Returns true for supported page images (`.jpg`, `.jpeg`, `.png`, `.webp`), ignoring macOS/hidden junk. */
    fun isSupportedImageName(pathOrName: String): Boolean {
        if (isIgnoredEntry(pathOrName)) return false
        val ext = pathOrName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in IMAGE_EXTENSIONS
    }

    /** Returns true for `.cbz` or `.zip` chapter archives, ignoring hidden/macOS entries. */
    fun isArchiveFileName(name: String): Boolean {
        if (isIgnoredEntry(name)) return false
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in ARCHIVE_EXTENSIONS
    }

    fun isPdfFileName(name: String): Boolean = !isIgnoredEntry(name) && name.endsWith(".pdf", ignoreCase = true)

    /** A file that is a chapter or a volume: an archive or a PDF. */
    fun isChapterFileName(name: String): Boolean = isArchiveFileName(name) || isPdfFileName(name)

    /** Returns true for standard Mihon/series cover filenames (`cover.jpg`, `cover.png`, `cover.webp`). */
    fun isCoverImageName(name: String): Boolean {
        val base = name.substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.ROOT)
        return base == "cover.jpg" || base == "cover.jpeg" || base == "cover.png" || base == "cover.webp"
    }

    /** Returns true for `ComicInfo.xml` (case-insensitive). */
    fun isComicInfoName(pathOrName: String): Boolean {
        if (isIgnoredEntry(pathOrName)) return false
        val base = pathOrName.substringAfterLast('/').substringAfterLast('\\')
        return base.equals("ComicInfo.xml", ignoreCase = true)
    }

    /** Returns true for `.mokuro` OCR sidecar files. */
    fun isMokuroFileName(name: String): Boolean {
        if (isIgnoredEntry(name)) return false
        return name.lowercase(Locale.ROOT).endsWith(".mokuro")
    }

    /** Returns true for `__MACOSX`, dot-prefixed hidden entries, `.DS_Store`, and `Thumbs.db`. */
    fun isIgnoredEntry(pathOrName: String): Boolean {
        val normalized = pathOrName.replace('\\', '/')
        if (normalized.isBlank()) return true
        val segments = normalized.split('/')
        for (segment in segments) {
            if (segment.isEmpty()) continue
            if (segment == "__MACOSX" || segment.startsWith(".") ||
                segment.equals("Thumbs.db", ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    /** Opens a local `.cbz`/`.zip` in place via random-access [ZipFile], or a PDF. */
    fun openArchive(file: File): MangaChapterSource =
        if (isPdfFileName(file.name)) PdfChapterSource(openPdfPageSource(file)) else LocalZipChapterSource(file)

    /**
     * Opens a `.cbz`/`.zip` archive in place. When [localFile] exists on disk, uses random-access
     * [ZipFile]; otherwise indexes entry names in one pass over [openStream] and streams only the
     * requested page entry on demand without buffering the whole archive in memory. [openChannel]
     * spares that pass where the platform can seek in the file.
     */
    fun openArchive(
        openStream: () -> InputStream?,
        localFile: File? = null,
        openChannel: () -> SeekableByteChannel? = { null },
    ): MangaChapterSource {
        if (localFile != null && localFile.isFile) {
            return openArchive(localFile)
        }
        openChannel()?.let { channel ->
            try {
                return SeekableZipChapterSource(SeekableZip(channel, MAX_ZIP_ENTRIES))
            } catch (e: IOException) {
                runCatching { channel.close() }
                HonmaniLog.i(TAG, "Reading an archive from the start: ${e.message}")
            } catch (t: Throwable) {
                runCatching { channel.close() }
                throw t
            }
        }
        return StreamZipChapterSource(openStream)
    }

    /** Opens a `.cbz`/`.zip` entry inside a [DocumentTree] in place without copying. */
    fun openTreeArchive(tree: DocumentTree, entryId: String): MangaChapterSource {
        val handle = runCatching { tree.handleOf(entryId) }.getOrNull()
        val localFile = resolveLocalFile(handle)
        if (localFile == null && handle != null && isPdfFileName(handle.substringAfterLast("%2F").substringAfterLast('/'))) {
            return PdfChapterSource(tree.openPdf(entryId) ?: throw IOException("Could not open the PDF"))
        }
        return openArchive(
            openStream = { tree.open(entryId) },
            localFile = localFile,
            openChannel = { tree.openChannel(entryId) },
        )
    }

    /** Opens a loose image chapter folder inside a [DocumentTree] in place without copying. */
    fun openLooseFolder(tree: DocumentTree, folderId: String): MangaChapterSource =
        TreeFolderChapterSource(tree, folderId)

    /** Opens a local directory of loose page images directly. */
    fun openLooseFolder(dir: File): MangaChapterSource = LocalFolderChapterSource(dir)

    /**
     * Copies ONLY a manually picked standalone `.cbz` or PDF file into `<destDir>/manga-imports/`.
     * Watched/Mihon folders must NEVER call this method.
     */
    fun importStandaloneCbz(
        sourceStream: InputStream,
        displayName: String,
        destDir: File,
    ): File {
        val importsDir = File(destDir, "manga-imports")
        importsDir.mkdirs()

        val rawBase = displayName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.')
            .trim()
        val safeBase = rawBase.replace(Regex("[^A-Za-z0-9._\\-\\p{L}\\p{N} ]"), "_")
            .trim()
            .take(80)
            .ifEmpty { "manga" }

        val extension = if (isPdfFileName(displayName)) "pdf" else "cbz"
        var target = File(importsDir, "$safeBase.$extension")
        var suffix = 2
        while (target.exists()) {
            target = File(importsDir, "$safeBase ($suffix).$extension")
            suffix++
        }

        val temp = File(importsDir, "${target.name}.tmp")
        try {
            BoundedInputStream(sourceStream, MAX_IMPORT_CBZ_BYTES).use { bounded ->
                FileOutputStream(temp).use { out ->
                    bounded.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            return target
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    internal fun resolveLocalFile(handle: String?): File? {
        if (handle.isNullOrBlank()) return null
        if (handle.startsWith("content://") || handle.startsWith("file://")) return null
        val candidate = File(handle)
        return candidate.takeIf { it.exists() }
    }

    /** The pages of a PDF, drawn when they are wanted. */
    private class PdfChapterSource(private val pdf: PdfPageSource) : MangaChapterSource {
        override val pages: List<MangaPageRef> = List(pdf.pageCount) { MangaPageRef(index = it, name = "${it + 1}.jpg", entryId = "${it + 1}") }

        override fun readComicInfo(): ComicInfo? = null

        override fun readPageBytes(pageIndex: Int): ByteArray? = decodePage(pageIndex)?.let { PlatformImages.encodeJpeg(it, quality = 92) }

        override fun decodePage(pageIndex: Int, maxDimension: Int): RgbImage? {
            if (pageIndex !in pages.indices) return null
            // Scans come in any size on paper; only how many pixels they get matters.
            return pdf.renderPage(pageIndex, dpi = 1_200, maxDimension = if (maxDimension > 0) maxDimension else PDF_PAGE_SIDE)
        }

        override fun close() = pdf.close()
    }

    /** Japanese Windows writes the names in Shift_JIS without saying so, which Java refuses as broken UTF-8. Only their order and ending count here. */
    private val ANY_NAMES = Charsets.ISO_8859_1

    private fun openZip(file: File): ZipFile {
        try {
            val zip = ZipFile(file)
            try {
                // Android reads the names only now.
                zip.entries().asSequence().take(MAX_ZIP_ENTRIES).forEach { it.name }
                return zip
            } catch (e: Exception) {
                zip.close()
                throw e
            }
        } catch (_: ZipException) {
            return ZipFile(file, ANY_NAMES)
        } catch (_: IllegalArgumentException) {
            return ZipFile(file, ANY_NAMES)
        }
    }

    private class LocalZipChapterSource(file: File) : MangaChapterSource {
        private val zip = openZip(file)
        private val comicInfoEntryName: String?
        override val pages: List<MangaPageRef>

        init {
            try {
                val imageNames = ArrayList<String>()
                var comicInfo: String? = null
                val entries = zip.entries()
                var count = 0
                while (entries.hasMoreElements()) {
                    if (++count > MAX_ZIP_ENTRIES) {
                        throw IllegalArgumentException("Archive has more than $MAX_ZIP_ENTRIES entries")
                    }
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (isIgnoredEntry(name)) continue
                    if (comicInfo == null && isComicInfoName(name)) {
                        comicInfo = name
                    } else if (isSupportedImageName(name)) {
                        imageNames.add(name)
                    }
                }
                imageNames.sortWith(NaturalOrderComparator)
                comicInfoEntryName = comicInfo
                pages = imageNames.mapIndexed { idx, name ->
                    MangaPageRef(index = idx, name = name, entryId = name)
                }
            } catch (t: Throwable) {
                runCatching { zip.close() }
                throw t
            }
        }

        override fun readComicInfo(): ComicInfo? {
            val name = comicInfoEntryName ?: return null
            val entry = zip.getEntry(name) ?: return null
            return try {
                zip.getInputStream(entry).use { ComicInfoParser.parse(it) }
            } catch (e: Exception) {
                HonmaniLog.w(TAG, "Failed to parse ComicInfo.xml in archive", e)
                null
            }
        }

        override fun readPageBytes(pageIndex: Int): ByteArray? {
            val ref = pages.getOrNull(pageIndex) ?: return null
            val entry = zip.getEntry(ref.entryId) ?: return null
            return zip.getInputStream(entry).use { it.readBytesAtMost(MAX_PAGE_BYTES) }
        }

        override fun close() {
            runCatching { zip.close() }
        }
    }

    private class SeekableZipChapterSource(private val zip: SeekableZip) : MangaChapterSource {
        private val comicInfoEntryName = zip.names.firstOrNull(::isComicInfoName)
        override val pages: List<MangaPageRef> = zip.names
            .filter(::isSupportedImageName)
            .sortedWith(NaturalOrderComparator)
            .mapIndexed { idx, name -> MangaPageRef(index = idx, name = name, entryId = name) }

        override fun readComicInfo(): ComicInfo? = try {
            comicInfoEntryName?.let(zip::open)?.use { ComicInfoParser.parse(it) }
        } catch (e: Exception) {
            HonmaniLog.w(TAG, "Failed to parse ComicInfo.xml in archive", e)
            null
        }

        override fun readPageBytes(pageIndex: Int): ByteArray? =
            pages.getOrNull(pageIndex)?.let { zip.open(it.entryId) }?.use { it.readBytesAtMost(MAX_PAGE_BYTES) }

        override fun close() {
            runCatching { zip.close() }
        }
    }

    private class StreamZipChapterSource(
        private val openStream: () -> InputStream?,
    ) : MangaChapterSource {
        private val comicInfoEntryName: String?
        override val pages: List<MangaPageRef>

        private var names = Charsets.UTF_8

        init {
            val (images, info) = try {
                list()
            } catch (_: ZipException) {
                names = ANY_NAMES
                list()
            } catch (_: IllegalArgumentException) {
                names = ANY_NAMES
                list()
            }
            comicInfoEntryName = info
            pages = images.mapIndexed { idx, name -> MangaPageRef(index = idx, name = name, entryId = name) }
        }

        /** The pictures in order, and the ComicInfo file. */
        private fun list(): Pair<List<String>, String?> {
            val imageNames = ArrayList<String>()
            var comicInfo: String? = null
            openStream()?.use { raw ->
                ZipInputStream(raw, names).use { zis ->
                    var count = 0
                    while (true) {
                        if (++count > MAX_ZIP_ENTRIES) {
                            throw IllegalArgumentException("Archive has more than $MAX_ZIP_ENTRIES entries")
                        }
                        val entry = zis.nextEntry ?: break
                        if (!entry.isDirectory) {
                            val name = entry.name
                            if (!isIgnoredEntry(name)) {
                                if (comicInfo == null && isComicInfoName(name)) {
                                    comicInfo = name
                                } else if (isSupportedImageName(name)) {
                                    imageNames.add(name)
                                }
                            }
                        }
                        zis.closeEntry()
                    }
                }
            }
            imageNames.sortWith(NaturalOrderComparator)
            return imageNames to comicInfo
        }

        override fun readComicInfo(): ComicInfo? {
            val target = comicInfoEntryName ?: return null
            val bytes = readEntryBytes(target, ComicInfoParser.MAX_XML_BYTES) ?: return null
            return try {
                ComicInfoParser.parse(bytes)
            } catch (e: Exception) {
                HonmaniLog.w(TAG, "Failed to parse ComicInfo.xml from stream archive", e)
                null
            }
        }

        override fun readPageBytes(pageIndex: Int): ByteArray? {
            val ref = pages.getOrNull(pageIndex) ?: return null
            return readEntryBytes(ref.entryId, MAX_PAGE_BYTES)
        }

        private fun readEntryBytes(targetName: String, limit: Int): ByteArray? {
            val raw = openStream() ?: return null
            return raw.use { stream ->
                ZipInputStream(stream, names).use { zis ->
                    var entry = zis.nextEntry
                    var count = 0
                    while (entry != null) {
                        if (++count > MAX_ZIP_ENTRIES) {
                            throw IllegalArgumentException("Archive has more than $MAX_ZIP_ENTRIES entries")
                        }
                        if (!entry.isDirectory && entry.name == targetName) {
                            return@use zis.readBytesAtMost(limit)
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                    null
                }
            }
        }

        override fun close() = Unit
    }

    private class TreeFolderChapterSource(
        private val tree: DocumentTree,
        folderId: String,
    ) : MangaChapterSource {
        private val comicInfoEntryId: String?
        override val pages: List<MangaPageRef>

        init {
            val children = tree.children(folderId).orEmpty()
            comicInfoEntryId = children.firstOrNull { !it.isFolder && isComicInfoName(it.name) }?.id
            pages = children
                .filter { !it.isFolder && isSupportedImageName(it.name) }
                .sortedWith(compareBy(NaturalOrderComparator) { it.name })
                .mapIndexed { idx, entry ->
                    MangaPageRef(index = idx, name = entry.name, entryId = entry.id)
                }
        }

        override fun readComicInfo(): ComicInfo? {
            val id = comicInfoEntryId ?: return null
            return try {
                tree.open(id)?.use { ComicInfoParser.parse(it) }
            } catch (e: Exception) {
                HonmaniLog.w(TAG, "Failed to parse ComicInfo.xml in folder", e)
                null
            }
        }

        override fun readPageBytes(pageIndex: Int): ByteArray? {
            val ref = pages.getOrNull(pageIndex) ?: return null
            return tree.open(ref.entryId)?.use { it.readBytesAtMost(MAX_PAGE_BYTES) }
        }

        override fun close() = Unit
    }

    private class LocalFolderChapterSource(dir: File) : MangaChapterSource {
        private val comicInfoFile: File?
        private val pageFiles: List<File>
        override val pages: List<MangaPageRef>

        init {
            val files = dir.listFiles().orEmpty().filter { it.isFile }
            comicInfoFile = files.firstOrNull { isComicInfoName(it.name) }
            pageFiles = files
                .filter { isSupportedImageName(it.name) }
                .sortedWith(compareBy(NaturalOrderComparator) { it.name })
            pages = pageFiles.mapIndexed { idx, file ->
                MangaPageRef(index = idx, name = file.name, entryId = file.absolutePath)
            }
        }

        override fun readComicInfo(): ComicInfo? {
            val file = comicInfoFile ?: return null
            return try {
                file.inputStream().use { ComicInfoParser.parse(it) }
            } catch (e: Exception) {
                HonmaniLog.w(TAG, "Failed to parse ComicInfo.xml in directory", e)
                null
            }
        }

        override fun readPageBytes(pageIndex: Int): ByteArray? {
            val file = pageFiles.getOrNull(pageIndex) ?: return null
            return file.inputStream().use { it.readBytesAtMost(MAX_PAGE_BYTES) }
        }

        override fun close() = Unit
    }
}

package app.honmani.reader.data.library

import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.isConstraintViolation
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Copies book files into the library: [booksDir] holds the books (named by content hash),
 * [coversDir] their cover images. Imports run one at a time.
 */
class BookImporter(
    private val dao: BookDao,
    private val booksDir: File,
    private val coversDir: File,
    private val now: () -> Long = System::currentTimeMillis,
    /**
     * Called by [restoreFor] with a new book; returns it with what a restored backup kept for it
     * (its progress, see `Backup.onBookAdded`).
     */
    private val restore: suspend (BookEntity) -> BookEntity = { it },
    /** Larger files are refused while they are copied ([MAX_BOOK_BYTES]). */
    private val maxBytes: Long = MAX_BOOK_BYTES,
) {
    private val mutex = Mutex()

    sealed interface Result {
        data class Added(val book: BookEntity) : Result

        data class AlreadyInLibrary(val book: BookEntity) : Result

        /** Neither an EPUB nor a text file. */
        data object Unsupported : Result

        /** An EPUB that cannot be read, or a file that could not be copied. */
        data object Unreadable : Result

        /** Copy protected (DRM): the pages are encrypted, only the shop's own app can open it. */
        data object CopyProtected : Result

        /** Larger than [MAX_BOOK_BYTES]: a video or archive by mistake, or a book too big to keep. */
        data object TooLarge : Result

        /** The phone's storage is full: the book could not be copied. */
        data object NoSpace : Result
    }

    /**
     * Adds the book in [input]; [displayName] is the file's name as the user sees it. [source] and
     * [sourceId] say where it came from (an OPDS entry id for catalogue downloads).
     */
    suspend fun import(
        input: InputStream,
        displayName: String,
        source: BookSource = BookSource.FILE,
        sourceId: String? = null,
    ): Result = mutex.withLock {
        withContext(Dispatchers.IO) { orUnreadable { importLocked(input, displayName, source, sourceId) } }
    }

    /**
     * Imports a generated EPUB file (e.g., from OCR of a PDF) under [sourceHash] as its content
     * hash, rather than hashing [epubFile], so re-importing the same source file deduplicates
     * immediately without re-running OCR.
     */
    suspend fun importGeneratedEpub(
        epubFile: File,
        sourceHash: String,
        displayName: String,
        source: BookSource = BookSource.FILE,
        sourceId: String? = null,
    ): Result = mutex.withLock {
        withContext(Dispatchers.IO) {
            orUnreadable { importGeneratedEpubLocked(epubFile, sourceHash, displayName, source, sourceId) }
        }
    }

    /** A book nothing here foresaw is one more unreadable book, not the end of the app. */
    private inline fun orUnreadable(import: () -> Result): Result = try {
        import()
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        HonmaniLog.w("Honmani.import", "A book could not be added", e)
        Result.Unreadable
    }

    private suspend fun importGeneratedEpubLocked(
        epubFile: File,
        sourceHash: String,
        displayName: String,
        source: BookSource,
        sourceId: String?,
    ): Result {
        if (!HEX_SHA256.matches(sourceHash)) return Result.Unreadable
        dao.findByHash(sourceHash)?.let { return Result.AlreadyInLibrary(it) }
        if (!epubFile.isFile) return Result.Unreadable
        if (epubFile.length() > maxBytes) return Result.TooLarge
        val metadata = try {
            EpubMetadata.read(epubFile).also { if (isCopyProtected(epubFile)) return Result.CopyProtected }
        } catch (_: InvalidEpubException) {
            return Result.Unreadable
        } catch (e: IOException) {
            return unreadableOrNoSpace(e)
        }
        booksDir.mkdirs()
        coversDir.mkdirs()
        val temp = try {
            File.createTempFile("import", ".tmp", booksDir)
        } catch (e: IOException) {
            return unreadableOrNoSpace(e)
        }
        try {
            try {
                epubFile.inputStream().use { input -> copyAtMost(input, temp, maxBytes) }
            } catch (_: TooLargeException) {
                return Result.TooLarge
            } catch (e: Exception) {
                return unreadableOrNoSpace(e)
            }
            val bookFile = File(booksDir, "$sourceHash.${BookFormat.EPUB.extension}")
            if (!moveIntoPlace(temp, bookFile)) return Result.Unreadable
            val coverFileName = saveCover(sourceHash, metadata.cover)
            val book = BookEntity(
                contentHash = sourceHash,
                title = metadata.title ?: titleFromFileName(displayName),
                author = metadata.author,
                format = BookFormat.EPUB,
                fileName = bookFile.name,
                coverFileName = coverFileName,
                source = source,
                sourceId = sourceId,
                addedAt = now(),
            )
            val added = try {
                dao.insert(book).let { id -> dao.find(id) ?: book.copy(id = id) }
            } catch (e: Exception) {
                if (e.isConstraintViolation()) {
                    return dao.findByHash(sourceHash)?.let { Result.AlreadyInLibrary(it) } ?: Result.Unreadable
                }
                bookFile.delete()
                coverFileName?.let { File(coversDir, it).delete() }
                throw e
            }
            return Result.Added(added)
        } finally {
            temp.delete()
        }
    }

    private suspend fun importLocked(
        input: InputStream,
        displayName: String,
        source: BookSource,
        sourceId: String?,
    ): Result {
        booksDir.mkdirs()
        coversDir.mkdirs()
        val temp = try {
            File.createTempFile("import", ".tmp", booksDir)
        } catch (e: IOException) {
            // Storage full or not writable: the book can't be copied.
            return unreadableOrNoSpace(e)
        }
        try {
            val (hash, head) = try {
                copyAndHash(input, temp, maxBytes)
            } catch (_: TooLargeException) {
                return Result.TooLarge
            } catch (e: Exception) {
                // IOException, or whatever another app's content provider throws while reading.
                return unreadableOrNoSpace(e)
            }
            var format = formatOf(displayName, head) ?: return Result.Unsupported
            dao.findByHash(hash)?.let { return Result.AlreadyInLibrary(it) }

            val metadata = when (format) {
                BookFormat.EPUB -> try {
                    EpubMetadata.read(temp).also { if (isCopyProtected(temp)) return Result.CopyProtected }
                } catch (_: InvalidEpubException) {
                    return Result.Unreadable
                }
                BookFormat.TXT -> {
                    // The library keeps text as UTF-8, and Aozora Bunko texts as EPUBs so their
                    // furigana show as ruby. The hash above stays that of the original file.
                    val aozora = try {
                        convertText(temp, hash, displayName)
                    } catch (e: IOException) {
                        return unreadableOrNoSpace(e)
                    } catch (e: OutOfMemoryError) {
                        // A huge text file: report it as unreadable instead of crashing.
                        HonmaniLog.w("Honmani.library", "Not enough memory to import a text file", e)
                        return Result.Unreadable
                    }
                    aozora?.let {
                        format = BookFormat.EPUB
                        EpubMetadata(title = it.title, author = it.author, cover = null)
                    }
                }
            }

            val bookFile = File(booksDir, "$hash.${format.extension}")
            if (!moveIntoPlace(temp, bookFile)) return Result.Unreadable
            val coverFileName = saveCover(hash, metadata?.cover)

            val book = BookEntity(
                contentHash = hash,
                title = metadata?.title ?: titleFromFileName(displayName),
                author = metadata?.author,
                format = format,
                fileName = bookFile.name,
                coverFileName = coverFileName,
                source = source,
                sourceId = sourceId,
                addedAt = now(),
            )
            val added = try {
                // As stored: the DAO stamps updated_at.
                dao.insert(book).let { id -> dao.find(id) ?: book.copy(id = id) }
            } catch (e: Exception) {
                if (e.isConstraintViolation()) {
                    // Imports are serialized, so this only happens if the row appeared meanwhile.
                    return dao.findByHash(hash)?.let { Result.AlreadyInLibrary(it) } ?: Result.Unreadable
                }
                // No row, so no owner for the files: don't leave them behind.
                bookFile.delete()
                coverFileName?.let { File(coversDir, it).delete() }
                throw e
            }
            return Result.Added(added)
        } finally {
            temp.delete()
        }
    }

    private fun saveCover(hash: String, cover: EpubMetadata.Cover?): String? = cover?.let { image ->
        val name = "$hash.${image.extension}"
        val part = File(coversDir, "$name.tmp")
        try {
            part.writeBytes(image.bytes)
            if (moveIntoPlace(part, File(coversDir, name))) name else null
        } catch (_: IOException) {
            null
        } finally {
            part.delete()
        }
    }

    private fun moveIntoPlace(temp: File, target: File): Boolean = try {
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        true
    } catch (_: IOException) {
        false
    }

    /** A failed copy: [Result.NoSpace] if storage is full, else [Result.Unreadable]. */
    private fun unreadableOrNoSpace(e: Throwable): Result =
        if (FailureReason.ofStorage(e) == FailureReason.NO_SPACE) Result.NoSpace else Result.Unreadable

    /**
     * Gives [book], just added and kept (handed to the reader), what a restored backup kept for it,
     * and returns it as it is now. Not part of [import]: the restore moves statistics to the book
     * for good, so a book the reader then rejects (and the library deletes) must not get them.
     */
    suspend fun restoreFor(book: BookEntity): BookEntity = try {
        // Off the main thread, as in the import: the restore reads and writes a file.
        withContext(Dispatchers.IO) { restore(book) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        HonmaniLog.w("Honmani.library", "Restoring a backup's data for an added book failed", e)
        // The book is in; only what a backup kept for it is missing.
        book
    }

    /**
     * Rewrites the text file [file] as UTF-8, or as an EPUB if it is an Aozora Bunko text (the
     * book is returned then, else null). The file is decoded once.
     */
    private fun convertText(file: File, hash: String, displayName: String): AozoraBook? {
        val decoded = TextEncoding.read(file)
        val text = decoded.text
        if (!AozoraText.isAozora(text)) {
            if (decoded.rewrite) file.writeText(text, Charsets.UTF_8)
            return null
        }
        val book = AozoraText.parse(text, fallbackTitle = titleFromFileName(displayName))
        AozoraEpub.write(book, identifier = "urn:sha256:$hash", target = file)
        return book
    }

    /**
     * Deletes copies an import left behind when the app was killed half way (both temp files and
     * hashed book/cover files with no database row). Waits for a running import, so it never
     * removes the file of one in progress.
     */
    suspend fun sweepTemporaryFiles() = mutex.withLock {
        val books = dao.observeAll().first()
        val keptBooks = books.mapTo(HashSet()) { it.fileName }
        val keptCovers = books.mapNotNullTo(HashSet()) { it.coverFileName }
        withContext(Dispatchers.IO) {
            booksDir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                val isTemp = file.name.startsWith("import") && file.name.endsWith(".tmp")
                val isOrphan = HASH_FILE.matches(file.name) && file.name !in keptBooks
                if (isTemp || isOrphan) file.delete()
            }
            coversDir.listFiles()?.forEach { file ->
                if (!file.isFile) return@forEach
                val isTemp = file.name.endsWith(".tmp")
                val isOrphan = HASH_FILE.matches(file.name) && file.name !in keptCovers
                if (isTemp || isOrphan) file.delete()
            }
        }
    }

    /** Removes the book's files; the caller removes the row. */
    fun deleteFiles(book: BookEntity) {
        File(booksDir, book.fileName).delete()
        book.coverFileName?.let { File(coversDir, it).delete() }
    }

    fun bookFile(book: BookEntity): File = File(booksDir, book.fileName)

    fun coverFile(book: BookEntity): File? = book.coverFileName?.let { File(coversDir, it) }

    private class TooLargeException : IOException()

    companion object {
        private const val HEAD_SIZE = 4

        /**
         * The largest book file the library takes: generous for EPUBs full of images (manga, art
         * books), small enough that a video picked by mistake doesn't fill the phone's storage.
         */
        const val MAX_BOOK_BYTES = 200L * 1024 * 1024

        /**
         * Copies [input] to [target]; returns the SHA-256 (hex) and the first bytes. Stops with a
         * [TooLargeException] as soon as more than [maxBytes] came (the caller deletes [target]).
         */
        private fun copyAndHash(input: InputStream, target: File, maxBytes: Long): Pair<String, ByteArray> {
            val digest = MessageDigest.getInstance("SHA-256")
            var head = ByteArray(0)
            var total = 0L
            target.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw TooLargeException()
                    if (head.size < HEAD_SIZE) {
                        head += buffer.copyOf(minOf(read, HEAD_SIZE - head.size))
                    }
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) } to head
        }

        /** Copies [input] to [target], throwing [TooLargeException] if more than [maxBytes] arrive. */
        private fun copyAtMost(input: InputStream, target: File, maxBytes: Long) {
            var total = 0L
            target.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 8)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw TooLargeException()
                    output.write(buffer, 0, read)
                }
            }
        }

        /** Matches a lowercase 64-character SHA-256 hex digest. */
        private val HEX_SHA256 = Regex("^[0-9a-f]{64}$")

        /** Matches `<sha256>.<ext>` book and cover files written by [import]. */
        private val HASH_FILE = Regex("^[0-9a-f]{64}\\.[a-z0-9]+$")

        /** By extension; a file without a known one counts as an EPUB if it is a zip. */
        fun formatOf(displayName: String, head: ByteArray): BookFormat? {
            val extension = displayName.substringAfterLast('.', "").lowercase()
            BookFormat.entries.firstOrNull { it.extension == extension }?.let { return it }
            val isZip = head.size >= 2 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
            return if (isZip && '.' !in displayName) BookFormat.EPUB else null
        }

        fun titleFromFileName(displayName: String): String {
            val extension = displayName.substringAfterLast('.', "").lowercase()
            val base = if (BookFormat.entries.any { it.extension == extension }) {
                displayName.substringBeforeLast('.')
            } else {
                displayName
            }
            return base.trim().ifEmpty { displayName }
        }
    }
}

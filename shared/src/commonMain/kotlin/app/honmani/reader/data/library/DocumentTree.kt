package app.honmani.reader.data.library

import app.honmani.reader.data.ocr.PdfPageSource
import java.io.InputStream
import java.nio.channels.SeekableByteChannel

/**
 * One entry of a folder in a [DocumentTree]: [id] is the document id inside the tree. [size] and
 * [modified] are what the provider reports (-1 / 0 if it does not), to tell a changed file apart.
 */
data class TreeEntry(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val size: Long = -1,
    val modified: Long = 0,
)

/**
 * A folder the user picked, with its subfolders: what the folder import and the library export
 * need, so they can be tested with a fake. All calls block; call them off the main thread.
 */
interface DocumentTree {
    val rootId: String

    /** The entries of folder [folderId]; null if it cannot be read. */
    fun children(folderId: String): List<TreeEntry>?

    /** Opaque platform handle (e.g. content URI string on Android, absolute path on JVM) for [id]. */
    fun handleOf(id: String): String

    /** Opens file [id] for reading; null if it cannot be read. */
    fun open(id: String): InputStream?

    /** Opens file [id] for reading at any position; null if this folder's provider cannot (use [open]). */
    fun openChannel(id: String): SeekableByteChannel? = null

    /** Opens the PDF [id] to draw its pages; null if it cannot be read, or if [handleOf] is a path that says where it is. */
    fun openPdf(id: String): PdfPageSource? = null

    /** Makes a new file in folder [folderId] (the provider may change the name); null if it cannot. */
    fun createFile(folderId: String, mimeType: String, name: String): String?

    /** Deletes a file, or an empty folder. False if it could not; never throws. */
    fun delete(handle: String): Boolean
}

/**
 * The id of the entry whose [DocumentTree.handleOf] is [handle]: looked for in folder [parentId] first, then in every
 * folder down to [maxDepth]; null if it is not there.
 */
fun DocumentTree.idOf(handle: String, parentId: String?, maxDepth: Int = 4): String? {
    fun among(entries: List<TreeEntry>) = entries.firstOrNull { runCatching { handleOf(it.id) }.getOrNull() == handle }?.id
    if (!parentId.isNullOrEmpty()) children(parentId)?.let(::among)?.let { return it }
    val queue = ArrayDeque(listOf(rootId to 0))
    while (queue.isNotEmpty()) {
        val (folder, depth) = queue.removeFirst()
        val entries = children(folder) ?: continue
        among(entries)?.let { return it }
        if (depth < maxDepth) entries.filter { it.isFolder }.mapTo(queue) { it.id to depth + 1 }
    }
    return null
}

package app.honmani.reader.data.library

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import app.honmani.reader.data.ocr.AndroidPdfPageSource
import app.honmani.reader.data.ocr.PdfPageSource
import app.honmani.reader.platform.HonmaniLog
import java.io.InputStream
import java.nio.channels.SeekableByteChannel

/** A [DocumentTree] on a tree address from `OpenDocumentTree`; needs no permission beyond the pick. */
class ResolverDocumentTree(private val resolver: ContentResolver, private val tree: Uri) : DocumentTree {
    override val rootId: String = DocumentsContract.getTreeDocumentId(tree)

    override fun children(folderId: String): List<TreeEntry>? = try {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        resolver.query(uri, columns, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    add(
                        TreeEntry(
                            id = id,
                            name = cursor.getString(1).orEmpty(),
                            isFolder = cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR,
                            size = if (cursor.isNull(3)) -1 else cursor.getLong(3),
                            modified = if (cursor.isNull(4)) 0 else cursor.getLong(4),
                        ),
                    )
                }
            }
        }
    } catch (e: Exception) {
        // SecurityException, or whatever the other app's provider throws.
        HonmaniLog.w("Honmani.library", "Could not list a folder", e)
        null
    }

    /** The Android content URI for document [id] inside this tree. */
    fun uriOf(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    override fun handleOf(id: String): String = uriOf(id).toString()

    override fun open(id: String): InputStream? = try {
        resolver.openInputStream(uriOf(id))
    } catch (e: Exception) {
        HonmaniLog.w("Honmani.library", "Could not read a file in the chosen folder", e)
        null
    }

    override fun openPdf(id: String): PdfPageSource? = try {
        resolver.openFileDescriptor(uriOf(id), "r")?.let { AndroidPdfPageSource(it) }
    } catch (e: Exception) {
        HonmaniLog.w("Honmani.library", "Could not open a PDF in the chosen folder", e)
        null
    }

    override fun openChannel(id: String): SeekableByteChannel? = try {
        val file = resolver.openFileDescriptor(uriOf(id), "r")
        // A pipe (a cloud provider) has no size and cannot seek.
        if (file == null || file.statSize < 0) {
            file?.close()
            null
        } else {
            ParcelFileDescriptor.AutoCloseInputStream(file).channel
        }
    } catch (e: Exception) {
        HonmaniLog.w("Honmani.library", "Could not open a file in the chosen folder", e)
        null
    }

    override fun createFile(folderId: String, mimeType: String, name: String): String? = try {
        DocumentsContract.createDocument(resolver, uriOf(folderId), mimeType, name)?.toString()
    } catch (e: Exception) {
        HonmaniLog.w("Honmani.library", "Could not create a file in the chosen folder", e)
        null
    }

    override fun delete(handle: String): Boolean = try {
        DocumentsContract.deleteDocument(resolver, Uri.parse(handle))
    } catch (e: Exception) {
        HonmaniLog.w("Honmani.library", "Could not delete a file in the chosen folder", e)
        false
    }
}

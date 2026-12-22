package app.honmani.reader.data.library

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.ui.library.PickedFile

 /** Opens a file the user picked; null if its app won't give it (its errors must not close Honmani). */
 fun openPickedFile(resolver: ContentResolver, uri: Uri): PickedFile? = try {
     val rawName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
         ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
         ?: uri.lastPathSegment
         ?: "book"
     val mime = runCatching { resolver.getType(uri) }.getOrNull()
     val name = when {
         '.' in rawName -> rawName
         mime.equals("application/pdf", ignoreCase = true) -> "$rawName.pdf"
         mime.equals("application/vnd.comicbook+zip", ignoreCase = true) ||
             mime.equals("application/x-cbz", ignoreCase = true) -> "$rawName.cbz"
         else -> rawName
     }
     resolver.openInputStream(uri)?.let { PickedFile(name, it) }
 } catch (e: Exception) {
     logWarning("Honmani.library", "Could not open the picked file", e)
     // SecurityException, FileNotFoundException, or whatever the other app's provider throws
     // (IllegalArgumentException for an address it doesn't know, say).
     null
 }

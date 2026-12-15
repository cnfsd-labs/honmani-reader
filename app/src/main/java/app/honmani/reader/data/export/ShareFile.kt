package app.honmani.reader.data.export

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes [text] as UTF-8 to `cache/[folder]/[name]` (the folder is emptied first, so nothing
 * stays behind) and returns the content URI the file provider shares it under. [folder] must be
 * in `res/xml/file_paths.xml`.
 */
suspend fun writeShareFile(context: Context, folder: String, name: String, text: String): String =
    shareFile(context, folder, name) { it.writeText(text, Charsets.UTF_8) }

/** Writes [bitmap] as PNG to `cache/[folder]/[name]` like [writeShareFile] and returns its content URI. */
suspend fun writeSharePng(context: Context, folder: String, name: String, bitmap: Bitmap): String =
    shareFile(context, folder, name) { file -> file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }

private suspend fun shareFile(context: Context, folder: String, name: String, write: (File) -> Unit): String =
    withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, folder).apply {
            deleteRecursively()
            mkdirs()
        }
        val file = File(directory, name).also(write)
        FileProvider.getUriForFile(context, "${context.packageName}.files", file).toString()
    }

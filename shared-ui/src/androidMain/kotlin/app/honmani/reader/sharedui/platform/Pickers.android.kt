package app.honmani.reader.sharedui.platform

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import app.honmani.reader.data.library.DEVICE_STORAGE_URI
import app.honmani.reader.data.library.WatchedFolder

/** The file at [uri] as the shared screens see it. */
fun pickedFile(context: Context, uri: Uri): PickedPlatformFile {
    val resolver = context.applicationContext.contentResolver
    val queried = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    } catch (_: Exception) {
        // Whatever the other app's provider throws: the address has a name too.
        null
    }
    return PickedPlatformFile(
        handle = uri.toString(),
        name = queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }.orEmpty(),
        localFile = null,
        openStream = { resolver.openInputStream(uri) },
    )
}

@Composable
actual fun rememberFilePicker(kind: FileKind, onPicked: (PickedPlatformFile) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked(pickedFile(context, uri))
    }
    return { launcher.launch(kind.mimeTypes.toTypedArray()) }
}

@Composable
actual fun rememberFilesPicker(kind: FileKind, onPicked: (List<PickedPlatformFile>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onPicked(uris.map { pickedFile(context, it) })
    }
    return { launcher.launch(kind.mimeTypes.toTypedArray()) }
}

@Composable
actual fun rememberSavePicker(mimeType: String, onPicked: (handle: String) -> Unit): (suggestedName: String) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri ->
        if (uri != null) onPicked(uri.toString())
    }
    return { name -> launcher.launch(name) }
}

@Composable
actual fun rememberFolderPicker(onPicked: (PickedPlatformFolder) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onPicked(PickedPlatformFolder(uri.toString(), WatchedFolder.nameOf(uri.toString())))
    }
    return { launcher.launch(DEVICE_STORAGE_URI) }
}

@Composable
actual fun rememberClipboardText(): suspend () -> String? {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    return {
        clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context.applicationContext)?.toString()
    }
}

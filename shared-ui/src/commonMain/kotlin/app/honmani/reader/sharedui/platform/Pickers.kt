package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable

/** What a file picker offers: [mimeTypes] on Android, [extensions] (without a dot) on the desktop. */
class FileKind(val mimeTypes: List<String>, val extensions: List<String>)

/**
 * Opens the system's file picker when called. The chosen file comes back also if the app was
 * recreated meanwhile (Android); nothing is called when the reader cancelled.
 */
@Composable
expect fun rememberFilePicker(kind: FileKind, onPicked: (PickedPlatformFile) -> Unit): () -> Unit

/** As [rememberFilePicker], for several files at once. */
@Composable
expect fun rememberFilesPicker(kind: FileKind, onPicked: (List<PickedPlatformFile>) -> Unit): () -> Unit

/** Asks where to save a file; called with the suggested name. [onPicked] gets a handle for [HonmaniContainer.openOutput]. */
@Composable
expect fun rememberSavePicker(mimeType: String, onPicked: (handle: String) -> Unit): (suggestedName: String) -> Unit

/** Asks for a folder. */
@Composable
expect fun rememberFolderPicker(onPicked: (PickedPlatformFolder) -> Unit): () -> Unit

/** Reads the clipboard's text when called; null if it holds none. */
@Composable
expect fun rememberClipboardText(): suspend () -> String?

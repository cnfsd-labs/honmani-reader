package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberFilePicker(kind: FileKind, onPicked: (PickedPlatformFile) -> Unit): () -> Unit {
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    return { scope.launch { actions.pickBookFile(kind.extensions)?.let(onPicked) } }
}

@Composable
actual fun rememberFilesPicker(kind: FileKind, onPicked: (List<PickedPlatformFile>) -> Unit): () -> Unit {
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    return { scope.launch { actions.pickFiles(kind.extensions).takeIf { it.isNotEmpty() }?.let(onPicked) } }
}

@Composable
actual fun rememberSavePicker(mimeType: String, onPicked: (handle: String) -> Unit): (suggestedName: String) -> Unit {
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    return { name -> scope.launch { actions.pickSaveLocation(name)?.let(onPicked) } }
}

@Composable
actual fun rememberFolderPicker(onPicked: (PickedPlatformFolder) -> Unit): () -> Unit {
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    return { scope.launch { actions.pickFolder("")?.let(onPicked) } }
}

@Composable
actual fun rememberClipboardText(): suspend () -> String? = {
    // Another program can hold Windows' clipboard for a moment: off the window thread, and no text then.
    withContext(Dispatchers.IO) {
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull()
    }
}

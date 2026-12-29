package app.honmani.reader.ui.anki

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.anki_connect_unreachable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource

@Composable
actual fun rememberAnkiAccess(reads: Boolean): AnkiAccess {
    val container = LocalHonmaniContainer.current
    val scope = rememberCoroutineScope()
    return remember(container) {
        AnkiAccess { action ->
            scope.launch {
                // Asks Anki over the network of this computer: not on the window's thread.
                val ready = withContext(Dispatchers.IO) { container.ankiApi.packageName() != null }
                if (ready) action() else container.showMessage(textOf(ankiMissing))
            }
        }
    }
}

// Anki on the computer is only asked when the reader wants something from it (privacy policy).
@Composable
actual fun rememberAnkiInstalled(): Boolean = true

actual val ankiMissing: StringResource get() = Res.string.anki_connect_unreachable

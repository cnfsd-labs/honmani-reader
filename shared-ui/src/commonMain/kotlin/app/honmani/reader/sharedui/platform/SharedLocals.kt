package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.ui.reader.BridgeMessage
import kotlinx.coroutines.flow.Flow

/** Adaptive layout bucket: phone-width bottom sheets vs tablet/desktop side panes and rail. */
enum class LayoutMode {
    Compact,
    Expanded,
}

/** Lookup request raised when a reader taps or selects a manga speech bubble. */
data class MangaLookupRequest(
    val text: String,
    val sentence: String,
    /** Where the word to look up first begins in [sentence]. */
    val wordStart: Int = 0,
    val beforeSentences: List<String> = emptyList(),
    val afterSentences: List<String> = emptyList(),
    val bubbleBox: MangaBox,
    /** The panel around the bubble as a JPEG, for an Anki card; made only when it is needed. */
    val panelImage: suspend () -> ByteArray? = { null },
    val seriesId: String,
    val seriesTitle: String,
    val chapterKey: String,
    val pageIndex: Int,
    val onRereadBubble: suspend (MangaOcrSource) -> String? = { null },
    /** The word the panel shows, for marking it on the page: its start in [sentence] and its length. */
    val onWordFound: (start: Int, length: Int) -> Unit = { _, _ -> },
)

/**
 * Airspace-safe slot for the embedded `ttu` reader surface (Android WebView / Windows WebView2).
 *
 * When [visible] is `false`, desktop hides the native WebView2 HWND via `put_IsVisible(false)`
 * so Compose overlays (Library, Words, Progress, Settings, MangaViewer) never get occluded.
 */
typealias ReaderSlot = @Composable (
    visible: Boolean,
    modifier: Modifier,
    onBridgeMessage: (BridgeMessage) -> Unit,
    onRegisterEval: (suspend (String) -> String?) -> Unit,
    /** What to wait for before a book opens: ttu loses the reading place when its page changes size meanwhile. */
    onRegisterAwaitShown: (suspend () -> Unit) -> Unit,
    /** Messages for the page, to pass on as they come. */
    pageMessages: Flow<String>,
) -> Unit

val LocalHonmaniContainer = staticCompositionLocalOf<HonmaniContainer> {
    error("LocalHonmaniContainer not provided")
}

val LocalPlatformActions = staticCompositionLocalOf<PlatformActions> {
    error("LocalPlatformActions not provided")
}

val LocalLayoutMode = staticCompositionLocalOf { LayoutMode.Compact }

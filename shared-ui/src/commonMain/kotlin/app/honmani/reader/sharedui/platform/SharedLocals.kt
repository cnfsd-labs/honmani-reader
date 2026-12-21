package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.ui.reader.BridgeMessage

/** Adaptive layout bucket: phone-width bottom sheets vs tablet/desktop side panes and rail. */
enum class LayoutMode {
    Compact,
    Expanded,
}

/** Lookup request raised when a reader taps or selects a manga speech bubble. */
data class MangaLookupRequest(
    val text: String,
    val sentence: String,
    val beforeSentences: List<String> = emptyList(),
    val afterSentences: List<String> = emptyList(),
    val bubbleBox: MangaBox,
    val panelImageBytes: ByteArray? = null,
    val seriesId: String,
    val seriesTitle: String,
    val chapterKey: String,
    val pageIndex: Int,
    val onRereadBubble: suspend (MangaOcrSource) -> String? = { null },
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
) -> Unit

val LocalHonmaniContainer = staticCompositionLocalOf<HonmaniContainer> {
    error("LocalHonmaniContainer not provided")
}

val LocalPlatformActions = staticCompositionLocalOf<PlatformActions> {
    error("LocalPlatformActions not provided")
}

val LocalLayoutMode = staticCompositionLocalOf { LayoutMode.Compact }

val LocalSharedMotionEnabled = staticCompositionLocalOf { true }

val LocalSharedEInk = staticCompositionLocalOf { false }

package app.honmani.reader.desktop

import app.honmani.reader.ui.theme.LocalBookColors
import kotlinx.serialization.json.JsonPrimitive
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.collectAsState
import app.honmani.reader.sharedui.resources.desktop_webview_download
import app.honmani.reader.sharedui.resources.desktop_webview_unsupported_text
import app.honmani.reader.sharedui.resources.desktop_webview_unsupported_title
import app.honmani.reader.sharedui.resources.desktop_webview_missing_text
import app.honmani.reader.sharedui.resources.desktop_webview_missing_title
import app.honmani.reader.sharedui.resources.Res
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.PlatformActions
import app.honmani.reader.ui.reader.BridgeMessage
import app.honmani.reader.ui.reader.CLEAR_HIGHLIGHT_MESSAGE
import app.honmani.reader.ui.reader.Navigation
import app.honmani.reader.ui.reader.READER_ORIGIN
import app.honmani.reader.ui.reader.ReaderBack
import app.honmani.reader.ui.reader.TtuLibrary
import app.honmani.reader.ui.reader.TtuPage
import com.sun.jna.Native
import java.awt.BorderLayout
import java.awt.Canvas
import java.awt.Color as AwtColor
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.HierarchyEvent
import java.io.File
import java.net.URI
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Testable pure-Kotlin message/asset/navigation coordinator backing [DesktopReaderWebView].
 */
class DesktopWebViewBridge(
    private val assetServer: DesktopAssetServer,
    private val ttuLibrary: TtuLibrary,
    private val onBridgeMessage: (BridgeMessage) -> Unit,
    private val onOpenExternalUrl: (String) -> Unit,
) {
    fun onAssetRequest(url: String): DesktopAssetServer.AssetResponse =
        assetServer.handleRequest(url)

    fun onWebMessage(json: String): BridgeMessage? {
        val parsed = BridgeMessage.parse(json) ?: return null
        if (parsed is BridgeMessage.Library) {
            ttuLibrary.onMessage(parsed.message)
        }
        onBridgeMessage(parsed)
        return parsed
    }

    /**
     * Evaluates a navigation attempt; returns `true` only if the WebView itself should load [url].
     * User-initiated `http`/`https` links outside the reader origin are opened externally.
     */
    fun shouldLoadNavigation(url: String, isUserInitiated: Boolean): Boolean =
        when (DesktopAssetServer.navigationDecision(url, isUserInitiated)) {
            Navigation.LOAD -> true
            Navigation.OPEN_EXTERNALLY -> {
                onOpenExternalUrl(url)
                false
            }
            Navigation.BLOCK, Navigation.BLOCK_WITHOUT_TAP -> false
        }
}

/**
 * Airspace-safe desktop reader surface hosting Windows WebView2 inside a heavyweight AWT [Canvas].
 *
 * When [visible] is `false`, hides the native WebView2 HWND via `ICoreWebView2Controller::put_IsVisible(false)`
 * so Compose overlays (Library, Words, Progress, Settings, Manga) are never occluded.
 * Shows a clean fallback card with WebView2 Evergreen download link when unavailable.
 */
@Composable
fun DesktopReaderWebView(
    visible: Boolean,
    modifier: Modifier,
    container: HonmaniContainer,
    actions: PlatformActions,
    userDataDir: File,
    onBridgeMessage: (BridgeMessage) -> Unit,
    onRegisterEval: (suspend (String) -> String?) -> Unit,
    onRegisterAwaitShown: (suspend () -> Unit) -> Unit,
    pageMessages: Flow<String> = emptyFlow(),
) {
    val currentOnBridgeMessage by rememberUpdatedState(onBridgeMessage)
    val currentOnRegisterEval by rememberUpdatedState(onRegisterEval)
    val currentOnRegisterAwaitShown by rememberUpdatedState(onRegisterAwaitShown)
    val currentVisible by rememberUpdatedState(visible)

    val assetServer = remember(container.booksDir, container.fontsDir) {
        DesktopAssetServer(booksDir = container.booksDir, fontsDir = container.fontsDir)
    }
    val documentStartScripts = remember(assetServer) {
        assetServer.loadDocumentStartScripts()
    }
    val bridge = remember(assetServer, container.ttuLibrary, actions) {
        DesktopWebViewBridge(
            assetServer = assetServer,
            ttuLibrary = container.ttuLibrary,
            onBridgeMessage = { msg -> currentOnBridgeMessage(msg) },
            onOpenExternalUrl = actions::openExternalUrl,
        )
    }

    val nativeAvailable = remember { NativeWin32Bridge.isAvailable }
    var webViewError by remember { mutableStateOf<String?>(null) }
    val handleRef = remember { AtomicLong(0L) }

    LaunchedEffect(Unit) {
        currentOnRegisterEval { script ->
            val h = handleRef.get()
            if (h > 0L) evaluate(h, script) else null
        }
    }

    // What ends a sentence, and the accent of ttu's settings, as in Android's ReaderWebView.
    val sentenceEnds by container.ankiSettings.sentenceEnds.collectAsState()
    val currentSentenceEnds by rememberUpdatedState(sentenceEnds)
    LaunchedEffect(sentenceEnds) {
        val h = handleRef.get()
        if (h > 0L) NativeWin32Bridge.evalJs(h, sentenceEndsScript(sentenceEnds))
    }
    val accent = LocalBookColors.current.primary
    val onAccent = LocalBookColors.current.onPrimary
    LaunchedEffect(accent, onAccent) { container.ttuLibrary.setAccent(accent.toHex(), onAccent.toHex()) }

    LaunchedEffect(pageMessages) {
        pageMessages.collect {
            NativeWin32Bridge.postMessage(handleRef.get(), it)
            // The lookup closed: its panel had the keyboard, and the page turns by keys again.
            if (it == CLEAR_HIGHLIGHT_MESSAGE && currentVisible) NativeWin32Bridge.focus(handleRef.get())
        }
    }

    if (!nativeAvailable || webViewError != null) {
        if (visible) {
            WebViewFallbackPanel(
                modifier = modifier,
                isWindows = NativeWin32Loader.isWindows,
                reason = webViewError ?: NativeWin32Loader.unavailableReason,
                onDownloadWebView2 = { actions.openExternalUrl(WEBVIEW2_DOWNLOAD_URL) },
            )
        } else {
            Box(modifier = modifier)
        }
        return
    }

    LaunchedEffect(visible) {
        val h = handleRef.get()
        if (h > 0L) {
            NativeWin32Bridge.setVisible(h, visible)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            container.ttuLibrary.detach()
            val h = handleRef.getAndSet(0L)
            if (h > 0L) {
                NativeWin32Bridge.destroyWebView(h)
            }
        }
    }

    val hostPanel = remember {
        object : JPanel(BorderLayout()) {
            val canvas = Canvas().apply {
                background = AwtColor.BLACK
                isFocusable = true
            }

            init {
                background = AwtColor.BLACK
                add(canvas, BorderLayout.CENTER)
            }
        }
    }

    LaunchedEffect(hostPanel) {
        currentOnRegisterAwaitShown {
            withTimeoutOrNull(SHOWN_TIMEOUT_MS) {
                while (true) {
                    val h = handleRef.get()
                    val size = hostPanel.canvas.sizeInPixels()
                    if (h > 0L && currentVisible && size != null && evaluate(h, pageHasSize(size)) == "true") break
                    delay(SHOWN_POLL_MS)
                }
            }
        }
    }

    SwingPanel(
        // Hidden, it must not take any room: Compose holds it in an opaque panel that would cover the whole window.
        modifier = if (visible) modifier else Modifier.size(0.dp),
        factory = {
            val canvas = hostPanel.canvas

            fun attachWebViewIfReady() {
                if (handleRef.get() > 0L || !canvas.isDisplayable) return
                val hwnd = try {
                    Native.getComponentID(canvas)
                } catch (t: Throwable) {
                    HonmaniLog.w(TAG, "Failed to obtain AWT Canvas HWND", t)
                    webViewError = t.message
                    return
                }
                if (hwnd == 0L) return
                userDataDir.mkdirs()
                // Not shown yet: the page is laid out for some window, not for a single pixel.
                val (w, h) = canvas.sizeInPixels() ?: (HIDDEN_WIDTH to HIDDEN_HEIGHT)

                val created = NativeWin32Bridge.createWebView(
                    hwnd = hwnd,
                    userDataFolder = userDataDir.absolutePath,
                    startUrl = DesktopAssetServer.START_URL,
                    documentStartScripts = documentStartScripts,
                    width = w,
                    height = h,
                    visible = currentVisible,
                    callbacks = object : NativeWebViewCallbacks {
                        override fun onReady(success: Boolean, error: String?) {
                            if (!success) {
                                HonmaniLog.w(TAG, "WebView2 initialization failed: $error")
                                SwingUtilities.invokeLater {
                                    webViewError = error ?: "WebView2 runtime is not installed."
                                }
                            } else {
                                val handle = handleRef.get()
                                if (handle > 0L) {
                                    NativeWin32Bridge.setVisible(handle, currentVisible)
                                }
                            }
                        }

                        override fun onAssetRequest(url: String): DesktopAssetServer.AssetResponse =
                            bridge.onAssetRequest(url)

                        override fun onWebMessage(json: String) {
                            SwingUtilities.invokeLater {
                                bridge.onWebMessage(json)
                            }
                        }

                        override fun onExternalNavigation(url: String) {
                            bridge.shouldLoadNavigation(url, isUserInitiated = true)
                        }

                        override fun onNavigationCompleted(url: String, success: Boolean) {
                            val handle = handleRef.get()
                            if (!success || handle <= 0L) return
                            NativeWin32Bridge.evalJs(handle, sentenceEndsScript(currentSentenceEnds))
                            container.ttuLibrary.attach(
                                object : TtuPage {
                                    override fun evaluate(script: String) {
                                        NativeWin32Bridge.evalJs(handle, script)
                                    }

                                    override fun load(path: String) {
                                        val normalized = if (path.startsWith('/')) path else "/$path"
                                        NativeWin32Bridge.navigate(handle, READER_ORIGIN + normalized)
                                    }
                                },
                            )
                            val path = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
                            if (path in ReaderBack.LIBRARY_PATHS) {
                                container.ttuLibrary.requestProgress()
                            }
                        }

                        override fun onHistoryChanged(url: String) {
                            val path = runCatching { URI(url).path.orEmpty() }.getOrDefault("")
                            if (path in ReaderBack.LIBRARY_PATHS) {
                                container.ttuLibrary.requestProgress()
                            }
                        }
                    },
                )
                if (created > 0L) {
                    handleRef.set(created)
                } else {
                    webViewError = "Could not create WebView2 host."
                }
            }

            canvas.addHierarchyListener { event ->
                if ((event.changeFlags and (HierarchyEvent.DISPLAYABILITY_CHANGED.toLong() or HierarchyEvent.SHOWING_CHANGED.toLong())) != 0L) {
                    attachWebViewIfReady()
                }
            }
            // A monitor with another scaling: same size for AWT, other pixels for Windows.
            canvas.addPropertyChangeListener("graphicsConfiguration") {
                val h = handleRef.get()
                val size = canvas.sizeInPixels()
                if (h > 0L && size != null) NativeWin32Bridge.resize(h, 0, 0, size.first, size.second)
            }
            canvas.addComponentListener(
                object : ComponentAdapter() {
                    override fun componentResized(e: ComponentEvent) {
                        attachWebViewIfReady()
                        val h = handleRef.get()
                        val size = canvas.sizeInPixels()
                        if (h > 0L && size != null) NativeWin32Bridge.resize(h, 0, 0, size.first, size.second)
                    }

                    override fun componentShown(e: ComponentEvent) {
                        attachWebViewIfReady()
                    }
                },
            )
            SwingUtilities.invokeLater { attachWebViewIfReady() }
            hostPanel
        },
        update = { panel ->
            panel.isVisible = visible
            panel.canvas.isVisible = visible
            val h = handleRef.get()
            if (h > 0L) {
                NativeWin32Bridge.setVisible(h, visible)
                val size = panel.canvas.sizeInPixels()
                if (visible && size != null) NativeWin32Bridge.resize(h, 0, 0, size.first, size.second)
            }
        },
    )
}

private fun sentenceEndsScript(ends: String) = "window.honmaniSentenceEnds = ${JsonPrimitive(ends)};"

private fun Color.toHex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

private suspend fun evaluate(handle: Long, script: String): String? {
    val deferred = CompletableDeferred<String?>()
    val evalId = NativeWin32Bridge.evalJs(handle, script) { result -> deferred.complete(result) }
    return try {
        withTimeoutOrNull(EVAL_TIMEOUT_MS) { deferred.await() }
    } finally {
        NativeWin32Bridge.cancelEval(evalId)
    }
}

/** The size in pixels of the screen, or null while the canvas has no room (hidden or not laid out yet). */
private fun Canvas.sizeInPixels(): Pair<Int, Int>? {
    if (width <= 1 || height <= 1) return null
    val transform = graphicsConfiguration?.defaultTransform
    return (width * (transform?.scaleX ?: 1.0)).roundToInt() to (height * (transform?.scaleY ?: 1.0)).roundToInt()
}

/** Whether the page is laid out for [size]; rounding with a scaled screen may be a pixel or two off. */
private fun pageHasSize(size: Pair<Int, Int>): String =
    "Math.abs(innerWidth * devicePixelRatio - ${size.first}) <= 2 && " +
        "Math.abs(innerHeight * devicePixelRatio - ${size.second}) <= 2"

@Composable
private fun WebViewFallbackPanel(
    modifier: Modifier,
    isWindows: Boolean,
    reason: String?,
    onDownloadWebView2: () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = stringResource(if (isWindows) Res.string.desktop_webview_missing_title else Res.string.desktop_webview_unsupported_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(if (isWindows) Res.string.desktop_webview_missing_text else Res.string.desktop_webview_unsupported_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!reason.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isWindows) {
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = onDownloadWebView2) {
                        Text(stringResource(Res.string.desktop_webview_download))
                    }
                }
            }
        }
    }
}

private const val TAG = "Honmani.webview"
private const val EVAL_TIMEOUT_MS = 10_000L
private const val SHOWN_TIMEOUT_MS = 2_000L
private const val SHOWN_POLL_MS = 20L
private const val HIDDEN_WIDTH = 1000
private const val HIDDEN_HEIGHT = 700
const val WEBVIEW2_DOWNLOAD_URL = "https://developer.microsoft.com/en-us/microsoft-edge/webview2/"

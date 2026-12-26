package app.honmani.reader.desktop

import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import app.honmani.reader.sharedui.app.SharedHonmaniApp
import app.honmani.reader.sharedui.manga.MangaSeriesScreen
import app.honmani.reader.sharedui.manga.MangaViewerScreen
import app.honmani.reader.sharedui.platform.BackHandlers
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.desktop_still_running
import app.honmani.reader.ui.settings.AmbienceWhileReading
import java.awt.Dimension
import java.awt.Frame
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.ImageIO
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import javax.swing.UIManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Longest wait for the last writes when the window is closed. */
private const val EXIT_TIMEOUT_MS = 5_000L

@OptIn(kotlinx.coroutines.FlowPreview::class)
fun main() {
    runCatching {
        UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
    }
    // Before anything opens the data: two at once would write over each other.
    val instance = SingleInstance(File(DesktopContainer.resolveDefaultDataDir(), "instance"))
    when (instance.start()) {
        SingleInstance.Start.FIRST -> Unit
        SingleInstance.Start.SHOWN_ELSEWHERE -> return
        SingleInstance.Start.BUSY -> {
            JOptionPane.showMessageDialog(null, textOf(Res.string.desktop_still_running), "Honmani", JOptionPane.INFORMATION_MESSAGE)
            return
        }
    }
    NativeWin32Loader.ensureLoaded()

    val container = DesktopContainer()
    container.startBackgroundTasks()

    val windowRef = AtomicReference<Frame?>(null)
    val actions = DesktopPlatformActions(
        parentFrameProvider = { windowRef.get() },
        scope = container.applicationScope,
        onMessage = container::showMessage,
    )
    val windowStateStore = DesktopWindowState(container.deviceStore)
    val droppedFiles = MutableSharedFlow<List<File>>(extraBufferCapacity = 8)
    val appIcon = loadWindowIcon()
    val ending = AtomicBoolean(false)
    instance.onStartedAgain {
        // One that is ending doesn't answer: the second start waits and then runs itself.
        val window = windowRef.get()
        if (window == null || ending.get()) return@onStartedAgain false
        SwingUtilities.invokeLater { window.bringToFront() }
        true
    }

    application {
        val windowState = remember { windowStateStore.toComposeWindowState() }

        val scope = rememberCoroutineScope()
        var closing by remember { mutableStateOf(false) }

        // Reading time counts while the window is there to be read. Not "while it is active": the
        // reader is a window of its own to Windows, and a dictionary may be open next to the book.
        LaunchedEffect(windowState) {
            snapshotFlow { windowState.isMinimized }.collect { container.readingTracker.setForeground(!it) }
        }

        LaunchedEffect(windowState) {
            snapshotFlow {
                Triple(windowState.placement, windowState.size, windowState.position)
            }
                .debounce(400L)
                .collect {
                    windowStateStore.saveFromCompose(windowState)
                }
        }

        Window(
            onCloseRequest = {
                if (!closing) {
                    closing = true
                    ending.set(true)
                    windowStateStore.saveFromCompose(windowState)
                    scope.launch {
                        // The reading time and the backup; the reader page still has to answer for it.
                        withTimeoutOrNull(EXIT_TIMEOUT_MS) { container.finishBeforeExit() }
                        container.close()
                        instance.close()
                        exitApplication()
                    }
                }
            },
            visible = !closing,
            state = windowState,
            title = "Honmani",
            icon = appIcon,
            // Escape on the book page arrives as BridgeMessage.Escape instead: the page is a window of its own.
            onKeyEvent = { event ->
                event.type == KeyEventType.KeyDown && event.key == Key.Escape && BackHandlers.back()
            },
        ) {
            DisposableEffect(window) {
                windowRef.set(window)
                window.minimumSize = Dimension(
                    DesktopWindowState.MIN_WIDTH,
                    DesktopWindowState.MIN_HEIGHT,
                )
                onDispose {
                    windowRef.compareAndSet(window, null)
                }
            }

            // Compose's own surface covers the window and takes every drop: a drop target of the window never hears of one.
            val dropTarget = remember { FileDropTarget { droppedFiles.tryEmit(it) } }
            Box(Modifier.fillMaxSize().dragAndDropTarget(shouldStartDragAndDrop = FileDropTarget::accepts, target = dropTarget)) {
                SharedHonmaniApp(
                    container = container,
                    actions = actions,
                    readerSlot = { visible, modifier, onBridgeMessage, onRegisterEval, onRegisterAwaitShown, pageMessages ->
                        AmbienceWhileReading(visible)
                        DesktopReaderWebView(
                            visible = visible,
                            modifier = modifier,
                            container = container,
                            actions = actions,
                            userDataDir = container.webView2Dir,
                            onBridgeMessage = onBridgeMessage,
                            onRegisterEval = onRegisterEval,
                            onRegisterAwaitShown = onRegisterAwaitShown,
                            pageMessages = pageMessages,
                        )
                    },
                    mangaSeriesSlot = { seriesId, onBack, onOpenChapter ->
                        MangaSeriesScreen(
                            seriesId = seriesId,
                            onBack = onBack,
                            onOpenChapter = onOpenChapter,
                        )
                    },
                    mangaViewerSlot = { seriesId, chapterKey, onBack, lookupSlot, onOpenChapter, atPage ->
                        MangaViewerScreen(
                            seriesId = seriesId,
                            chapterKey = chapterKey,
                            onBack = onBack,
                            lookupSlot = lookupSlot,
                            onOpenChapter = onOpenChapter,
                            atPage = atPage,
                        )
                    },
                    droppedFiles = droppedFiles,
                    messages = container.messages,
                    dictionaryRequest = actions.dictionaryRequest,
                )
            }
        }
    }
}

private fun Frame.bringToFront() {
    extendedState = extendedState and Frame.ICONIFIED.inv()
    toFront()
    // Windows lets a program in the background only blink in the taskbar otherwise.
    isAlwaysOnTop = true
    isAlwaysOnTop = false
    requestFocus()
}

/**
 * Decodes the largest 32-bit DIB or PNG frame from the bundled `/honmani.ico` resource so the
 * Compose Desktop window and taskbar show the Honmani icon without extra image libraries.
 */
private fun loadWindowIcon(): Painter? = runCatching {
    val bytes = DesktopContainer::class.java.getResourceAsStream("/honmani.ico")?.use { it.readBytes() }
        ?: return null
    decodeIcoToImageBitmap(bytes)?.let(::BitmapPainter)
}.getOrNull()

private fun decodeIcoToImageBitmap(data: ByteArray): ImageBitmap? {
    if (data.size < 22) return null
    val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
    val reserved = buf.getShort(0).toInt() and 0xFFFF
    val type = buf.getShort(2).toInt() and 0xFFFF
    val count = buf.getShort(4).toInt() and 0xFFFF
    if (reserved != 0 || type != 1 || count <= 0) return null

    var bestOffset = -1
    var bestSize = -1
    var bestDim = -1
    for (i in 0 until count) {
        val entry = 6 + i * 16
        if (entry + 16 > data.size) break
        val rawW = data[entry].toInt() and 0xFF
        val w = if (rawW == 0) 256 else rawW
        val size = buf.getInt(entry + 8)
        val offset = buf.getInt(entry + 12)
        if (offset >= 0 && size > 0 && offset + size <= data.size && w > bestDim) {
            bestDim = w
            bestOffset = offset
            bestSize = size
        }
    }
    if (bestOffset < 0) return null

    // PNG-compressed ICO frame
    if (bestSize >= 8 &&
        data[bestOffset] == 0x89.toByte() &&
        data[bestOffset + 1] == 0x50.toByte() &&
        data[bestOffset + 2] == 0x4E.toByte() &&
        data[bestOffset + 3] == 0x47.toByte()
    ) {
        return decodeImageBitmap(data.copyOfRange(bestOffset, bestOffset + bestSize))
    }

    // 32-bit uncompressed DIB frame (BITMAPINFOHEADER, bottom-up BGRA)
    if (bestSize < 40) return null
    val headerSize = buf.getInt(bestOffset)
    val width = buf.getInt(bestOffset + 4)
    val totalHeight = buf.getInt(bestOffset + 8)
    val bpp = buf.getShort(bestOffset + 14).toInt() and 0xFFFF
    val height = kotlin.math.abs(totalHeight) / 2
    if (headerSize < 40 || bpp != 32 || width <= 0 || height <= 0) return null
    val pixelStart = bestOffset + headerSize
    val pixelBytes = width * height * 4
    if (pixelStart + pixelBytes > data.size) return null

    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    for (y in 0 until height) {
        val srcRow = if (totalHeight > 0) (height - 1 - y) else y
        val rowOff = pixelStart + srcRow * width * 4
        for (x in 0 until width) {
            val p = rowOff + x * 4
            val b = data[p].toInt() and 0xFF
            val g = data[p + 1].toInt() and 0xFF
            val r = data[p + 2].toInt() and 0xFF
            val a = data[p + 3].toInt() and 0xFF
            image.setRGB(x, y, (a shl 24) or (r shl 16) or (g shl 8) or b)
        }
    }
    val pngBytes = ByteArrayOutputStream().also { out ->
        ImageIO.write(image, "png", out)
    }.toByteArray()
    return decodeImageBitmap(pngBytes)
}

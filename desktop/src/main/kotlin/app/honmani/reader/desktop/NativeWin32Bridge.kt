package app.honmani.reader.desktop

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** One installed Windows OneCore / SAPI5 Japanese TTS voice. */
data class WindowsVoiceInfo(
    val id: String,
    val name: String,
)

/** Callbacks delivered from the native WebView2 host for one embedded reader surface. */
interface NativeWebViewCallbacks {
    fun onReady(success: Boolean, error: String?)
    fun onAssetRequest(url: String): DesktopAssetServer.AssetResponse
    fun onWebMessage(json: String)
    fun onExternalNavigation(url: String)
    fun onNavigationCompleted(url: String, success: Boolean)
    fun onHistoryChanged(url: String)
}

/** Callbacks delivered from a native Media Foundation audio player. */
interface NativeAudioCallbacks {
    fun onReady() {}
    fun onEnded()
    fun onError(code: Int)
}

/**
 * JNI bridge to `desktop/native/honmani_win32.dll` (WebView2, OneCore/SAPI5 TTS, Media Foundation).
 *
 * Every high-level wrapper checks [isAvailable] so non-Windows runs degrade silently without
 * throwing [UnsatisfiedLinkError].
 */
internal object NativeWin32Bridge {
    private val webViewListeners = ConcurrentHashMap<Long, NativeWebViewCallbacks>()
    private val evalCallbacks = ConcurrentHashMap<Long, (String?) -> Unit>()
    private val ttsCallbacks = ConcurrentHashMap<Long, (Boolean) -> Unit>()
    private val audioListeners = ConcurrentHashMap<Long, NativeAudioCallbacks>()

    private val nextWebViewHandle = AtomicLong(1L)
    private val nextEvalId = AtomicLong(1L)
    private val nextTtsId = AtomicLong(1L)

    val isAvailable: Boolean
        get() = NativeWin32Loader.ensureLoaded()

    // --- Native JNI entrypoints (exact signatures matched in honmani_win32.cpp) ---

    // Not `internal`: Kotlin would rename them (`nativeInit$Honmani_desktop`) and Windows would not find them in the DLL.
    @JvmStatic
    external fun nativeInit(): Boolean

    @JvmStatic
    external fun webviewCreate(
        handle: Long,
        hwnd: Long,
        userDataFolder: String,
        startUrl: String,
        documentStartScripts: Array<String>,
        width: Int,
        height: Int,
        visible: Boolean,
    ): Long

    @JvmStatic
    external fun webviewNavigate(handle: Long, url: String)

    @JvmStatic
    external fun webviewEvalJs(handle: Long, script: String, evalId: Long)

    @JvmStatic
    external fun webviewPostMessage(handle: Long, json: String)

    @JvmStatic
    external fun webviewResize(handle: Long, x: Int, y: Int, width: Int, height: Int)

    @JvmStatic
    external fun webviewSetVisible(handle: Long, visible: Boolean)

    @JvmStatic
    external fun webviewFocus(handle: Long)

    @JvmStatic
    external fun webviewDestroy(handle: Long)

    @JvmStatic
    external fun ttsListVoices(): Array<String>?

    @JvmStatic
    external fun ttsSpeak(voiceId: String, text: String, rate: Double, requestId: Long)

    @JvmStatic
    external fun ttsStop()

    @JvmStatic
    external fun ttsSynthesizeWav(
        voiceId: String,
        text: String,
        rate: Double,
        outputPath: String,
    ): Boolean

    @JvmStatic
    external fun audioCreate(): Long

    @JvmStatic
    external fun audioLoad(handle: Long, uriOrPath: String): Boolean

    @JvmStatic
    external fun audioPlay(handle: Long): Boolean

    @JvmStatic
    external fun audioPause(handle: Long)

    @JvmStatic
    external fun audioSeek(handle: Long, positionMs: Long)

    @JvmStatic
    external fun audioSetRate(handle: Long, rate: Double)

    @JvmStatic
    external fun audioGetPositionMs(handle: Long): Long

    @JvmStatic
    external fun audioGetDurationMs(handle: Long): Long

    @JvmStatic
    external fun audioStop(handle: Long)

    @JvmStatic
    external fun audioDestroy(handle: Long)

    // --- Safe Kotlin wrappers ---

    fun createWebView(
        hwnd: Long,
        userDataFolder: String,
        startUrl: String,
        documentStartScripts: List<String>,
        width: Int,
        height: Int,
        visible: Boolean,
        callbacks: NativeWebViewCallbacks,
    ): Long {
        if (!isAvailable || hwnd == 0L) return 0L
        val handle = nextWebViewHandle.getAndIncrement()
        webViewListeners[handle] = callbacks
        val created = webviewCreate(
            handle = handle,
            hwnd = hwnd,
            userDataFolder = userDataFolder,
            startUrl = startUrl,
            documentStartScripts = documentStartScripts.toTypedArray(),
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1),
            visible = visible,
        )
        if (created <= 0L) {
            webViewListeners.remove(handle)
            return 0L
        }
        return created
    }

    fun navigate(handle: Long, url: String) {
        if (!isAvailable || handle <= 0L) return
        webviewNavigate(handle, url)
    }

    fun evalJs(handle: Long, script: String, onResult: ((String?) -> Unit)? = null): Long {
        if (!isAvailable || handle <= 0L) {
            onResult?.invoke(null)
            return 0L
        }
        return if (onResult != null) {
            val id = nextEvalId.getAndIncrement()
            evalCallbacks[id] = onResult
            webviewEvalJs(handle, script, id)
            id
        } else {
            webviewEvalJs(handle, script, 0L)
            0L
        }
    }

    fun cancelEval(evalId: Long) {
        if (evalId > 0L) {
            evalCallbacks.remove(evalId)
        }
    }

    fun postMessage(handle: Long, json: String) {
        if (!isAvailable || handle <= 0L) return
        webviewPostMessage(handle, json)
    }

    fun resize(handle: Long, x: Int, y: Int, width: Int, height: Int) {
        if (!isAvailable || handle <= 0L) return
        webviewResize(handle, x, y, width.coerceAtLeast(0), height.coerceAtLeast(0))
    }

    fun setVisible(handle: Long, visible: Boolean) {
        if (!isAvailable || handle <= 0L) return
        webviewSetVisible(handle, visible)
    }

    /** Gives the page the keyboard, if it is on screen. */
    fun focus(handle: Long) {
        if (!isAvailable || handle <= 0L) return
        webviewFocus(handle)
    }

    fun destroyWebView(handle: Long) {
        if (handle <= 0L) return
        webViewListeners.remove(handle)
        if (isAvailable) {
            webviewDestroy(handle)
        }
    }

    fun listJapaneseVoices(): List<WindowsVoiceInfo> {
        if (!isAvailable) return emptyList()
        val raw = ttsListVoices() ?: return emptyList()
        val result = ArrayList<WindowsVoiceInfo>(raw.size / 2)
        var i = 0
        while (i + 1 < raw.size) {
            val id = raw[i]
            val name = raw[i + 1]
            if (id.isNotBlank()) {
                result.add(WindowsVoiceInfo(id = id, name = name.ifBlank { id }))
            }
            i += 2
        }
        return result
    }

    fun speakAsync(voiceId: String, text: String, rate: Double, onDone: (Boolean) -> Unit): Long {
        if (!isAvailable) {
            onDone(false)
            return 0L
        }
        val id = nextTtsId.getAndIncrement()
        ttsCallbacks[id] = onDone
        ttsSpeak(voiceId, text, rate, id)
        return id
    }

    fun stopSpeaking() {
        if (!isAvailable) return
        ttsStop()
    }

    fun synthesizeWav(voiceId: String, text: String, rate: Double, outputPath: String): Boolean {
        if (!isAvailable) return false
        return ttsSynthesizeWav(voiceId, text, rate, outputPath)
    }

    fun createAudioPlayer(callbacks: NativeAudioCallbacks): Long {
        if (!isAvailable) return 0L
        val handle = audioCreate()
        if (handle > 0L) {
            audioListeners[handle] = callbacks
        }
        return handle
    }

    fun loadAudio(handle: Long, uriOrPath: String): Boolean =
        isAvailable && handle > 0L && audioLoad(handle, uriOrPath)

    fun playAudio(handle: Long): Boolean =
        isAvailable && handle > 0L && audioPlay(handle)

    fun pauseAudio(handle: Long) {
        if (isAvailable && handle > 0L) audioPause(handle)
    }

    fun seekAudio(handle: Long, positionMs: Long) {
        if (isAvailable && handle > 0L) audioSeek(handle, positionMs.coerceAtLeast(0L))
    }

    fun setAudioRate(handle: Long, rate: Double) {
        if (isAvailable && handle > 0L) audioSetRate(handle, rate)
    }

    fun getAudioPositionMs(handle: Long): Long =
        if (isAvailable && handle > 0L) audioGetPositionMs(handle) else 0L

    fun getAudioDurationMs(handle: Long): Long =
        if (isAvailable && handle > 0L) audioGetDurationMs(handle) else -1L

    fun stopAudio(handle: Long) {
        if (isAvailable && handle > 0L) audioStop(handle)
    }

    fun destroyAudioPlayer(handle: Long) {
        if (handle <= 0L) return
        audioListeners.remove(handle)
        if (isAvailable) audioDestroy(handle)
    }

    // --- Static callbacks invoked from C++ ---

    @JvmStatic
    fun onWebViewReady(handle: Long, success: Boolean, error: String?) {
        webViewListeners[handle]?.onReady(success, error)
    }

    @JvmStatic
    fun onAssetRequest(handle: Long, url: String): Array<Any?> {
        val response = webViewListeners[handle]?.onAssetRequest(url)
            ?: DesktopAssetServer.notFoundResponse()
        return arrayOf(
            Integer.valueOf(response.status),
            response.mimeType,
            response.cspHeader,
            response.body,
        )
    }

    @JvmStatic
    fun onWebMessage(handle: Long, json: String) {
        webViewListeners[handle]?.onWebMessage(json)
    }

    @JvmStatic
    fun onExternalNavigation(handle: Long, url: String) {
        webViewListeners[handle]?.onExternalNavigation(url)
    }

    @JvmStatic
    fun onNavigationCompleted(handle: Long, url: String, success: Boolean) {
        webViewListeners[handle]?.onNavigationCompleted(url, success)
    }

    @JvmStatic
    fun onHistoryChanged(handle: Long, url: String) {
        webViewListeners[handle]?.onHistoryChanged(url)
    }

    @JvmStatic
    fun onEvalResult(evalId: Long, resultJson: String?) {
        evalCallbacks.remove(evalId)?.invoke(resultJson)
    }

    @JvmStatic
    fun onTtsDone(requestId: Long, ok: Boolean) {
        ttsCallbacks.remove(requestId)?.invoke(ok)
    }

    @JvmStatic
    fun onAudioReady(audioHandle: Long) {
        audioListeners[audioHandle]?.onReady()
    }

    @JvmStatic
    fun onAudioEnded(audioHandle: Long) {
        audioListeners[audioHandle]?.onEnded()
    }

    @JvmStatic
    fun onAudioError(audioHandle: Long, code: Int) {
        audioListeners[audioHandle]?.onError(code)
    }
}

package app.honmani.reader.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Decoded covers, scaled to the widest a cover is shown on this screen ([targetWidth]) and kept
 * while the process lives, within a share of the app's memory. Decoding runs a few at a time off
 * the main thread, so a fling through a long library skips the covers that scrolled away before
 * their turn. A missing cover file is never handed to the decoder (that logged a stack trace for
 * every one, at every library visit), and a file that held no picture is not decoded again.
 */
object CoverCache {
    private val decoding = Dispatchers.IO.limitedParallelism(DECODERS)

    private val memory = CoverMemory<ImageBitmap>(
        maxBytes = (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(MAX_BYTES),
        sizeOf = { it.width * it.height * 4 },
    )

    /** The width the covers on screen asked for last; the book sheet's colour wash uses the same decode. */
    @Volatile
    private var lastWidth = 0

    /** [version] tells apart what the same file held at different times, for files that are written again. */
    fun get(file: File?, width: Int, version: Long = 0): ImageBitmap? = file?.let { memory.get(key(it, width, version)) }

    suspend fun load(file: File?, width: Int, version: Long = 0): ImageBitmap? {
        if (file == null) return null
        lastWidth = width
        memory.get(key(file, width, version))?.let { return it }
        return withContext(decoding) {
            // Kept here, not after the switch back: a cover decoded after its card scrolled away
            // is there the next time.
            memory.load(key(file, width, version), file) { decodeCover(it, width) }
        }
    }

    /** The cover's average colour (null without a cover), for a wash behind it. */
    suspend fun averageColor(file: File?): Color? {
        val width = lastWidth.takeIf { it > 0 } ?: DEFAULT_WIDTH
        val bitmap = load(file, width) ?: return null
        return withContext(Dispatchers.Default) {
            averageOf(bitmap)
        }
    }

    /**
     * The widest a cover is shown, in pixels, for a window whose shorter side is [shortSidePx]:
     * the library grid has at least three covers side by side (each under 216 dp), the book sheet
     * shows one 112 dp wide. The shorter side keeps it the same after a rotation.
     */
    fun targetWidth(shortSidePx: Int, density: Float): Int =
        (shortSidePx / 3).coerceIn((SHEET_COVER_DP * density).roundToInt(), (MAX_CELL_DP * density).roundToInt())

    /** The power-of-two step that keeps a [width] picture at least [target] wide; as large as that allows. */
    fun sampleSize(width: Int, target: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= target) sample *= 2
        return sample
    }

    private fun averageOf(bitmap: ImageBitmap): Color {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.readPixels(pixels)
        var red = 0L
        var green = 0L
        var blue = 0L
        for (pixel in pixels) {
            red += pixel shr 16 and 0xFF
            green += pixel shr 8 and 0xFF
            blue += pixel and 0xFF
        }
        val count = pixels.size
        return Color((red / count).toInt(), (green / count).toInt(), (blue / count).toInt())
    }

    private fun key(file: File, width: Int, version: Long) = "${file.path}@$width@$version"

    private const val DECODERS = 4
    private const val MAX_BYTES = 32L * 1024 * 1024
    private const val SHEET_COVER_DP = 112
    private const val MAX_CELL_DP = 216
    private const val DEFAULT_WIDTH = 360
}

/** A cover as a card shows it: [picture] is null for a book without one. */
class ShownCover(val picture: ImageBitmap?)

/** The cover in [file], from [CoverCache]; null while it loads, so a card doesn't flash another cover first. */
@Composable
fun rememberCover(file: File?, version: Long = 0): State<ShownCover?> {
    val density = LocalDensity.current.density
    val window = LocalWindowInfo.current.containerSize
    val width = remember(window, density) { CoverCache.targetWidth(minOf(window.width, window.height), density) }
    val shown = remember(file, version, width) {
        mutableStateOf(if (file == null) ShownCover(null) else CoverCache.get(file, width, version)?.let(::ShownCover))
    }
    LaunchedEffect(shown) {
        if (shown.value == null) shown.value = ShownCover(CoverCache.load(file, width, version))
    }
    return shown
}

/** [file] decoded and scaled down to [target] pixels wide (never up); null if it isn't a picture. */
expect fun decodeCover(file: File, target: Int): ImageBitmap?

/**
 * The memory behind [CoverCache]: least recently used entries go first once their [sizeOf] sum
 * passes [maxBytes]. Remembers files that held no picture, by size and date, so they are not
 * decoded again until they change.
 */
class CoverMemory<T : Any>(private val maxBytes: Long, private val sizeOf: (T) -> Int) {
    private val entries = LinkedHashMap<String, T>(16, 0.75f, true)
    private val failed = HashMap<String, Pair<Long, Long>>()
    private var bytes = 0L

    fun get(key: String): T? = synchronized(this) { entries[key] }

    /**
     * The entry for [key], else [decode] of [file] (kept); null without the file, or for one that
     * held no picture before and hasn't changed since. Call off the main thread: it reads the file.
     */
    fun load(key: String, file: File, decode: (File) -> T?): T? {
        get(key)?.let { return it }
        if (!file.isFile) return null
        val stamp = file.length() to file.lastModified()
        if (synchronized(this) { failed[key] } == stamp) return null
        val value = decode(file)
        synchronized(this) {
            if (value == null) failed[key] = stamp else put(key, value)
        }
        return value
    }

    private fun put(key: String, value: T) {
        entries.put(key, value)?.let { bytes -= sizeOf(it) }
        bytes += sizeOf(value)
        val oldest = entries.entries.iterator()
        // The newest entry stays even if it alone is over the limit: it is on screen.
        while (bytes > maxBytes && entries.size > 1) {
            val (_, evicted) = oldest.next()
            oldest.remove()
            bytes -= sizeOf(evicted)
        }
    }

    val size: Int get() = synchronized(this) { entries.size }
}

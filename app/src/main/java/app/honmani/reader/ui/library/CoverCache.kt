package app.honmani.reader.ui.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
internal object CoverCache {
    private val decoding = Dispatchers.IO.limitedParallelism(DECODERS)

    private val memory = CoverMemory<ImageBitmap>(
        maxBytes = (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(MAX_BYTES),
        sizeOf = { it.asAndroidBitmap().allocationByteCount },
    )

    /** The width the covers on screen asked for last; the book sheet's colour wash uses the same decode. */
    @Volatile
    private var lastWidth = 0

    fun get(file: File?, width: Int): ImageBitmap? = file?.let { memory.get(key(it, width)) }

    suspend fun load(file: File?, width: Int): ImageBitmap? {
        if (file == null) return null
        lastWidth = width
        memory.get(key(file, width))?.let { return it }
        return withContext(decoding) {
            // Kept here, not after the switch back: a cover decoded after its card scrolled away
            // is there the next time.
            memory.load(key(file, width), file) { decode(it, width)?.asImageBitmap() }
        }
    }

    /** The cover's average colour (null without a cover), for a wash behind it. */
    suspend fun averageColor(file: File?): Color? {
        val width = lastWidth.takeIf { it > 0 } ?: DEFAULT_WIDTH
        val bitmap = load(file, width) ?: return null
        return withContext(Dispatchers.Default) {
            Color(Bitmap.createScaledBitmap(bitmap.asAndroidBitmap(), 1, 1, true).getPixel(0, 0))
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

    /** [file] decoded and scaled down to [target] pixels wide (never up); null if it isn't a picture. */
    fun decode(file: File, target: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSize(bounds.outWidth, target)
        val sampled = bounds.outWidth / sample
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            if (sampled > target) {
                // The decoder scales by target / density: the rest of the way, in the same pass.
                inScaled = true
                inDensity = sampled
                inTargetDensity = target
            }
        }
        return BitmapFactory.decodeFile(file.path, options)?.apply {
            // Pixels, not a density: the decoder set the scaling's target density.
            density = Bitmap.DENSITY_NONE
            // Starts the upload to the GPU now, not on the frame that first draws it.
            prepareToDraw()
        }
    }

    private fun key(file: File, width: Int) = "${file.path}@$width"

    private const val DECODERS = 4
    private const val MAX_BYTES = 32L * 1024 * 1024
    private const val SHEET_COVER_DP = 112
    private const val MAX_CELL_DP = 216
    private const val DEFAULT_WIDTH = 360
}

/**
 * The memory behind [CoverCache]: least recently used entries go first once their [sizeOf] sum
 * passes [maxBytes]. Remembers files that held no picture, by size and date, so they are not
 * decoded again until they change.
 */
internal class CoverMemory<T : Any>(private val maxBytes: Long, private val sizeOf: (T) -> Int) {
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

    internal val size: Int get() = synchronized(this) { entries.size }
}

package app.honmani.reader.data.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.math.roundToInt

/**
 * Android [PdfPageSource] backed by [PdfRenderer], rendering one page at a time onto a white
 * `ARGB_8888` bitmap and recycling the bitmap immediately after extracting RGB pixels.
 */
class AndroidPdfPageSource private constructor(private val pfd: ParcelFileDescriptor, private val pdfFile: File?) : PdfPageSource {
    constructor(pdfFile: File) : this(ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY), pdfFile)

    /** For a file that is only there through its [pfd], which is closed with this: without title and chapters. */
    constructor(pfd: ParcelFileDescriptor) : this(pfd, null)

    private val renderer: PdfRenderer = try {
        PdfRenderer(pfd)
    } catch (e: Throwable) {
        runCatching { pfd.close() }
        throw e
    }
    private val lock = Any()
    private var closed = false

    override val pageCount: Int = renderer.pageCount

    override val metadata: PdfMetadata by lazy {
        val info = pdfFile?.let(PdfOutlineParser::parseInfo)
        PdfMetadata(
            pageCount = pageCount,
            title = info?.title,
            author = info?.author,
            outline = pdfFile?.let(PdfOutlineParser::parse).orEmpty(),
        )
    }

    override fun renderPage(pageIndex: Int, dpi: Int, maxDimension: Int): RgbImage = synchronized(lock) {
        check(!closed) { "AndroidPdfPageSource is already closed" }
        require(pageIndex in 0 until pageCount) {
            "Page index $pageIndex out of bounds (pageCount=$pageCount)"
        }
        renderer.openPage(pageIndex).use { page ->
            val baseW = page.width.coerceAtLeast(1)
            val baseH = page.height.coerceAtLeast(1)
            val rawScale = dpi.coerceAtLeast(1) / 72f
            val longestRaw = maxOf(baseW, baseH) * rawScale
            val scale = if (maxDimension > 0 && longestRaw > maxDimension) {
                maxDimension.toFloat() / maxOf(baseW, baseH).toFloat()
            } else {
                rawScale
            }
            val outW = (baseW * scale).roundToInt().coerceAtLeast(1)
            val outH = (baseH * scale).roundToInt().coerceAtLeast(1)

            val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            try {
                Canvas(bitmap).drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val pixels = IntArray(outW * outH)
                bitmap.getPixels(pixels, 0, outW, 0, 0, outW, outH)
                for (i in pixels.indices) {
                    pixels[i] = pixels[i] and 0xFFFFFF
                }
                RgbImage(outW, outH, pixels)
            } finally {
                bitmap.recycle()
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
}

actual fun openPdfPageSource(pdfFile: File): PdfPageSource = AndroidPdfPageSource(pdfFile)

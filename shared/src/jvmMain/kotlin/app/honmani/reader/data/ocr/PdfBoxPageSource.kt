package app.honmani.reader.data.ocr

import java.io.File
import kotlin.math.roundToInt
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer

/** JVM [PdfPageSource] backed by Apache PDFBox 3. */
class PdfBoxPageSource(pdfFile: File) : PdfPageSource {
    private val document: PDDocument = Loader.loadPDF(pdfFile)
    private val renderer = PDFRenderer(document)
    private val lock = Any()
    private var closed = false

    override val metadata: PdfMetadata = try {
        val info = document.documentInformation
        PdfMetadata(
            pageCount = document.numberOfPages,
            title = realName(info?.title),
            author = realName(info?.author),
            outline = extractOutline(document),
        )
    } catch (e: Throwable) {
        // Left open, Windows would not let the file go.
        runCatching { document.close() }
        throw e
    }

    override fun renderPage(pageIndex: Int, dpi: Int, maxDimension: Int): RgbImage = synchronized(lock) {
        check(!closed) { "PdfBoxPageSource is already closed" }
        require(pageIndex in 0 until metadata.pageCount) {
            "Page index $pageIndex out of bounds (pageCount=${metadata.pageCount})"
        }
        val page = document.getPage(pageIndex)
        val box = page.cropBox ?: page.mediaBox
        val longestPt = maxOf(box.width, box.height).coerceAtLeast(1f)
        val requestedDpi = dpi.coerceAtLeast(1).toFloat()
        val effectiveDpi = if (maxDimension > 0 && longestPt * (requestedDpi / 72f) > maxDimension) {
            (maxDimension.toFloat() * 72f / longestPt).coerceAtLeast(1f)
        } else {
            requestedDpi
        }

        val buffered = renderer.renderImageWithDPI(pageIndex, effectiveDpi, ImageType.RGB)
        val w = buffered.width
        val h = buffered.height
        val pixels = IntArray(w * h)
        buffered.getRGB(0, 0, w, h, pixels, 0, w)
        for (i in pixels.indices) {
            pixels[i] = pixels[i] and 0xFFFFFF
        }
        val image = RgbImage(w, h, pixels)
        if (maxDimension > 0 && maxOf(w, h) > maxDimension) {
            val scale = maxDimension.toFloat() / maxOf(w, h).toFloat()
            val targetW = (w * scale).roundToInt().coerceAtLeast(1)
            val targetH = (h * scale).roundToInt().coerceAtLeast(1)
            image.resizeBilinear(targetW, targetH)
        } else {
            image
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { document.close() }
        }
    }

    private companion object {
        private const val MAX_OUTLINE_DEPTH = 16
        private const val MAX_OUTLINE_ENTRIES = 2_000

        fun extractOutline(document: PDDocument): List<PdfOutlineEntry> {
            val root = document.documentCatalog?.documentOutline ?: return emptyList()
            val counter = IntArray(1)
            return walkSiblings(document, root.firstChild, level = 0, counter = counter)
        }

        fun walkSiblings(
            document: PDDocument,
            first: PDOutlineItem?,
            level: Int,
            counter: IntArray,
        ): List<PdfOutlineEntry> {
            if (first == null || level > MAX_OUTLINE_DEPTH || counter[0] >= MAX_OUTLINE_ENTRIES) {
                return emptyList()
            }
            val out = ArrayList<PdfOutlineEntry>()
            var current: PDOutlineItem? = first
            while (current != null && counter[0] < MAX_OUTLINE_ENTRIES) {
                counter[0]++
                val title = current.title?.replace(Regex("""[\r\n\t]+"""), " ")?.trim().orEmpty()
                val children = walkSiblings(document, current.firstChild, level + 1, counter)
                val resolvedPage = runCatching {
                    current.findDestinationPage(document)?.let { page ->
                        document.pages.indexOf(page).takeIf { it >= 0 }
                    }
                }.getOrNull()
                val effectivePage = resolvedPage ?: children.firstOrNull()?.pageIndex
                if (title.isNotEmpty() && effectivePage != null) {
                    out.add(
                        PdfOutlineEntry(
                            title = title,
                            pageIndex = effectivePage,
                            level = level,
                            children = children,
                        ),
                    )
                } else if (children.isNotEmpty()) {
                    out.addAll(children)
                }
                current = current.nextSibling
            }
            return out
        }
    }
}

actual fun openPdfPageSource(pdfFile: File): PdfPageSource = PdfBoxPageSource(pdfFile)

package app.honmani.reader.data.ocr

import java.io.File

/** A single bookmark entry from a PDF's `/Outlines` table of contents. */
data class PdfOutlineEntry(
    val title: String,
    /** Zero-based page index resolved from the bookmark destination. */
    val pageIndex: Int,
    val level: Int = 0,
    val children: List<PdfOutlineEntry> = emptyList(),
) {
    /** Returns this entry followed by all descendants in pre-order. */
    fun flatten(): List<PdfOutlineEntry> = buildList {
        add(this@PdfOutlineEntry)
        for (child in children) {
            addAll(child.flatten())
        }
    }
}

/** Basic metadata extracted from a PDF file before OCR begins. */
data class PdfMetadata(
    val pageCount: Int,
    val title: String?,
    val author: String?,
    val outline: List<PdfOutlineEntry>,
)

/**
 * Platform-backed PDF renderer exposing page metadata and single-page RGB rendering.
 * Implementations keep at most one rendered page in memory at a time.
 */
interface PdfPageSource : AutoCloseable {
    val metadata: PdfMetadata

    /** Without reading the title and the chapters, which can take a while in a large file. */
    val pageCount: Int get() = metadata.pageCount

    /**
     * Renders 0-based [pageIndex] onto a white background at [dpi], capping the longest side
     * at [maxDimension] pixels.
     */
    fun renderPage(
        pageIndex: Int,
        dpi: Int = DEFAULT_RENDER_DPI,
        maxDimension: Int = DEFAULT_MAX_DIMENSION,
    ): RgbImage

    companion object {
        const val DEFAULT_RENDER_DPI = 180
        const val DEFAULT_MAX_DIMENSION = 2400
    }
}

/** Opens the platform-native [PdfPageSource] for [pdfFile]. */
expect fun openPdfPageSource(pdfFile: File): PdfPageSource

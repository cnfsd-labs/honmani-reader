package app.honmani.reader.data.ocr

import app.honmani.reader.data.writeAtomically
import java.io.File
import java.io.IOException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A block inside an OCR-generated EPUB chapter. */
sealed interface OcrEpubBlock {
    data class Heading(val level: Int, val inlines: List<OcrInline>) : OcrEpubBlock
    data class Paragraph(val inlines: List<OcrInline>) : OcrEpubBlock
    data class Figure(val fileName: String, val alt: String = "") : OcrEpubBlock
}

/** A single XHTML chapter written into the generated EPUB 3 archive. */
data class OcrEpubChapter(
    val title: String,
    val blocks: List<OcrEpubBlock>,
)

/** Complete assembled book input for [PdfOcrEpub.write]. */
data class OcrEpubBook(
    val title: String,
    val author: String? = null,
    val direction: WritingDirection = WritingDirection.VERTICAL_RL,
    val coverJpeg: ByteArray? = null,
    val chapters: List<OcrEpubChapter>,
    /** Map of figure basename (e.g. `fig-p1-1.jpg`) to JPEG bytes. */
    val figures: Map<String, ByteArray> = emptyMap(),
)

/**
 * Writes an [OcrEpubBook] as a valid EPUB 3 archive with an uncompressed `mimetype` entry first,
 * `META-INF/container.xml`, `OEBPS/content.opf`, `OEBPS/nav.xhtml`, `OEBPS/style.css`, optional
 * cover & figure JPEGs, and XML-1.0-safe chapter XHTML documents.
 */
object PdfOcrEpub {
    fun write(book: OcrEpubBook, identifier: String, target: File) {
        val chapters = book.chapters.ifEmpty {
            listOf(OcrEpubChapter(title = book.title.ifBlank { "1" }, blocks = emptyList()))
        }
        val safeFigures = LinkedHashMap<String, ByteArray>(book.figures.size)
        for ((name, bytes) in book.figures) {
            val safe = sanitizeFileName(name)
            if (safe.isNotEmpty() && bytes.isNotEmpty()) {
                safeFigures[safe] = bytes
            }
        }

        val ok = writeAtomically(target) { tmp ->
            ZipOutputStream(tmp.outputStream().buffered()).use { zip ->
                // EPUB 3 requires `mimetype` to be the very first entry, uncompressed (STORED).
                val mimetype = "application/epub+zip".toByteArray(Charsets.US_ASCII)
                zip.putNextEntry(
                    ZipEntry("mimetype").apply {
                        method = ZipEntry.STORED
                        size = mimetype.size.toLong()
                        compressedSize = mimetype.size.toLong()
                        crc = CRC32().apply { update(mimetype) }.value
                    },
                )
                zip.write(mimetype)
                zip.closeEntry()

                zip.addText("META-INF/container.xml", CONTAINER_XML)
                zip.addText(
                    "OEBPS/content.opf",
                    packageDocument(book, identifier, chapters.size, safeFigures.keys.toList()),
                )
                zip.addText("OEBPS/nav.xhtml", navigationDocument(book, chapters))
                zip.addText("OEBPS/style.css", stylesheet(book.direction))

                book.coverJpeg?.takeIf { it.isNotEmpty() }?.let { coverBytes ->
                    zip.addBytes("OEBPS/images/cover.jpg", coverBytes)
                }
                for ((name, bytes) in safeFigures) {
                    zip.addBytes("OEBPS/images/$name", bytes)
                }
                chapters.forEachIndexed { index, chapter ->
                    zip.addText(
                        "OEBPS/${chapterFile(index)}",
                        chapterDocument(book.title, chapter, vertical = book.direction == WritingDirection.VERTICAL_RL),
                    )
                }
            }
        }
        if (!ok) {
            throw IOException("Could not write EPUB atomically to ${target.name}")
        }
    }

    private fun ZipOutputStream.addText(name: String, text: String) {
        addBytes(name, text.toByteArray(Charsets.UTF_8))
    }

    private fun ZipOutputStream.addBytes(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    private fun chapterFile(index: Int) = "chapter-${index + 1}.xhtml"

    private fun packageDocument(
        book: OcrEpubBook,
        identifier: String,
        chapterCount: Int,
        figureNames: List<String>,
    ): String = buildString {
        val hasCover = book.coverJpeg?.isNotEmpty() == true
        val progression = if (book.direction == WritingDirection.VERTICAL_RL) "rtl" else "ltr"

        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id" xml:lang="ja">""")
        append("<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">")
        append("<dc:identifier id=\"id\">").append(escape(identifier)).append("</dc:identifier>")
        append("<dc:title>").append(escape(book.title)).append("</dc:title>")
        book.author?.takeIf { it.isNotBlank() }?.let {
            append("<dc:creator>").append(escape(it)).append("</dc:creator>")
        }
        append("<dc:language>ja</dc:language>")
        append("<meta property=\"dcterms:modified\">2000-01-01T00:00:00Z</meta>")
        if (hasCover) {
            append("<meta name=\"cover\" content=\"cover-image\"/>")
        }
        append("</metadata><manifest>")
        append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>")
        append("<item id=\"style\" href=\"style.css\" media-type=\"text/css\"/>")
        if (hasCover) {
            append("<item id=\"cover-image\" href=\"images/cover.jpg\" media-type=\"image/jpeg\" properties=\"cover-image\"/>")
        }
        figureNames.forEachIndexed { idx, name ->
            append("<item id=\"fig-${idx + 1}\" href=\"images/")
                .append(escape(name))
                .append("\" media-type=\"image/jpeg\"/>")
        }
        for (i in 0 until chapterCount) {
            append("<item id=\"c${i + 1}\" href=\"${chapterFile(i)}\" media-type=\"application/xhtml+xml\"/>")
        }
        append("</manifest><spine page-progression-direction=\"$progression\">")
        for (i in 0 until chapterCount) {
            append("<itemref idref=\"c${i + 1}\"/>")
        }
        append("</spine></package>")
    }

    private fun navigationDocument(book: OcrEpubBook, chapters: List<OcrEpubChapter>): String = buildString {
        append(XHTML_START)
        append("<head><title>").append(escape(book.title)).append("</title></head>")
        append("<body><nav epub:type=\"toc\" id=\"toc\"><ol>")
        chapters.forEachIndexed { i, chapter ->
            val label = chapter.title.ifBlank { if (i == 0) book.title else "${i + 1}" }
            append("<li><a href=\"${chapterFile(i)}\">").append(escape(label)).append("</a></li>")
        }
        append("</ol></nav></body></html>")
    }

    private fun chapterDocument(bookTitle: String, chapter: OcrEpubChapter, vertical: Boolean): String = buildString {
        append(XHTML_START)
        append("<head><title>").append(escape(chapter.title.ifBlank { bookTitle })).append("</title>")
        append("<link rel=\"stylesheet\" type=\"text/css\" href=\"style.css\"/></head><body>")
        for (block in chapter.blocks) {
            when (block) {
                is OcrEpubBlock.Heading -> {
                    val tag = "h${block.level.coerceIn(1, 6)}"
                    append("<$tag>").appendInlines(block.inlines, vertical).append("</$tag>")
                }
                is OcrEpubBlock.Paragraph -> {
                    append("<p>").appendInlines(block.inlines, vertical).append("</p>")
                }
                is OcrEpubBlock.Figure -> {
                    val safe = sanitizeFileName(block.fileName)
                    if (safe.isNotEmpty()) {
                        append("<figure><img src=\"images/")
                            .append(escape(safe))
                            .append("\" alt=\"")
                            .append(escape(block.alt))
                            .append("\"/></figure>")
                    }
                }
            }
            append('\n')
        }
        append("</body></html>")
    }

    private fun StringBuilder.appendInlines(inlines: List<OcrInline>, vertical: Boolean): StringBuilder {
        for (inline in inlines) {
            when (inline) {
                is OcrInline.Text -> append(escape(inline.text).let { if (vertical) SHORT_NUMBER.replace(it, "<span class=\"upright\">$0</span>") else it })
                is OcrInline.Ruby -> {
                    append("<ruby>")
                        .append(escape(inline.base))
                        .append("<rt>")
                        .append(escape(inline.reading))
                        .append("</rt></ruby>")
                }
            }
        }
        return this
    }

    /** Numbers that vertical text sets upright in the room of one character, as printed books do; longer ones lie on their side. */
    private val SHORT_NUMBER = Regex("(?<![0-9０-９A-Za-z.,:/\\-‐−])[0-9]{1,3}(?![0-9０-９A-Za-z.,:/%\\-‐−])")

    private fun stylesheet(direction: WritingDirection): String {
        val mode = if (direction == WritingDirection.VERTICAL_RL) "vertical-rl" else "horizontal-tb"
        return buildString {
            append("html, body { writing-mode: $mode; -webkit-writing-mode: $mode; }\n")
            append("h1, h2 { font-weight: bold; margin: 1em 0; }\n")
            append("p { margin: 0; text-indent: 1em; line-height: 1.7; }\n")
            append("figure { margin: 1em 0; text-align: center; page-break-inside: avoid; }\n")
            append("figure img { max-width: 100%; max-height: 95vh; object-fit: contain; }\n")
            append("ruby rt { font-size: 0.5em; }\n")
            append("span.upright { -webkit-text-combine: horizontal; text-combine-upright: all; }\n")
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .filter { it.isLetterOrDigit() || it == '.' || it == '-' || it == '_' }
        return if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") "" else cleaned
    }

    /** Escapes XML markup and drops characters forbidden by XML 1.0 (control chars, U+FFFE/U+FFFF, lone surrogates). */
    internal fun escape(text: String): String = withoutForbiddenXml(text)
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun withoutForbiddenXml(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                Character.isHighSurrogate(c) && i + 1 < text.length && Character.isLowSurrogate(text[i + 1]) -> {
                    out.append(c).append(text[i + 1])
                    i++
                }
                Character.isSurrogate(c) || c == '\uFFFE' || c == '\uFFFF' -> {}
                c < ' ' && c != '\t' && c != '\n' && c != '\r' -> {}
                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    private const val XHTML_START = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n" +
        "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\" " +
        "xml:lang=\"ja\" lang=\"ja\">"

    private const val CONTAINER_XML = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
        "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
        "<rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/>" +
        "</rootfiles></container>"
}

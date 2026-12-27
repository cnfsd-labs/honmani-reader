package app.honmani.reader.data.ocr

import app.honmani.reader.data.library.EpubMetadata
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfOcrEpubTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun sampleJpeg(): ByteArray {
        val img = RgbImage(16, 16, IntArray(16 * 16) { 0x336699 })
        return PlatformImages.encodeJpeg(img, quality = 80)
    }

    @Test
    fun writesValidVerticalEpub3WithCoverFiguresRubyAndNav() {
        val cover = sampleJpeg()
        val figure = sampleJpeg()
        val book = OcrEpubBook(
            title = "吾輩は猫である",
            author = "夏目漱石",
            direction = WritingDirection.VERTICAL_RL,
            coverJpeg = cover,
            figures = mapOf("fig-p1-1.jpg" to figure),
            chapters = listOf(
                OcrEpubChapter(
                    title = "第一章",
                    blocks = listOf(
                        OcrEpubBlock.Heading(1, listOf(OcrInline.Text("第一章"))),
                        OcrEpubBlock.Paragraph(
                            listOf(
                                OcrInline.Ruby("吾輩", "わがはい"),
                                OcrInline.Text("は<猫> & \"犬\" である。"),
                            ),
                        ),
                        OcrEpubBlock.Figure("fig-p1-1.jpg", alt = "挿絵"),
                    ),
                ),
                OcrEpubChapter(
                    title = "第二章",
                    blocks = listOf(
                        OcrEpubBlock.Heading(2, listOf(OcrInline.Text("第二章"))),
                        OcrEpubBlock.Paragraph(listOf(OcrInline.Text("昭和25年、120人、1985年、3.14、7匹、03-1234-567。"))),
                    ),
                ),
            ),
        )

        val epubFile = folder.newFile("vertical.epub")
        PdfOcrEpub.write(book, "urn:sha256:test123", epubFile)

        // Verify library's EpubMetadata parser reads title, author, and JPEG cover cleanly.
        val meta = EpubMetadata.read(epubFile)
        assertEquals("吾輩は猫である", meta.title)
        assertEquals("夏目漱石", meta.author)
        assertNotNull(meta.cover)
        assertEquals("jpg", meta.cover?.extension)

        ZipFile(epubFile).use { zip ->
            val first = zip.entries().nextElement()
            assertEquals("mimetype", first.name)
            assertEquals(ZipEntry.STORED, first.method)
            assertEquals("application/epub+zip", zip.getInputStream(first).readBytes().toString(Charsets.US_ASCII))

            fun text(path: String) = zip.getInputStream(zip.getEntry(path)).readBytes().toString(Charsets.UTF_8)

            val opf = text("OEBPS/content.opf")
            assertTrue(opf, "page-progression-direction=\"rtl\"" in opf)
            assertTrue(opf, "properties=\"cover-image\"" in opf)
            assertTrue(opf, "<meta name=\"cover\" content=\"cover-image\"/>" in opf)
            assertTrue(opf, "images/fig-p1-1.jpg" in opf)

            val style = text("OEBPS/style.css")
            assertTrue(style, "writing-mode: vertical-rl" in style)

            val nav = text("OEBPS/nav.xhtml")
            assertTrue(nav, "href=\"chapter-1.xhtml\">第一章</a>" in nav)
            assertTrue(nav, "href=\"chapter-2.xhtml\">第二章</a>" in nav)

            val ch1 = text("OEBPS/chapter-1.xhtml")
            assertTrue(ch1, "<h1>第一章</h1>" in ch1)
            assertTrue(ch1, "<p><ruby>吾輩<rt>わがはい</rt></ruby>は&lt;猫&gt; &amp; &quot;犬&quot; である。</p>" in ch1)
            assertTrue(ch1, "<figure><img src=\"images/fig-p1-1.jpg\" alt=\"挿絵\"/></figure>" in ch1)
            // Short numbers stand upright in the room of one character, as in print.
            fun upright(number: String) = "<span class=\"upright\">$number</span>"
            val ch2 = text("OEBPS/chapter-2.xhtml")
            assertTrue(ch2, "<p>昭和${upright("25")}年、${upright("120")}人、1985年、3.14、${upright("7")}匹、03-1234-567。</p>" in ch2)
            assertTrue(style, "span.upright" in style)
            assertNotNull(zip.getEntry("OEBPS/images/cover.jpg"))
            assertNotNull(zip.getEntry("OEBPS/images/fig-p1-1.jpg"))

            // Parse every XML/XHTML document strictly to guarantee XML 1.0 well-formedness.
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            for (path in listOf(
                "META-INF/container.xml",
                "OEBPS/content.opf",
                "OEBPS/nav.xhtml",
                "OEBPS/chapter-1.xhtml",
                "OEBPS/chapter-2.xhtml",
            )) {
                val builder = factory.newDocumentBuilder().apply { setErrorHandler(null) }
                zip.getInputStream(zip.getEntry(path)).use { builder.parse(it) }
            }
        }
    }

    @Test
    fun writesHorizontalLtrEpubAndStripsForbiddenXmlChars() {
        val book = OcrEpubBook(
            title = "横書き\u0000本",
            author = "作\u000C者",
            direction = WritingDirection.HORIZONTAL_TB,
            chapters = listOf(
                OcrEpubChapter(
                    title = "Ch\u0001 1",
                    blocks = listOf(
                        OcrEpubBlock.Paragraph(
                            listOf(
                                OcrInline.Text("あ\u0000い\u000B\u001F\uFFFE\uFFFF\uD800う\uDC00え\uD83D\uDE00\t"),
                                OcrInline.Ruby("漢\u0008", "かん\u000E"),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val epubFile = folder.newFile("horizontal.epub")
        PdfOcrEpub.write(book, "urn:sha256:horiz\u0000", epubFile)

        ZipFile(epubFile).use { zip ->
            val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            for (path in listOf("OEBPS/content.opf", "OEBPS/nav.xhtml", "OEBPS/chapter-1.xhtml")) {
                val builder = factory.newDocumentBuilder().apply { setErrorHandler(null) }
                zip.getInputStream(zip.getEntry(path)).use { builder.parse(it) }
            }

            fun text(path: String) = zip.getInputStream(zip.getEntry(path)).readBytes().toString(Charsets.UTF_8)
            assertTrue("page-progression-direction=\"ltr\"" in text("OEBPS/content.opf"))
            assertTrue("writing-mode: horizontal-tb" in text("OEBPS/style.css"))
            val ch1 = text("OEBPS/chapter-1.xhtml")
            assertTrue(ch1, "<p>あいうえ\uD83D\uDE00\t<ruby>漢<rt>かん</rt></ruby></p>" in ch1)
        }

        val meta = EpubMetadata.read(epubFile)
        assertEquals("横書き本", meta.title)
        assertEquals("作者", meta.author)
    }
}

package app.honmani.reader.data.ocr

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfOutlineParserTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun buildMinimalPdfWithOutlines(): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))

        writeAscii("%PDF-1.4\n")
        val offsets = LinkedHashMap<Int, Int>()

        fun addObj(num: Int, body: String) {
            offsets[num] = out.size()
            writeAscii("$num 0 obj\n$body\nendobj\n")
        }

        // 1: Catalog, 2: Pages, 3..5: Pages 0..2, 6: Outlines, 7..9: Outline items, 10: Info
        addObj(1, "<< /Type /Catalog /Pages 2 0 R /Outlines 6 0 R >>")
        addObj(2, "<< /Type /Pages /Kids [3 0 R 4 0 R 5 0 R] /Count 3 >>")
        addObj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] >>")
        addObj(4, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] >>")
        addObj(5, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] >>")
        addObj(6, "<< /Type /Outlines /First 7 0 R /Last 9 0 R /Count 3 >>")
        // UTF-16BE BOM hex string for "第一章" (U+7B2C U+4E00 U+7AE0)
        addObj(
            7,
            "<< /Title <FEFF7B2C4E007AE0> /Parent 6 0 R /First 8 0 R /Last 8 0 R /Next 9 0 R /Dest [3 0 R /Fit] >>",
        )
        // Nested child with escaped parens and /A /GoTo /D action pointing to page 1 (obj 4)
        addObj(
            8,
            "<< /Title (Section 1.1 \\(Intro\\)) /Parent 7 0 R /A << /S /GoTo /D [4 0 R /XYZ 0 792 0] >> >>",
        )
        // Sibling entry with ASCII title pointing to page 2 (obj 5)
        addObj(
            9,
            "<< /Title (Epilogue) /Parent 6 0 R /Prev 7 0 R /Dest [5 0 R /Fit] >>",
        )
        // Document info with UTF-16BE title "猫" (U+732B) and ASCII author
        addObj(10, "<< /Title <FEFF732B> /Author (Soseki) >>")

        val xrefOffset = out.size()
        val totalObjs = offsets.size + 1
        writeAscii("xref\n0 $totalObjs\n")
        writeAscii("0000000000 65535 f \n")
        for (num in 1 until totalObjs) {
            writeAscii("%010d 00000 n \n".format(offsets[num]!!))
        }
        writeAscii("trailer\n<< /Size $totalObjs /Root 1 0 R /Info 10 0 R >>\n")
        writeAscii("startxref\n$xrefOffset\n%%EOF\n")
        return out.toByteArray()
    }

    @Test
    fun whatAProgramFillsInIsNoName() {
        assertNull(realName("https://imagemagick.org"))
        assertNull(realName("Untitled"))
        assertNull(realName("  "))
        assertEquals("夏目漱石", realName(" 夏目漱石 "))
    }

    @Test
    fun parsesUtf16BeAndAsciiOutlinesAndGoToDestinations() {
        val pdfBytes = buildMinimalPdfWithOutlines()
        val entries = PdfOutlineParser.parse(pdfBytes)

        assertEquals(2, entries.size)
        assertEquals("第一章", entries[0].title)
        assertEquals(0, entries[0].pageIndex)
        assertEquals(0, entries[0].level)

        assertEquals(1, entries[0].children.size)
        assertEquals("Section 1.1 (Intro)", entries[0].children[0].title)
        assertEquals(1, entries[0].children[0].pageIndex)
        assertEquals(1, entries[0].children[0].level)

        assertEquals("Epilogue", entries[1].title)
        assertEquals(2, entries[1].pageIndex)
        assertEquals(0, entries[1].level)

        // Verify file-backed RandomAccessFile parsing & /Info metadata too.
        val file = folder.newFile("sample.pdf")
        file.writeBytes(pdfBytes)
        assertEquals(entries, PdfOutlineParser.parse(file))

        val info = PdfOutlineParser.parseInfo(file)
        assertEquals("猫", info.title)
        assertEquals("Soseki", info.author)
    }

    @Test
    fun malformedAndCyclicPdfInputsReturnEmptySafely() {
        assertTrue(PdfOutlineParser.parse(ByteArray(0)).isEmpty())
        assertTrue(PdfOutlineParser.parse("not a pdf at all".toByteArray()).isEmpty())
        assertTrue(PdfOutlineParser.parse("%PDF-1.7\nstartxref\n999999999\n%%EOF".toByteArray()).isEmpty())

        // Cyclic outline references must terminate cleanly without hanging or throwing.
        val cyclic = (
            "%PDF-1.4\n" +
                "1 0 obj << /Type /Catalog /Pages 2 0 R /Outlines 4 0 R >> endobj\n" +
                "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n" +
                "3 0 obj << /Type /Page /Parent 2 0 R >> endobj\n" +
                "4 0 obj << /Type /Outlines /First 5 0 R >> endobj\n" +
                "5 0 obj << /Title (Loop) /Next 5 0 R /First 5 0 R /Dest [3 0 R /Fit] >> endobj\n" +
                "trailer << /Root 1 0 R >>\n%%EOF"
            ).toByteArray(Charsets.ISO_8859_1)
        val cyclicResult = PdfOutlineParser.parse(cyclic)
        assertEquals(1, cyclicResult.size)
        assertEquals("Loop", cyclicResult[0].title)
        assertEquals(0, cyclicResult[0].pageIndex)
    }
}

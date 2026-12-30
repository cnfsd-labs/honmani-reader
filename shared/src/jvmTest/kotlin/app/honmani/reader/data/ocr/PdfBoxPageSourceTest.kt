package app.honmani.reader.data.ocr

import java.io.File
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PdfBoxPageSourceTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun pdf(title: String, author: String): File = temp.newFile().also { file ->
        PDDocument().use {
            it.addPage(PDPage())
            it.documentInformation.title = title
            it.documentInformation.author = author
            it.save(file)
        }
    }

    @Test
    fun titleAndAuthorAreRead_butNotWhatAScannerPutsThere() {
        PdfBoxPageSource(pdf(" 坊っちゃん ", "夏目漱石")).use {
            assertEquals("坊っちゃん", it.metadata.title)
            assertEquals("夏目漱石", it.metadata.author)
            assertEquals(1, it.metadata.pageCount)
        }
        PdfBoxPageSource(pdf("無題", "Anonymous")).use {
            assertNull(it.metadata.title)
            assertNull(it.metadata.author)
        }
    }
}

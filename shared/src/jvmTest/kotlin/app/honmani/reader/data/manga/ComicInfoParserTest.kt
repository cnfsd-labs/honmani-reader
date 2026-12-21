package app.honmani.reader.data.manga

import app.honmani.reader.data.UnsupportedXmlException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.xml.sax.SAXException

class ComicInfoParserTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun parsesStandardComicInfoFields() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
            <ComicInfo xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
              <Series>よつばと！</Series>
              <Title>ひっこし</Title>
              <Number>1.5</Number>
              <Volume>1</Volume>
              <PageCount>34</PageCount>
              <Summary>夏の引っ越しの一日。</Summary>
              <Writer>あずまきよひこ</Writer>
              <Manga>YesAndRightToLeft</Manga>
            </ComicInfo>
        """.trimIndent()

        val info = ComicInfoParser.parse(xml.toByteArray(Charsets.UTF_8))
        assertEquals("よつばと！", info.series)
        assertEquals("ひっこし", info.title)
        assertEquals("1.5", info.number)
        assertEquals(1.5f, info.chapterNumberFloat ?: -1f, 1e-5f)
        assertEquals("1", info.volume)
        assertEquals(34, info.pageCount)
        assertEquals("夏の引っ越しの一日。", info.summary)
        assertEquals("あずまきよひこ", info.writer)
        assertEquals("YesAndRightToLeft", info.manga)
        assertTrue(info.isRightToLeft)
    }

    @Test
    fun rejectsXxeAndEntityExpansionPayloads() {
        val secret = folder.newFile("secret.txt").apply { writeText("TOP-SECRET-VALUE") }
        val xxe = """<?xml version="1.0"?>
            <!DOCTYPE ComicInfo [<!ENTITY secret SYSTEM "${secret.toURI()}">]>
            <ComicInfo><Title>&secret;</Title></ComicInfo>
        """.trimIndent()

        try {
            val info = ComicInfoParser.parse(xxe.toByteArray(Charsets.UTF_8))
            assertFalse("TOP-SECRET-VALUE" in (info.title ?: ""))
            fail("Expected UnsupportedXmlException or SAXException for XXE payload")
        } catch (_: UnsupportedXmlException) {
            // Expected via SafeXml.
        } catch (_: SAXException) {
            // Also rejected safely.
        }
    }
}

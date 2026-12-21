package app.honmani.reader.sharedui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedSettingsIndexTest {
    @Test
    fun everyEntryHasValidTitleAndSummary() {
        assertTrue(SharedSettingsEntry.entries.isNotEmpty())
        for (entry in SharedSettingsEntry.entries) {
            assertTrue("${entry.name} title must not be blank", entry.title.isNotBlank())
            assertTrue("${entry.name} summary must not be blank", entry.summary.isNotBlank())
        }
    }

    @Test
    fun includesOcrMangaAiAndAnkiConnectEntries() {
        val entries = SharedSettingsEntry.entries.toSet()
        assertTrue(SharedSettingsEntry.OCR_MODELS in entries)
        assertTrue(SharedSettingsEntry.MANGA_OCR_MODELS in entries)
        assertTrue(SharedSettingsEntry.MANGA_FOLDERS in entries)
        assertTrue(SharedSettingsEntry.MIHON_AUTO_SYNC in entries)
        assertTrue(SharedSettingsEntry.AI_EXPLAIN in entries)
        assertTrue(SharedSettingsEntry.ANKI_CONNECT in entries)
        assertTrue(SharedSettingsEntry.VERTICAL_PAGE_SNAP in entries)
    }

    @Test
    fun searchRanksDirectMatchesFirst() {
        val ankiResults = SharedSettingsSearch.search("AnkiConnect")
        assertFalse(ankiResults.isEmpty())
        assertEquals(SharedSettingsEntry.ANKI_CONNECT, ankiResults.first())

        val geminiResults = SharedSettingsSearch.search("gemini")
        assertTrue(SharedSettingsEntry.AI_EXPLAIN in geminiResults)

        val tachibkResults = SharedSettingsSearch.search("tachibk")
        assertTrue(SharedSettingsEntry.MIHON_AUTO_SYNC in tachibkResults)

        val ndlResults = SharedSettingsSearch.search("NDLOCR")
        assertEquals(SharedSettingsEntry.OCR_MODELS, ndlResults.first())

        val emptyResults = SharedSettingsSearch.search("   ")
        assertEquals(SharedSettingsEntry.entries.size, emptyResults.size)
    }

    @Test
    fun allSharedLicencesLoadNonEmptyText() {
        for (licence in SharedLicence.entries) {
            val text = SharedLicenceData.loadText(licence)
            assertTrue("${licence.name} text must not be blank", text.isNotBlank())
            val paragraphs = SharedLicenceData.paragraphs(text)
            assertTrue("${licence.name} paragraphs must not be empty", paragraphs.isNotEmpty())
        }
    }
}

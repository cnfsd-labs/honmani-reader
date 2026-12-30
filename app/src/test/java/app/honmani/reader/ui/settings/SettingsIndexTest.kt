package app.honmani.reader.ui.settings

import app.honmani.reader.sharedui.platform.textOf
import org.jetbrains.compose.resources.StringResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The settings index and the search over it, with the app's real strings. */
@RunWith(RobolectricTestRunner::class)
class SettingsIndexTest {
    private fun text(id: StringResource): String = textOf(id)

    private fun find(query: String): List<SettingsEntry> = SettingsSearch.search(query, ::text)

    @Test
    fun everyEntryHasTextAndItsRowIsOnItsPageOrTheGroupAbove() {
        for (entry in SettingsEntry.entries) {
            assertTrue("$entry title", text(entry.title).isNotBlank())
            entry.summary?.let { assertTrue("$entry summary", text(it).isNotBlank()) }
            entry.keywords?.let { assertTrue("$entry keywords", text(it).isNotBlank()) }
            val row = entry.row
            if (row != null) assertTrue("$entry", row.page in entry.page.trail())
        }
    }

    @Test
    fun anEntryOnAGroupPageNamesTheBlockThatHoldsIt() {
        val groupPages = SettingsRow.entries.map { it.page }.toSet()
        for (entry in SettingsEntry.entries) {
            if (entry.page in groupPages) assertTrue("$entry", entry.row != null)
        }
    }

    @Test
    fun whatAnkiUsersLookForIsFound() {
        assertTrue(SettingsEntry.REVIEW_REMINDER in find("notification"))
        assertTrue(SettingsEntry.HOW_IT_WORKS in find("fsrs"))
        for (word in listOf("suspend", "bury")) assertEquals(SettingsEntry.LEAVE_OUT_CARD, find(word).first())
        assertEquals(SettingsEntry.STATISTICS, find("statistics").first())
    }

    @Test
    fun everyBlockHoldsAtLeastOneSetting() {
        val used = SettingsEntry.entries.mapNotNull { it.row }.toSet()
        assertEquals(emptyList<SettingsRow>(), SettingsRow.entries.filter { it !in used })
    }

    @Test
    fun anEntryWithDetailsBehindTheInfoButtonHasDetails() {
        for (entry in SettingsEntry.entries.filter { it.summaryInInfo }) assertTrue("$entry", entry.summary != null)
    }

    @Test
    fun theBookServerBlocksShowOnlyOnceAServerIsAdded() {
        for (row in listOf(SettingsRow.AUTO_IMPORT, SettingsRow.MOBILE_DATA)) {
            assertFalse(row.isShown(hasCatalogs = false, isDesktop = false))
            assertTrue(row.isShown(hasCatalogs = true, isDesktop = false))
        }
        assertTrue(SettingsRow.BACKUP.isShown(hasCatalogs = false, isDesktop = false))
        assertFalse(SettingsEntry.MOBILE_DATA.isShown(hasCatalogs = false, isDesktop = false))
        assertTrue(SettingsEntry.ANKI_DECK.isShown(hasCatalogs = false, isDesktop = false))
    }

    @Test
    fun aComputerDoesNotShowWhatOnlyAPhoneHas() {
        fun onDesktop(row: SettingsRow) = row.isShown(hasCatalogs = true, isDesktop = true)
        for (row in listOf(SettingsRow.KEEP_PLAYING, SettingsRow.WIDGET, SettingsRow.MOBILE_DATA, SettingsRow.DIAGNOSTICS)) {
            assertFalse("$row", onDesktop(row))
        }
        for (row in listOf(SettingsRow.BACKUP, SettingsRow.PROGRESS_SYNC, SettingsRow.AUTO_IMPORT)) assertTrue("$row", onDesktop(row))
        // The search follows: what is hidden is not found either.
        assertFalse(SettingsEntry.WIDGET_HOURLY.isShown(hasCatalogs = true, isDesktop = true))
        assertFalse(SettingsEntry.READER_VOLUME_KEYS.isShown(hasCatalogs = true, isDesktop = true))
        assertTrue(SettingsEntry.ANKI_CONNECT.isShown(hasCatalogs = true, isDesktop = true))
        assertFalse(SettingsEntry.ANKI_CONNECT.isShown(hasCatalogs = true, isDesktop = false))
    }

    @Test
    fun aBlankQueryFindsNothing() {
        assertTrue(find("").isEmpty())
        assertTrue(find("   ").isEmpty())
        assertTrue(find("!?").isEmpty())
    }

    @Test
    fun aTitleWordFindsItsSettingFirst() {
        assertEquals(SettingsEntry.PITCH, find("pitch").first())
        assertEquals(SettingsEntry.ANKI_DECK, find("deck").first())
        assertEquals(SettingsEntry.LOOKUP_ANIMATION, find("animate").first())
    }

    @Test
    fun aPluralFindsTheSingular() {
        assertEquals(SettingsEntry.ANKI_DECK, find("decks").first())
    }

    @Test
    fun everyWordTypedHasToMatch() {
        assertEquals(SettingsEntry.ACCENT, find("accent colour").first())
        assertTrue(find("deck zzzz").isEmpty())
        assertTrue(find("zzzz").isEmpty())
    }

    @Test
    fun hiddenSearchWordsFindASettingByAnotherName() {
        assertTrue(SettingsEntry.ANKI_CUSTOM_NOTE_TYPE in find("lapis"))
        assertTrue(SettingsEntry.ANKI_CUSTOM_NOTE_TYPE in find("field mapping"))
        assertTrue(SettingsEntry.READER_COLOURS in find("dark"))
        assertTrue(SettingsEntry.PROGRESS_SYNC in find("koreader"))
        assertTrue(SettingsEntry.VOICE_GOOGLE_KEY in find("tts"))
    }

    @Test
    fun theGroupAPageIsInFindsItsSettings() {
        val found = find("backup")
        assertEquals(SettingsEntry.BACKUP, found.first())
        assertTrue(SettingsEntry.SYNC_FOLDER in found)
    }

    @Test
    fun theDetailsAreSearchedTooAndAnApostropheDoesNotGetInTheWay() {
        assertTrue(SettingsEntry.DAILY_GOAL in find("goal today"))
        assertTrue(SettingsEntry.DAILY_GOAL in find("today's"))
    }

    @Test
    fun aTitleMatchBeatsADetailsMatch() {
        val found = find("sync")
        val title = found.indexOf(SettingsEntry.SYNC_FOLDER)
        val details = found.indexOf(SettingsEntry.BACKUP_FOLDER)
        assertTrue(title >= 0)
        if (details >= 0) assertTrue(title < details)
    }

    @Test
    fun oneOrTwoLettersFindOnlyTheStartOfAWord() {
        // "ig" is inside "Furigana" but starts none of its words.
        assertFalse(SettingsEntry.READER_FURIGANA in find("ig"))
        assertTrue(SettingsEntry.READER_FURIGANA in find("fu"))
    }

    @Test
    fun theSameQueryAlwaysGivesTheSameOrder() {
        assertEquals(find("known"), find("known"))
        assertTrue(SettingsEntry.KNOWN_WORDS in find("known words"))
    }
}

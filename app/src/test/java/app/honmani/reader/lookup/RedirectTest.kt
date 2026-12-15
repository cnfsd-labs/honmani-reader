package app.honmani.reader.lookup

import app.honmani.reader.data.dictionary.Glossary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RedirectTest {
    @Test
    fun readingTheGlossarysBytesFindsWhatReadingItsTextFinds() {
        val glossaries = listOf(
            """["to eat"]""",
            """[["生れる",["past"]]]""",
            """  [ ["生れる", ["past", "continuative"]] ]""",
            """[{"type":"structured-content","content":{"tag":"a","href":"?query=生まれる","content":"⟶ 生まれる"}}]""",
            "　[[\"生れる\",[\"past\"]]]",
            "　[\"to eat\"]",
            """[]""",
            "",
            "[",
            """not json""",
        )
        for (json in glossaries) {
            for (sequence in listOf(null, 0L, 12L, -12L)) {
                assertEquals("$sequence $json", Redirect.target(sequence, json), Redirect.target(sequence, Glossary.plain(json)))
            }
        }
    }

    @Test
    fun anOrdinaryEntryIsNoPointer() {
        assertNull(Redirect.target(5L, Glossary.plain("""["cat"]""")))
        assertEquals(Redirect.Target("生れる", conjugated = false), Redirect.target(5L, Glossary.plain("""[["生れる",["past"]]]""")))
    }
}

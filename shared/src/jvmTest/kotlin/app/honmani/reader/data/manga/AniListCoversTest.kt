package app.honmani.reader.data.manga

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AniListCoversTest {
    private fun entry(native: String, romaji: String, cover: String, synonyms: String = "", adult: Boolean = false) =
        """{"title":{"romaji":"$romaji","english":null,"native":"$native"},"synonyms":[$synonyms],"isAdult":$adult,
           "coverImage":{"extraLarge":"https://s4.anilist.co/$cover","large":null}}"""

    private fun answer(vararg media: String) = """{"data":{"Page":{"media":[${media.joinToString(",")}]}}}"""

    @Test
    fun onlyTheVeryTitleCounts() {
        val found = answer(entry("新よつばと！", "Shin Yotsuba to!", "new.jpg"), entry("よつばと！", "Yotsuba to!", "right.jpg", "\"Yotsuba&!\""))
        for (title in listOf("よつばと!", "yotsuba to", "Yotsuba&!", "[Group] よつばと！ (Raw)")) {
            assertEquals(title, "https://s4.anilist.co/right.jpg", AniListCovers.coverIn(found, title))
        }
        assertNull(AniListCovers.coverIn(found, "よつば"))
        assertNull(AniListCovers.coverIn(found, "!?"))
    }

    @Test
    fun aMainTitleGoesBeforeAnotherEntrysSynonym() {
        val found = answer(entry("別", "Betsu", "other.jpg", "\"Monster\""), entry("モンスター", "MONSTER", "right.jpg"))
        assertEquals("https://s4.anilist.co/right.jpg", AniListCovers.coverIn(found, "Monster"))
    }

    @Test
    fun adultEntriesAndOtherServersAreLeftOut() {
        assertNull(AniListCovers.coverIn(answer(entry("あ", "A", "a.jpg", adult = true)), "あ"))
        assertNull(AniListCovers.coverIn(answer(entry("あ", "A", "a.jpg").replace("s4.anilist.co", "example.org")), "あ"))
        assertTrue(AniListCovers.isCoverAddress("https://s4.anilist.co/a.jpg"))
        for (url in listOf("http://s4.anilist.co/a.jpg", "https://evilanilist.co/a.jpg", "https://anilist.co@example.org/a")) {
            assertFalse(url, AniListCovers.isCoverAddress(url))
        }
    }

    @Test
    fun anAnswerThatIsNoneIsAnError() {
        assertThrows(IOException::class.java) { AniListCovers.coverIn("<html>", "あ") }
        assertThrows(IOException::class.java) { AniListCovers.coverIn("""{"errors":[],"data":null}""", "あ") }
    }
}

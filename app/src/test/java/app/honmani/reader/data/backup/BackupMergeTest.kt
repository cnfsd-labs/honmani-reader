package app.honmani.reader.data.backup

import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Merging two copies of a word: the first lookup comes only from a copy that was looked up. */
class BackupMergeTest {
    private fun entity(lookups: Int, first: Long) = WordEntity(
        expression = "猫", reading = "ねこ", gloss = "cat", lookupCount = lookups, firstLookedUpAt = first,
        lastLookedUpAt = first, rankKey = 1.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
    )

    private fun backup(lookups: Int, first: Long) = BackupWord(
        expression = "猫", reading = "ねこ", gloss = "cat", status = "NEW", lookupCount = lookups, firstLookedUpAt = first,
        lastLookedUpAt = first, rankKey = 1.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 1,
    )

    @Test
    fun aPreparedCopyNeverLookedUpDoesNotGiveTheFirstLookup() {
        assertEquals(500L, Backup.merge(entity(lookups = 2, first = 500), backup(lookups = 0, first = 100)).firstLookedUpAt)
        assertEquals(500L, Backup.merge(entity(lookups = 0, first = 100), backup(lookups = 2, first = 500)).firstLookedUpAt)
    }

    @Test
    fun otherwiseTheEarlierFirstLookupWins() {
        assertEquals(100L, Backup.merge(entity(lookups = 1, first = 500), backup(lookups = 3, first = 100)).firstLookedUpAt)
        assertEquals(100L, Backup.merge(entity(lookups = 0, first = 500), backup(lookups = 0, first = 100)).firstLookedUpAt)
    }

    @Test
    fun theLearnedDateComesFromTheKnownCopies_theLaterOfTwo() {
        val known = entity(lookups = 1, first = 100).copy(status = WordStatus.LEARNED, learnedAt = 300)
        val knownThere = backup(lookups = 1, first = 100).copy(status = "LEARNED", learnedAt = 400)
        assertEquals(400L, Backup.merge(known, knownThere).learnedAt)
        // An older backup has no date: the phone's stays.
        assertEquals(300L, Backup.merge(known, knownThere.copy(learnedAt = null)).learnedAt)
        assertEquals(400L, Backup.merge(entity(lookups = 1, first = 100), knownThere).learnedAt)
        // A later lookup on this phone takes "learned" back, and the date with it.
        assertNull(Backup.merge(entity(lookups = 1, first = 500), knownThere).learnedAt)
    }
}

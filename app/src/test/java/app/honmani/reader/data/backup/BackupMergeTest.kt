package app.honmani.reader.data.backup

import app.honmani.reader.data.words.WordEntity
import org.junit.Assert.assertEquals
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
}

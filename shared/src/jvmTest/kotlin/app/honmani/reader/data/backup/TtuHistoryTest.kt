package app.honmani.reader.data.backup

import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TtuHistoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = LocalDate.of(2026, 12, 29).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun read(vararg entries: Pair<String, String>): BackupFile? {
        val file = File(folder.root, "export.zip")
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
        }
        return TtuHistory.read(file, now, ZoneOffset.UTC)
    }

    @Test
    fun aBooksPlaceAndDaysComeOver() {
        val history = read(
            "こころ/bookdata_1_6_160000_1_1.zip" to "not looked at",
            "こころ/progress_1_6_1700000000000_0.25.json" to """{"dataId":0,"exploredCharCount":40000,"progress":0.25,"lastBookmarkModified":1700000000000}""",
            "こころ/statistics_1_6_1_40000_7200.json" to
                """[{"title":"こころ","dateKey":"2023-11-01","charactersRead":15000,"readingTime":3600.4,"minReadingSpeed":1,"lastStatisticModified":5},
                    {"title":"こころ","dateKey":"2023-11-02","charactersRead":25000,"readingTime":3600,"lastStatisticModified":6},
                    {"title":"こころ","dateKey":"nonsense","charactersRead":1,"readingTime":1},
                    {"title":"こころ","dateKey":"2023-11-03","charactersRead":-4,"readingTime":0}]""",
        )!!
        val book = history.books.single()
        assertEquals("ttu:こころ", book.key)
        assertEquals("こころ", book.book!!.title)
        assertEquals(40_000L, book.book!!.characters)
        assertEquals(0.25f, book.book!!.progress)
        assertEquals(1_700_000_000_000L, book.book!!.lastOpenedAt)
        assertNull(book.book!!.finishedAt)
        assertEquals(
            listOf(BackupReadingDay("ttu:こころ", "2023-11-01", 3600, 15_000, device = "ttu"), BackupReadingDay("ttu:こころ", "2023-11-02", 3600, 25_000, device = "ttu")),
            history.readingDays.sortedBy { it.day },
        )
        assertTrue(history.contents().history)
    }

    @Test
    fun aDriveFolderWithEscapedAndNumberedNames() {
        val history = read(
            "ttu-reader-data/What%3F 1+1~ttu-dend~/progress_1_6_9_1.json" to """{"exploredCharCount":10,"progress":"99.9%","lastBookmarkModified":9}""",
            "ttu-reader-data/吾輩は猫である (2)/statistics_1_6_1.json" to
                """[{"title":"吾輩は 猫である","dateKey":"2024-01-01","charactersRead":10,"readingTime":60,"completedBook":1}]""",
            "ttu-reader-data/吾輩は猫である (2)/progress_1_6_9_1.json" to """{"exploredCharCount":7,"progress":null,"lastBookmarkModified":null}""",
        )!!
        val (question, cat) = history.books
        assertEquals("What? 1+1.", question.book!!.title)
        assertEquals("read to its end", 9L, question.book!!.finishedAt)
        assertEquals("the statistics know the title", "ttu:吾輩は猫である", cat.key)
        assertEquals(7L, cat.book!!.characters)
        assertEquals(LocalDate.of(2024, 1, 1).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), cat.book!!.finishedAt)
    }

    @Test
    fun aDamagedFileLeavesTheOthersAndOtherZipsAreNone() {
        assertEquals(listOf("ttu:b"), read("a/progress_1.json" to "{", "b/statistics_1.json" to "[]")!!.books.map { it.key })
        assertNull(read("honmani-backup.json" to "{}", "x/other.json" to "{}"))
        assertNull(TtuHistory.read(File(folder.root, "text").apply { writeText("no zip") }, now))
    }

    @Test
    fun titlesMeetWithoutSpacesAndWidths() {
        assertEquals(TtuHistory.keyOf("ＡＢＣ　殺人事件"), TtuHistory.keyOf("abc殺人事件 "))
    }
}

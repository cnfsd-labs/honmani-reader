package app.honmani.reader.anki

import android.database.sqlite.SQLiteDatabase
import app.honmani.reader.data.decks.NoteProgress
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The .apkg writer on its own: the zip, the collection's schema and the ids Anki matches on. */
@RunWith(RobolectricTestRunner::class)
class AnkiPackageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_800_000_000_000L

    private fun fields(word: String, reading: String = "よみ") =
        AnkiCard.FIELDS.map { "" }.toMutableList().also {
            it[0] = word
            it[1] = reading
        }

    private fun write(notes: List<AnkiPackage.Note>, deck: String = "Honmani"): Map<String, ByteArray> {
        val out = ByteArrayOutputStream()
        AnkiPackage.write(notes, deck, folder.newFolder(), out, now)
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(out.toByteArray().inputStream()).use { zip ->
            while (true) entries[(zip.nextEntry ?: break).name] = zip.readBytes()
        }
        return entries
    }

    private fun <T> Map<String, ByteArray>.collection(block: (SQLiteDatabase) -> T): T {
        val file = folder.newFile().apply { writeBytes(getValue("collection.anki2")) }
        return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use(block)
    }

    @Test
    fun theOutputIsAZipWithTheCollectionTheMediaMapAndTheAudio() {
        val audio = folder.newFile("name.mp3").apply { writeText("audio-bytes") }
        val entries = write(listOf(AnkiPackage.Note(fields("名前"), listOf(audio))))

        assertEquals(listOf("collection.anki2", "media", "0"), entries.keys.toList())
        assertTrue(entries.getValue("collection.anki2").decodeToString(endIndex = 15).startsWith("SQLite format 3"))
        val media = Json.parseToJsonElement(entries.getValue("media").decodeToString()) as JsonObject
        assertEquals("name.mp3", media.getValue("0").jsonPrimitive.content)
        assertEquals("audio-bytes", entries.getValue("0").decodeToString())
    }

    @Test
    fun withoutAudioTheMediaMapIsEmpty() {
        val entries = write(listOf(AnkiPackage.Note(fields("名前"))))

        assertEquals(listOf("collection.anki2", "media"), entries.keys.toList())
        assertEquals("{}", entries.getValue("media").decodeToString())
    }

    @Test
    fun reviewProgressComesAlong_andHonmaniReadsItBack() {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun noon(daysAgo: Long) = today.minusDays(daysAgo).atTime(12, 0).atZone(zone).toInstant()
        fun progress(due: Long, suspended: Boolean = false) = AnkiPackage.CardProgress(
            due = today.plusDays(due), stability = 9.87654321, difficulty = 5.4321, reps = 3, lapses = 1, suspended = suspended, lastReview = noon(4),
            reviews = listOf(AnkiPackage.Review(noon(10), 3), AnkiPackage.Review(noon(5), 1), AnkiPackage.Review(noon(4), 3)),
        )
        val file = folder.newFile("progress.apkg")
        file.outputStream().use { out ->
            AnkiPackage.write(
                listOf(
                    AnkiPackage.Note(fields("新")),
                    AnkiPackage.Note(fields("六"), progress = progress(6)),
                    AnkiPackage.Note(fields("遅"), progress = progress(-2)),
                    AnkiPackage.Note(fields("休"), progress = progress(6, suspended = true)),
                ),
                "Honmani", folder.newFolder(), out, now,
            )
        }
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(file.inputStream()).use { zip -> while (true) entries[(zip.nextEntry ?: break).name] = zip.readBytes() }
        entries.collection { db ->
            db.rawQuery("SELECT type, queue, due, ivl, reps, lapses, data FROM cards ORDER BY id", null).use {
                fun row() = (0..5).map(it::getInt).also { _ -> it.moveToNext() }
                it.moveToFirst()
                assertEquals(listOf(0, 0, 1, 0, 0, 0), row())
                assertTrue("\"s\":9.8765" in it.getString(6) && "\"d\":5.432" in it.getString(6))
                // Day 0 is that of the overdue card.
                assertEquals(listOf(2, 2, 8, 10, 3, 1), row())
                assertEquals(listOf(2, 2, 0, 2, 3, 1), row())
                assertEquals(listOf(2, -1, 8, 10, 3, 1), row())
            }
            db.rawQuery("SELECT ease, ivl, lastIvl, type FROM revlog WHERE cid = (SELECT MIN(cid) FROM revlog) ORDER BY id", null).use {
                val rows = generateSequence { if (it.moveToNext()) (0..3).map(it::getInt) else null }.toList()
                assertEquals(listOf(listOf(3, 5, 0, 0), listOf(1, 1, 5, 1), listOf(3, 10, 1, 1)), rows)
            }
        }
        app.honmani.reader.data.decks.AnkiPackage.open(file, folder.newFolder(), now).use { read ->
            val byWord = read.noteTypes.single().notes.associate { it.fields[0] to it.progress }
            assertEquals(NoteProgress(10, 6), byWord["六"])
            assertEquals(NoteProgress(2, 0), byWord["遅"])
            assertEquals(null, byWord["新"])
            assertEquals(null, byWord["休"])
        }
    }

    @Test
    fun theSameAudioFileIsStoredOnce() {
        val audio = folder.newFile("shared.mp3").apply { writeText("x") }
        val entries = write(
            listOf(AnkiPackage.Note(fields("a"), listOf(audio)), AnkiPackage.Note(fields("b"), listOf(audio))),
        )

        assertEquals(setOf("collection.anki2", "media", "0"), entries.keys)
    }

    @Test
    fun theCollectionIsSchema11WithTheFixedNoteTypeAndTheDeck() {
        val entries = write(listOf(AnkiPackage.Note(fields("名前"))), deck = "日本語::Honmani")

        entries.collection { db ->
            db.rawQuery("SELECT ver, models, decks, conf FROM col", null).use {
                assertEquals(1, it.count)
                it.moveToFirst()
                assertEquals(11, it.getInt(0))
                val models = Json.parseToJsonElement(it.getString(1)).jsonObject
                assertEquals(setOf(AnkiPackage.NOTE_TYPE_ID.toString()), models.keys)
                val type = models.getValue(AnkiPackage.NOTE_TYPE_ID.toString()).jsonObject
                assertEquals(AnkiPackage.NOTE_TYPE_ID.toString(), type.getValue("id").jsonPrimitive.content)
                assertEquals(AnkiCard.NOTE_TYPE, type.getValue("name").jsonPrimitive.content)
                val decks = Json.parseToJsonElement(it.getString(2)).jsonObject
                val deckId = AnkiPackage.deckId("日本語::Honmani").toString()
                assertEquals("日本語::Honmani", decks.getValue(deckId).jsonObject.getValue("name").jsonPrimitive.content)
                assertTrue("\"curModel\":${AnkiPackage.NOTE_TYPE_ID}" in it.getString(3))
            }
            db.rawQuery("SELECT mid FROM notes", null).use {
                it.moveToFirst()
                assertEquals(AnkiPackage.NOTE_TYPE_ID, it.getLong(0))
            }
        }
    }

    @Test
    fun aDeckNamedDefaultIsAnkisOwnDeck_notASecondOne() {
        val entries = write(listOf(AnkiPackage.Note(fields("名前"))), deck = "default")

        assertEquals(1L, AnkiPackage.deckId("Default"))
        entries.collection { db ->
            db.rawQuery("SELECT decks FROM col", null).use {
                it.moveToFirst()
                val decks = Json.parseToJsonElement(it.getString(0)).jsonObject
                assertEquals(setOf("1"), decks.keys)
            }
            db.rawQuery("SELECT did FROM cards", null).use {
                it.moveToFirst()
                assertEquals(1L, it.getLong(0))
            }
        }
    }

    @Test
    fun theSortFieldIsThePlainTextTheChecksumIsTakenFrom() {
        val entries = write(listOf(AnkiPackage.Note(fields("<b>A&amp;B</b> &lt;x&gt;"))))

        entries.collection { db ->
            db.rawQuery("SELECT sfld FROM notes", null).use {
                it.moveToFirst()
                assertEquals("A&B <x>", it.getString(0))
            }
        }
    }

    @Test
    fun aNotesGuidComesFromItsWordAndReadingOnly() {
        val first = fields("名前", "なまえ")
        val sameWord = fields("名前", "なまえ").also { it[3] = "another meaning" }
        val otherReading = fields("名前", "めい")
        val otherWord = fields("犬", "なまえ")

        assertEquals(AnkiPackage.guid(first), AnkiPackage.guid(sameWord))
        assertNotEquals(AnkiPackage.guid(first), AnkiPackage.guid(otherReading))
        assertNotEquals(AnkiPackage.guid(first), AnkiPackage.guid(otherWord))
        assertTrue(AnkiPackage.guid(first).matches(Regex("honmani-[0-9a-f]{16}")))

        val entries = write(listOf(AnkiPackage.Note(first), AnkiPackage.Note(otherWord)))
        entries.collection { db ->
            db.rawQuery("SELECT guid FROM notes ORDER BY id", null).use {
                val guids = generateSequence { if (it.moveToNext()) it.getString(0) else null }.toList()
                assertEquals(listOf(AnkiPackage.guid(first), AnkiPackage.guid(otherWord)), guids)
            }
        }
    }

    @Test
    fun theSameInputGivesTheSameContent() {
        val audio = folder.newFile("name.mp3").apply { writeText("audio") }
        val notes = listOf(AnkiPackage.Note(fields("名前"), listOf(audio)), AnkiPackage.Note(fields("犬")))

        val one = write(notes)
        val two = write(notes)

        assertEquals(one.keys, two.keys)
        for (name in one.keys) assertTrue("$name differs", one.getValue(name).contentEquals(two.getValue(name)))
        assertFalse(one.getValue("collection.anki2").isEmpty())
    }

    @Test
    fun theWorkDirectoryKeepsNoDatabaseAfterwards() {
        val work: File = folder.newFolder("work")
        AnkiPackage.write(listOf(AnkiPackage.Note(fields("名前"))), "Honmani", work, ByteArrayOutputStream(), now)

        assertEquals(emptyList<String>(), work.list()?.toList().orEmpty())
    }

    @Test
    fun theSentenceNoteTypeHasAnotherIdAndGuidThanHonmanis() {
        val honmani = listOf("名前", "なまえ")
        assertTrue(AnkiPackage.guid(honmani).startsWith("honmani-"))
        assertTrue(AnkiPackage.guid(honmani, SentenceCard.MODEL).startsWith("honmani-s-"))
        assertTrue(AnkiPackage.guid(honmani) != AnkiPackage.guid(honmani, SentenceCard.MODEL))
        assertEquals(AnkiPackage.NOTE_TYPE_ID, AnkiCard.MODEL.id)
        assertTrue(SentenceCard.MODEL.id != AnkiCard.MODEL.id)
    }
}

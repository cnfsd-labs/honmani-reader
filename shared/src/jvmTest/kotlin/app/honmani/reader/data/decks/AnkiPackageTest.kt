package app.honmani.reader.data.decks

import androidx.sqlite.execSQL
import app.honmani.reader.platform.openSqliteConnection
import com.github.luben.zstd.ZstdOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Small deck files as Anki writes them, in its old and its new format. */
class AnkiPackageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val created = now / 1000 - 100 * 86_400

    private fun collection(name: String, new: Boolean): ByteArray {
        val file = File(folder.root, name)
        val db = openSqliteConnection(file.path, readOnly = false)
        db.execSQL("CREATE TABLE col (id integer, crt integer, models text, decks text)")
        db.execSQL("CREATE TABLE notes (id integer PRIMARY KEY, mid integer, flds text)")
        db.execSQL("CREATE TABLE cards (id integer PRIMARY KEY, nid integer, did integer, type integer, queue integer, due integer, ivl integer)")
        val models = """{"7":{"name":"Vocab","flds":[{"name":"Meaning","ord":1},{"name":"Word","ord":0}]}}"""
        val decks = """{"1":{"name":"Default"},"2":{"name":"Core::Step 1"},"3":{"name":"Core::Step 2"}}"""
        db.execSQL(if (new) "INSERT INTO col VALUES (1, $created, '', '')" else "INSERT INTO col VALUES (1, $created, '$models', '$decks')")
        if (new) {
            db.execSQL("CREATE TABLE notetypes (id integer PRIMARY KEY, name text)")
            db.execSQL("CREATE TABLE fields (ntid integer, ord integer, name text, PRIMARY KEY (ntid, ord)) without rowid")
            db.execSQL("CREATE TABLE decks (id integer PRIMARY KEY, name text)")
            db.execSQL("INSERT INTO notetypes VALUES (7, 'Vocab')")
            db.execSQL("INSERT INTO fields VALUES (7, 1, 'Meaning'), (7, 0, 'Word')")
            db.execSQL("INSERT INTO decks VALUES (1, 'Default'), (2, 'Core' || char(31) || 'Step 1'), (3, 'Core' || char(31) || 'Step 2')")
        }
        db.execSQL("INSERT INTO notes VALUES (10, 7, '犬' || char(31) || 'dog'), (11, 7, '猫' || char(31) || 'cat'), (12, 7, '鳥' || char(31) || 'bird')")
        // 犬 is new at place 5, 猫 new at place 2; 鳥 was studied, due in three days.
        db.execSQL("INSERT INTO cards VALUES (1, 10, 2, 0, 0, 5, 0), (2, 11, 3, 0, 0, 2, 0), (3, 12, 2, 2, 2, 103, 12)")
        db.close()
        return file.readBytes()
    }

    private fun zstd(bytes: ByteArray) = ByteArrayOutputStream().also { out -> ZstdOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun entry(name: String): ByteArray {
        val text = name.toByteArray()
        val message = byteArrayOf(0x0a, text.size.toByte()) + text + byteArrayOf(0x10, 0x03)
        return byteArrayOf(0x0a, message.size.toByte()) + message
    }

    private fun apkg(vararg entries: Pair<String, ByteArray>) = File(folder.root, "deck.apkg").also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
            }
        }
    }

    private fun check(file: File) {
        val work = File(folder.root, "work")
        AnkiPackage.open(file, work, now).use { deck ->
            assertEquals("Core", deck.name)
            val type = deck.noteTypes.single()
            assertEquals("Vocab" to listOf("Word", "Meaning"), type.name to type.fieldNames)
            assertEquals(listOf("鳥", "猫", "犬"), type.notes.map { it.fields[0] })
            assertEquals(listOf(NoteProgress(12, 3), null, null), type.notes.map { it.progress })
            val sound = File(folder.root, "copied")
            assertTrue(deck.copyMedia("猫.mp3", sound))
            assertEquals("cat", sound.readText())
            assertFalse(deck.copyMedia("鳥.mp3", sound))
        }
        assertEquals(emptyList<String>(), work.list().orEmpty().toList())
    }

    @Test
    fun readsTheOldFormat() = check(
        apkg("collection.anki2" to collection("old", new = false), "media" to """{"0":"犬.mp3","1":"猫.mp3"}""".toByteArray(), "0" to "dog".toByteArray(), "1" to "cat".toByteArray()),
    )

    @Test
    fun readsTheNewFormatAndNotItsPlaceholder() = check(
        apkg(
            "collection.anki2" to "please update".toByteArray(),
            "collection.anki21b" to zstd(collection("new", new = true)),
            "media" to zstd(entry("犬.mp3") + entry("猫.mp3")),
            "0" to zstd("dog".toByteArray()), "1" to zstd("cat".toByteArray()),
        ),
    )

    /** `deck-schedule-*.apkg`: made with Anki itself, a deck with its own FSRS-6 parameters, 84% to remember and one studied card. */
    @Test
    fun theReadersScheduleComesAlong() {
        for (name in listOf("old", "new")) {
            val file = File(folder.root, "$name.apkg").also { it.writeBytes(javaClass.getResourceAsStream("/decks/deck-schedule-$name.apkg")!!.readBytes()) }
            AnkiPackage.open(file, folder.newFolder()).use { deck ->
                assertEquals(name, 84, deck.schedule?.retention)
                val parameters = deck.schedule!!.parameters!!
                assertEquals(21, parameters.size)
                assertEquals(0.3, parameters[0], 0.0001)
                assertEquals(0.25, parameters[20], 0.0001)
            }
        }
    }

    @Test
    fun anotherFileIsRefusedWithItsReason() {
        fun reason(file: File) = assertThrows(AnkiPackageException::class.java) { AnkiPackage.open(file, folder.newFolder()) }.reason
        assertEquals(AnkiPackageException.Reason.NOT_A_DECK, reason(File(folder.root, "text").apply { writeText("hello") }))
        assertEquals(AnkiPackageException.Reason.NOT_A_DECK, reason(apkg("mimetype" to "application/epub+zip".toByteArray())))
        assertEquals(AnkiPackageException.Reason.NOT_A_DECK, reason(apkg("collection.anki2" to "damaged".toByteArray())))
    }

    /** A deck of the reader's choice: `HONMANI_TEST_DECK=<file.apkg>`; not part of the build. */
    @Test
    fun readsARealDeck() {
        val file = System.getenv("HONMANI_TEST_DECK")?.let(::File)
        assumeTrue(file != null)
        AnkiPackage.open(file!!, folder.newFolder()).use { deck ->
            println("schedule: ${deck.schedule?.retention} ${deck.schedule?.parameters?.toList()}")
            val type = deck.noteTypes.first()
            val roles = DeckFields.guess(type.fieldNames, type.notes.map { it.fields })
            println("${deck.name}: ${type.notes.size} notes, ${roles.map { (role, field) -> "$role=${type.fieldNames[field]}" }}")
            val samples = type.notes.mapNotNull { DeckImporter.sample(deck, it, roles) }
            println("${samples.size} words, unmarked ${samples.count { it.sentence.end == 0 }}, no reading ${samples.count { it.reading == null }}, no picture ${samples.count { it.picture == null }}, no sound ${samples.count { it.wordAudio == null }}/${samples.count { it.sentenceAudio == null }}")
            println("no accent ${samples.count { it.pitch == null }}, by downstep ${samples.groupingBy { it.pitch }.eachCount()}, ${samples.filter { it.pitch == null }.take(8).map { it.word }}")
            samples.filter { it.sentence.end == 0 }.take(8).forEach { println(it) }
            samples.drop(200).take(3).forEach { println(it) }
        }
    }
}

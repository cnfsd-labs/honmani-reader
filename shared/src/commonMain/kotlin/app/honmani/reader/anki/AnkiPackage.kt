package app.honmani.reader.anki

import app.honmani.reader.data.time.DayClock
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import app.honmani.reader.data.review.Fsrs
import app.honmani.reader.platform.openSqliteConnection
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Cards as an Anki package (.apkg) for Anki on a computer or AnkiMobile: Honmani's note type
 * ([AnkiCard]), the deck and the audio in one file, opened with File → Import. Written in Anki's
 * collection format of schema 11 (`collection.anki2`), which every Anki since 2.1 imports:
 * - `collection.anki2`: an SQLite database; the note type, the deck and its options are JSON in
 *   the `col` row, and each word is a note with one card;
 * - `media`: JSON from the numbered files in the zip to the names the fields use (`[sound:…]`);
 * - `0`, `1`, …: the audio files.
 *
 * The note type and deck ids are fixed and a note's guid comes from its word, so importing a
 * newer package updates the cards already imported instead of adding them again.
 */
object AnkiPackage {
    /** One note: its fields in the [NoteModel]'s order and the media files (audio and optional picture) they name. */
    class Note(
        val fields: List<String>,
        val media: List<File> = emptyList(),
        val pictureFile: File? = null,
        val tags: Set<String> = setOf(AnkiCard.TAG),
        /** How far the word is in Honmani's reviews; null for a card that starts as new. */
        val progress: CardProgress? = null,
    )

    /**
     * A card's place in the reviews, as Anki keeps it: when it is [due], what FSRS knows of it and its [reviews], oldest
     * first. A card never reviewed has a [stability] of 0 and no [lastReview].
     */
    class CardProgress(
        val due: LocalDate,
        val stability: Double,
        val difficulty: Double,
        val reps: Int,
        val lapses: Int,
        val suspended: Boolean,
        val lastReview: Instant?,
        val reviews: List<Review>,
        /** The share of words the reader wants to remember. */
        val retention: Double = Fsrs.DESIRED_RETENTION,
    )

    /** An answer given [at] a time: 1 (Again) to 4 (Easy), Anki's buttons. */
    class Review(val at: Instant, val grade: Int)

    /** Fixed, so every package from Honmani uses the same note type in Anki (the "Honmani" one; see [NoteModel.id]). */
    const val NOTE_TYPE_ID = 1_726_000_000_001L

    /**
     * Writes [notes], made for [model], for [deck] to [out]; [workDir] holds the database while it
     * is written.
     */
    fun write(
        notes: List<Note>,
        deck: String,
        workDir: File,
        out: OutputStream,
        now: Long = System.currentTimeMillis(),
        model: NoteModel = AnkiCard.MODEL,
        zone: ZoneId = ZoneId.systemDefault(),
    ) {
        workDir.mkdirs()
        val database = File(workDir, "collection.anki2")
        database.delete()
        File(workDir, "collection.anki2-journal").delete()
        File(workDir, "collection.anki2-wal").delete()
        File(workDir, "collection.anki2-shm").delete()
        try {
            writeCollection(database, notes, deck, now, model, zone)
            ZipOutputStream(out).apply {
                putNextEntry(ZipEntry("collection.anki2"))
                database.inputStream().use { it.copyTo(this) }
                closeEntry()
                val media = notes.flatMap { it.media + listOfNotNull(it.pictureFile) }.distinctBy { it.name }
                putNextEntry(ZipEntry("media"))
                write(
                    buildJsonObject { media.forEachIndexed { i, file -> put(i.toString(), file.name) } }
                        .toString().toByteArray(Charsets.UTF_8),
                )
                closeEntry()
                media.forEachIndexed { i, file ->
                    putNextEntry(ZipEntry(i.toString()))
                    file.inputStream().use { it.copyTo(this) }
                    closeEntry()
                }
                finish()
            }
        } finally {
            database.delete()
            File(workDir, "collection.anki2-journal").delete()
            File(workDir, "collection.anki2-wal").delete()
            File(workDir, "collection.anki2-shm").delete()
        }
    }

    /**
     * The deck's id: from its name, so a package for the same deck finds it again. Anki's own
     * "Default" deck (names compare without case) is always id 1, or the import makes a second one.
     */
    fun deckId(deck: String): Long =
        if (deck.equals(DEFAULT_DECK, ignoreCase = true)) 1L
        else 1_000_000_000L + (positiveHash("deck\u0000$deck") % 1_000_000_000_000L)

    /**
     * A note's guid in Anki: from the word, so it stays the same between packages. Each note type
     * has its own prefix, so a word in both is two notes.
     */
    fun guid(fields: List<String>, model: NoteModel = AnkiCard.MODEL): String =
        model.guidPrefix + hex(sha1(fields[0] + "\u0000" + fields[1])).take(16)

    private fun writeCollection(file: File, notes: List<Note>, deck: String, now: Long, model: NoteModel, zone: ZoneId) {
        val firstDay = firstDay(notes, now, zone)
        openSqliteConnection(file.path, readOnly = false).use { db ->
            db.execSQL("BEGIN TRANSACTION")
            try {
                for (statement in SCHEMA) db.execSQL(statement)
                val deckId = deckId(deck)
                val seconds = now / 1000
                db.prepare("INSERT INTO col VALUES (1, ?, ?, ?, 11, 0, 0, 0, ?, ?, ?, ?, '{}')").use { stmt ->
                    stmt.bindLong(1, firstDay.atTime(DAY_START_HOUR, 0).atZone(zone).toEpochSecond())
                    stmt.bindLong(2, now)
                    stmt.bindLong(3, now)
                    stmt.bindText(4, configuration(deckId, notes.size, model).toString())
                    stmt.bindText(5, buildJsonObject { put(model.id.toString(), noteType(deckId, seconds, model)) }.toString())
                    stmt.bindText(6, decks(deckId, deck, seconds).toString())
                    stmt.bindText(7, DECK_OPTIONS)
                    stmt.step()
                }
                db.prepare("INSERT INTO notes VALUES (?, ?, ?, ?, -1, ?, ?, ?, ?, 0, '')").use { noteStmt ->
                    db.prepare("INSERT INTO cards VALUES (?, ?, ?, 0, ?, -1, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 0, ?)").use { cardStmt ->
                        notes.forEachIndexed { i, note ->
                            // Ids are creation times in milliseconds in Anki; one apart keeps them unique.
                            val id = now + i
                            noteStmt.reset()
                            noteStmt.clearBindings()
                            noteStmt.bindLong(1, id)
                            noteStmt.bindText(2, guid(note.fields, model))
                            noteStmt.bindLong(3, model.id)
                            noteStmt.bindLong(4, seconds)
                            noteStmt.bindText(5, note.tags.joinToString(" ", " ", " "))
                            noteStmt.bindText(6, note.fields.joinToString(FIELD_SEPARATOR))
                            // Anki's sort field: the same plain text the checksum is taken from.
                            noteStmt.bindText(7, AnkiCard.plainText(note.fields[0]))
                            noteStmt.bindLong(8, AnkiCard.checksum(note.fields[0]))
                            noteStmt.step()

                            cardStmt.reset()
                            cardStmt.clearBindings()
                            cardStmt.bindLong(1, id)
                            cardStmt.bindLong(2, id)
                            cardStmt.bindLong(3, deckId)
                            cardStmt.bindLong(4, seconds)
                            val progress = note.progress
                            if (progress?.lastReview == null) {
                                // A new card (type and queue 0), due in the order of the list.
                                cardStmt.bindLong(5, 0)
                                cardStmt.bindLong(6, if (progress?.suspended == true) QUEUE_SUSPENDED else 0)
                                cardStmt.bindLong(7, (i + 1).toLong())
                                for (column in 8..11) cardStmt.bindLong(column, 0)
                                cardStmt.bindText(12, "")
                            } else {
                                // In review (type and queue 2): `due` counts days from the collection's first.
                                cardStmt.bindLong(5, 2)
                                cardStmt.bindLong(6, if (progress.suspended) QUEUE_SUSPENDED else 2)
                                cardStmt.bindLong(7, ChronoUnit.DAYS.between(firstDay, progress.due))
                                cardStmt.bindLong(8, interval(progress, zone))
                                cardStmt.bindLong(9, START_EASE)
                                cardStmt.bindLong(10, progress.reps.toLong())
                                cardStmt.bindLong(11, progress.lapses.toLong())
                                cardStmt.bindText(12, memory(progress, progress.lastReview))
                            }
                            cardStmt.step()
                        }
                    }
                }
                writeReviews(db, notes, now, zone)
                db.execSQL("COMMIT")
            } catch (t: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }
                throw t
            }
        }
    }

    /** Day 0 of the collection: today, or the day of the most overdue card, as Anki counts from it. */
    private fun firstDay(notes: List<Note>, now: Long, zone: ZoneId): LocalDate =
        (notes.mapNotNull { note -> note.progress?.due } + day(Instant.ofEpochMilli(now), zone)).min()

    /** The day in Anki, which lasts until four in the morning. */
    private fun day(time: Instant, zone: ZoneId): LocalDate = DayClock.date(time.toEpochMilli(), zone, DAY_START_HOUR)

    /** Days from the last review to the next: Anki takes the last review's day from it. */
    private fun interval(progress: CardProgress, zone: ZoneId): Long =
        progress.lastReview?.let { ChronoUnit.DAYS.between(day(it, zone), progress.due) }?.coerceAtLeast(1) ?: 1

    /** What Anki's FSRS keeps with a card (`CardData` in `rslib/src/storage/card/data.rs`); without FSRS switched on it is ignored. */
    private fun memory(progress: CardProgress, lastReview: Instant) = buildJsonObject {
        put("s", Math.round(progress.stability * 10_000) / 10_000.0)
        put("d", Math.round(progress.difficulty.coerceIn(1.0, 10.0) * 1000) / 1000.0)
        put("dr", progress.retention)
        put("lrt", lastReview.epochSecond)
    }.toString()

    /** The answers, for Anki's statistics and its FSRS. A review's id is its time in milliseconds, so two at once move one apart. */
    private fun writeReviews(db: SQLiteConnection, notes: List<Note>, now: Long, zone: ZoneId) {
        val taken = HashSet<Long>()
        db.prepare("INSERT INTO revlog VALUES (?, ?, -1, ?, ?, ?, ?, 0, ?)").use { stmt ->
            notes.forEachIndexed { i, note ->
                val progress = note.progress ?: return@forEachIndexed
                var last = 0L
                progress.reviews.forEachIndexed { n, review ->
                    var id = review.at.toEpochMilli()
                    while (!taken.add(id)) id++
                    val next = progress.reviews.getOrNull(n + 1)
                    // Days until it was asked again; within a day Anki counts seconds, as a negative number.
                    val days = ChronoUnit.DAYS.between(day(review.at, zone), if (next != null) day(next.at, zone) else progress.due)
                    val interval = if (days >= 1) days else if (next != null) -ChronoUnit.SECONDS.between(review.at, next.at).coerceAtLeast(1) else 1
                    stmt.reset()
                    stmt.clearBindings()
                    stmt.bindLong(1, id)
                    stmt.bindLong(2, now + i)
                    stmt.bindLong(3, review.grade.toLong())
                    stmt.bindLong(4, interval)
                    stmt.bindLong(5, last)
                    stmt.bindLong(6, START_EASE)
                    // Learning, a review, or learning again within the day.
                    stmt.bindLong(7, if (n == 0) 0 else if (last < 0) 2 else 1)
                    stmt.step()
                    last = interval
                }
            }
        }
    }

    private fun configuration(deckId: Long, notes: Int, model: NoteModel) = buildJsonObject {
        put("nextPos", notes + 1)
        // Without it Anki takes the reviews for those of its old scheduler and turns every first "Good" into "Easy".
        put("schedVer", 2)
        put("estTimes", true)
        putJsonArray("activeDecks") { add(deckId) }
        put("sortType", "noteFld")
        put("timeLim", 0)
        put("sortBackwards", false)
        put("addToCur", true)
        put("curDeck", deckId)
        put("newSpread", 0)
        put("dueCounts", true)
        put("curModel", model.id)
        put("collapseTime", 1200)
    }

    private fun noteType(deckId: Long, seconds: Long, model: NoteModel) = buildJsonObject {
        put("id", model.id)
        put("name", model.name)
        put("type", 0)
        put("mod", seconds)
        put("usn", -1)
        put("sortf", 0)
        put("did", deckId)
        putJsonArray("tmpls") {
            add(
                buildJsonObject {
                    put("name", model.cardName)
                    put("ord", 0)
                    put("qfmt", model.front)
                    put("afmt", model.back)
                    put("bqfmt", "")
                    put("bafmt", "")
                    put("did", null as String?)
                },
            )
        }
        putJsonArray("flds") {
            model.fields.forEachIndexed { i, name ->
                add(
                    buildJsonObject {
                        put("name", name)
                        put("ord", i)
                        put("sticky", false)
                        put("rtl", false)
                        put("font", "Arial")
                        put("size", 20)
                        putJsonArray("media") {}
                    },
                )
            }
        }
        put("css", model.css)
        put("latexPre", LATEX_PRE)
        put("latexPost", "\\end{document}")
        put("latexsvg", false)
        // The card needs one of the fields its front shows.
        putJsonArray("req") {
            add(buildJsonArray { add(0); add("any"); addJsonArray { model.required.forEach { add(it) } } })
        }
        putJsonArray("tags") {}
        putJsonArray("vers") {}
    }

    private fun decks(deckId: Long, deck: String, seconds: Long) = buildJsonObject {
        put("1", deck(1, if (deckId == 1L) deck else DEFAULT_DECK, seconds))
        if (deckId != 1L) put(deckId.toString(), deck(deckId, deck, seconds))
    }

    private fun deck(id: Long, name: String, seconds: Long): JsonObject = buildJsonObject {
        put("id", id)
        put("name", name)
        put("mod", seconds)
        put("usn", -1)
        for (counter in listOf("lrnToday", "revToday", "newToday", "timeToday")) {
            putJsonArray(counter) { add(0); add(0) }
        }
        put("collapsed", false)
        put("browserCollapsed", false)
        put("desc", "")
        put("dyn", 0)
        put("conf", 1)
        put("extendNew", 0)
        put("extendRev", 0)
    }

    private fun positiveHash(text: String): Long =
        sha1(text).take(8).fold(0L) { value, byte -> (value shl 8) or (byte.toLong() and 0xFF) } and Long.MAX_VALUE

    private fun sha1(text: String) = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private const val DAY_START_HOUR = 4
    private const val QUEUE_SUSPENDED = -1L

    /** 250 %, Anki's ease for a card without a history of its own; FSRS doesn't use it. */
    private const val START_EASE = 2500L

    /** Anki separates a note's fields with the unit separator. */
    private const val FIELD_SEPARATOR = "\u001f"
    private const val DEFAULT_DECK = "Default"

    private const val LATEX_PRE = "\\documentclass[12pt]{article}\n\\special{papersize=3in,5in}\n" +
        "\\usepackage[utf8]{inputenc}\n\\usepackage{amssymb,amsmath}\n\\pagestyle{empty}\n" +
        "\\setlength{\\parindent}{0in}\n\\begin{document}\n"

    /** Anki's default deck options, which the deck uses. */
    private val DECK_OPTIONS = buildJsonObject {
        putJsonObject("1") {
            put("id", 1)
            put("name", "Default")
            put("mod", 0)
            put("usn", 0)
            put("maxTaken", 60)
            put("autoplay", true)
            put("timer", 0)
            put("replayq", true)
            put("dyn", false)
            putJsonObject("new") {
                put("bury", false)
                putJsonArray("delays") { add(1.0); add(10.0) }
                put("initialFactor", 2500)
                putJsonArray("ints") { add(1); add(4); add(0) }
                put("order", 1)
                put("perDay", 20)
            }
            putJsonObject("lapse") {
                putJsonArray("delays") { add(10.0) }
                put("leechAction", 1)
                put("leechFails", 8)
                put("minInt", 1)
                put("mult", 0.0)
            }
            putJsonObject("rev") {
                put("bury", false)
                put("ease4", 1.3)
                put("ivlFct", 1.0)
                put("maxIvl", 36500)
                put("perDay", 200)
                put("hardFactor", 1.2)
            }
        }
    }.toString()

    /** Anki's tables of schema 11, without the ones a package doesn't fill. */
    private val SCHEMA = listOf(
        """CREATE TABLE col (id integer PRIMARY KEY, crt integer NOT NULL, mod integer NOT NULL,
            scm integer NOT NULL, ver integer NOT NULL, dty integer NOT NULL, usn integer NOT NULL,
            ls integer NOT NULL, conf text NOT NULL, models text NOT NULL, decks text NOT NULL,
            dconf text NOT NULL, tags text NOT NULL)""",
        """CREATE TABLE notes (id integer PRIMARY KEY, guid text NOT NULL, mid integer NOT NULL,
            mod integer NOT NULL, usn integer NOT NULL, tags text NOT NULL, flds text NOT NULL,
            sfld integer NOT NULL, csum integer NOT NULL, flags integer NOT NULL, data text NOT NULL)""",
        """CREATE TABLE cards (id integer PRIMARY KEY, nid integer NOT NULL, did integer NOT NULL,
            ord integer NOT NULL, mod integer NOT NULL, usn integer NOT NULL, type integer NOT NULL,
            queue integer NOT NULL, due integer NOT NULL, ivl integer NOT NULL, factor integer NOT NULL,
            reps integer NOT NULL, lapses integer NOT NULL, left integer NOT NULL, odue integer NOT NULL,
            odid integer NOT NULL, flags integer NOT NULL, data text NOT NULL)""",
        """CREATE TABLE revlog (id integer PRIMARY KEY, cid integer NOT NULL, usn integer NOT NULL,
            ease integer NOT NULL, ivl integer NOT NULL, lastIvl integer NOT NULL, factor integer NOT NULL,
            time integer NOT NULL, type integer NOT NULL)""",
        "CREATE TABLE graves (usn integer NOT NULL, oid integer NOT NULL, type integer NOT NULL)",
        "CREATE INDEX ix_notes_usn ON notes (usn)",
        "CREATE INDEX ix_cards_usn ON cards (usn)",
        "CREATE INDEX ix_revlog_usn ON revlog (usn)",
        "CREATE INDEX ix_cards_nid ON cards (nid)",
        "CREATE INDEX ix_cards_sched ON cards (did, queue, due)",
        "CREATE INDEX ix_revlog_cid ON revlog (cid)",
        "CREATE INDEX ix_notes_csum ON notes (csum)",
    )
}

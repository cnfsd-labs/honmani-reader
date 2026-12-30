package app.honmani.reader.anki

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Process
import androidx.core.content.FileProvider
import app.honmani.reader.data.review.Grade
import app.honmani.reader.diagnostics.logWarning
import java.io.File

/**
 * Talks to AnkiDroid through its content provider (AnkiDroid's documented "FlashCardsContract").
 * Honmani uses the provider directly rather than AnkiDroid's client library: only the URIs and
 * column names below are needed. Every call needs AnkiDroid installed and [PERMISSION] granted,
 * and runs off the main thread (they are database calls in another app).
 */
class AnkiDroid(context: Context) : AnkiApi, AnkiReviews {
    private val context = context.applicationContext
    private val resolver: ContentResolver = this.context.contentResolver

    /** The installed AnkiDroid's package, or null if there is none. */
    override fun packageName(): String? =
        context.packageManager.resolveContentProvider(AUTHORITY, 0)?.packageName

    override fun hasPermission(): Boolean =
        context.checkPermission(PERMISSION, Process.myPid(), Process.myUid()) == PackageManager.PERMISSION_GRANTED

    /** Whether the note type [id] still exists (it can be deleted in Anki). */
    override fun noteTypeExists(id: Long): Boolean =
        resolver.query(Uri.withAppendedPath(MODELS, id.toString()), arrayOf(ID), null, null, null)
            ?.use { it.moveToFirst() } == true

    override fun noteTypes(): List<AnkiNoteTypeInfo> =
        resolver.query(MODELS, null, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.long(ID) ?: continue
                    val name = cursor.string(MODEL_NAME) ?: continue
                    add(AnkiNoteTypeInfo(id, name, cursor.string(MODEL_FIELD_NAMES)?.split(SEPARATOR).orEmpty()))
                }
            }
        }.orEmpty()

    /** The id of the note type called [name] with exactly [fields], if there is one. */
    override fun findNoteType(name: String, fields: List<String>): Long? =
        resolver.query(MODELS, null, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                // Anki makes a second note type of the same name unique ("Honmani-a1b2c"), as happens
                // when the fields change: the fields decide.
                val modelName = cursor.string(MODEL_NAME).orEmpty()
                val sameName = modelName == name || modelName.startsWith("$name-")
                if (sameName && cursor.string(MODEL_FIELD_NAMES)?.split(SEPARATOR) == fields) {
                    return cursor.long(ID)
                }
            }
            null
        }

    /** Creates a note type with one card type; returns its id, or null if AnkiDroid refused. */
    override fun addNoteType(
        name: String,
        fields: List<String>,
        cardName: String,
        front: String,
        back: String,
        css: String,
    ): Long? {
        val values = ContentValues().apply {
            put(MODEL_NAME, name)
            put(MODEL_FIELD_NAMES, fields.joinToString(SEPARATOR))
            put(MODEL_NUM_CARDS, 1)
            put(MODEL_CSS, css)
            put(MODEL_SORT_FIELD, 0)
        }
        val uri = resolver.insert(MODELS, values) ?: return null
        val id = uri.lastPathSegment?.toLongOrNull() ?: return null
        setCard(id, cardName, front, back)
        return id
    }

    override fun addField(noteType: Long, name: String): Boolean {
        val uri = Uri.withAppendedPath(Uri.withAppendedPath(MODELS, noteType.toString()), "fields")
        return resolver.insert(uri, ContentValues().apply { put(FIELD_NAME, name) }) != null
    }

    override fun cardFront(noteType: Long): String? =
        resolver.query(firstCard(noteType), null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.string(TEMPLATE_FRONT) else null
        }

    override fun setCard(noteType: Long, cardName: String, front: String, back: String): Boolean {
        val template = ContentValues().apply {
            put(TEMPLATE_NAME, cardName)
            put(TEMPLATE_FRONT, front)
            put(TEMPLATE_BACK, back)
        }
        return resolver.update(firstCard(noteType), template, null, null) > 0
    }

    private fun firstCard(noteType: Long): Uri =
        Uri.withAppendedPath(Uri.withAppendedPath(Uri.withAppendedPath(MODELS, noteType.toString()), "templates"), "0")

    /** The id of the deck called [name], created if needed; null if AnkiDroid refused. */
    override fun deck(name: String): Long? {
        resolver.query(DECKS, null, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.string(DECK_NAME) == name) return cursor.long(DECK_ID)
            }
        }
        val uri = resolver.insert(DECKS, ContentValues().apply { put(DECK_NAME, name) }) ?: return null
        return uri.lastPathSegment?.toLongOrNull()
    }

    override fun deckNames(): List<String> =
        resolver.query(DECKS, null, null, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) cursor.string(DECK_NAME)?.let(::add)
            }
        }.orEmpty()

    /** A note of [noteType] whose first two fields are [first] and [second], if one exists. */
    override fun findNote(noteType: Long, first: String, second: String): Long? {
        val selection = "$NOTE_TYPE=$noteType and $CHECKSUM=${AnkiCard.checksum(first)}"
        return resolver.query(NOTES_V2, arrayOf(ID, FIELDS), selection, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val fields = cursor.string(FIELDS)?.split(SEPARATOR).orEmpty()
                if (fields.getOrNull(0) == first && fields.getOrNull(1) == second) return cursor.long(ID)
            }
            null
        }
    }

    /**
     * Anki keeps a checksum of the first field only, so a word in the first field is found by it;
     * any other field by Anki's own search (`mid:… "Field:text"`), or, if AnkiDroid doesn't take
     * that, by reading the notes of the type.
     */
    override fun findNotes(noteType: Long, index: Int, value: String): List<AnkiNote> {
        if (index == 0) {
            val selection = "$NOTE_TYPE=$noteType and $CHECKSUM=${AnkiCard.checksum(value)}"
            return readNotes(NOTES_V2, selection).orEmpty().filter { it.fields.getOrNull(0) == value }
        }
        val name = fieldNames(noteType).getOrNull(index) ?: return emptyList()
        val found = try {
            readNotes(NOTES, "mid:$noteType \"${searchText(name).replace(":", "\\:")}:${searchText(value)}\"")
        } catch (e: RuntimeException) {
            // Another app's provider; reading the notes below still gives the right answer.
            null
        }
        return (found ?: notes(noteType).orEmpty()).filter { it.fields.getOrNull(index) == value }
    }

    /** [text] inside quotes in Anki's search syntax. */
    override fun deleteNote(note: Long): Boolean = resolver.delete(Uri.withAppendedPath(NOTES, note.toString()), null, null) > 0

    private fun searchText(text: String) =
        text.replace("\\", "\\\\").replace("\"", "\\\"").replace("*", "\\*").replace("_", "\\_")

    /** Adds a note and moves its cards to [deck]; returns the note id, or null if refused. */
    override fun addNote(noteType: Long, deck: Long, fields: List<String>, tags: Set<String>): Long? {
        val values = ContentValues().apply {
            put(NOTE_TYPE, noteType)
            put(FIELDS, fields.joinToString(SEPARATOR))
            put(TAGS, tags.joinToString(" "))
        }
        val note = resolver.insert(NOTES, values) ?: return null
        val cards = Uri.withAppendedPath(note, "cards")
        try {
            resolver.query(cards, null, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val ord = cursor.string(CARD_ORD) ?: continue
                    val deckValues = ContentValues().apply { put(DECK_ID, deck) }
                    resolver.update(Uri.withAppendedPath(cards, ord), deckValues, null, null)
                }
            }
        } catch (e: RuntimeException) {
            // The note exists now: report it as added (cards in another deck), or later taps
            // would say "already in Anki" for a card reported as failed.
            logWarning("Honmani.anki", "Could not move the new cards to their deck", e)
        }
        return note.lastPathSegment?.toLongOrNull()
    }

    /**
     * Copies a media file into AnkiDroid's collection. [file] must be in the cache directory
     * the file provider shares (`res/xml/file_paths.xml`); AnkiDroid is granted to read it.
     * Returns the `[sound:…]` reference for a field, or null.
     */
    override fun addSound(file: File, preferredName: String): String? {
        val stored = addMedia(file, preferredName) ?: return null
        return "[sound:$stored]"
    }

    override fun addImage(file: File, preferredName: String): String? {
        val imagesDir = File(context.cacheDir, "anki-images").apply { mkdirs() }
        val audioDir = File(context.cacheDir, "anki-audio")
        val canonicalFile = runCatching { file.canonicalFile }.getOrDefault(file)
        val alreadyShareable = runCatching {
            val parent = canonicalFile.parentFile
            parent == imagesDir.canonicalFile || parent == audioDir.canonicalFile
        }.getOrDefault(false)
        if (alreadyShareable) {
            val stored = addMedia(file, preferredName) ?: return null
            return "<img src=\"$stored\">"
        }
        val ext = file.extension.takeIf { it.isNotBlank() } ?: "jpg"
        val staged = File.createTempFile("anki_img_", ".$ext", imagesDir)
        return try {
            file.copyTo(staged, overwrite = true)
            val stored = addMedia(staged, preferredName) ?: return null
            "<img src=\"$stored\">"
        } catch (e: Exception) {
            logWarning("Honmani.anki", "Could not stage image for AnkiDroid", e)
            null
        } finally {
            staged.delete()
        }
    }

    private fun addMedia(file: File, preferredName: String): String? {
        val ankiPackage = packageName() ?: return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}$FILE_PROVIDER_SUFFIX", file)
        context.grantUriPermission(ankiPackage, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val values = ContentValues().apply {
            put(MEDIA_FILE_URI, uri.toString())
            put(MEDIA_PREFERRED_NAME, preferredName)
        }
        return resolver.insert(MEDIA, values)?.path?.trimStart('/')
    }

    override fun existingNotes(ids: Collection<Long>): Set<Long>? {
        val found = mutableSetOf<Long>()
        for (chunk in ids.distinct().chunked(NOTE_CHUNK)) {
            // Anki's own search syntax ("nid:1,2,3"), which the notes URI takes as its selection.
            val notes = readNotes(NOTES, "nid:" + chunk.joinToString(","))
                // Without hits there is no cursor, and none without AnkiDroid either: the cards are gone only if it answers.
                ?: if (deckNames().isEmpty()) return null else emptyList()
            notes.forEach { found += it.id }
        }
        return found
    }

    override fun notes(noteType: Long): List<AnkiNote>? = readNotes(NOTES_V2, "$NOTE_TYPE=$noteType")

    override fun deckNotes(deck: String): List<AnkiNote>? = readNotes(NOTES, inDeck(deck)) ?: emptyList<AnkiNote>().takeIf { deckNames().isNotEmpty() }

    // AnkiDroid answers a search without hits with no cursor at all; a search it can't do throws.
    override fun deckNoteIds(deck: String, search: String): Set<Long>? =
        resolver.query(NOTES, arrayOf(ID), "${inDeck(deck)} $search", null, null)?.use { cursor ->
            buildSet { while (cursor.moveToNext()) cursor.long(ID)?.let(::add) }
        }.orEmpty()

    // Without hits there is no cursor, as above, and none if AnkiDroid can't answer: that must not count as "nothing found".
    override fun search(search: String): List<AnkiNote> =
        readNotes(NOTES, search) ?: if (deckNames().isEmpty()) throw IllegalStateException("AnkiDroid did not answer") else emptyList()

    override fun answer(note: Long, grade: Grade): Boolean = resolver.update(
        SCHEDULE,
        ContentValues().apply {
            put(REVIEW_NOTE, note)
            put(CARD_ORD, 0)
            put(REVIEW_EASE, grade.value)
            put(REVIEW_TIME, ANSWER_MS)
        },
        null,
        null,
    ) > 0

    private fun inDeck(deck: String): String {
        val quoted = deck.replace("\\", "\\\\").replace("\"", "\\\"").replace("*", "\\*").replace("_", "\\_")
        return "deck:\"$quoted\""
    }

    private fun readNotes(uri: Uri, selection: String): List<AnkiNote>? =
        resolver.query(uri, null, selection, null, null)?.use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.long(ID) ?: continue
                    val fields = cursor.string(FIELDS)?.split(SEPARATOR).orEmpty()
                    add(AnkiNote(id, cursor.long(NOTE_TYPE) ?: 0L, fields))
                }
            }
        }

    override fun fieldNames(noteType: Long): List<String> =
        resolver.query(Uri.withAppendedPath(MODELS, noteType.toString()), null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.string(MODEL_FIELD_NAMES)?.split(SEPARATOR) else null
        }.orEmpty()

    private fun Cursor.string(column: String): String? =
        getColumnIndex(column).takeIf { it >= 0 }?.let { getString(it) }

    private fun Cursor.long(column: String): Long? =
        getColumnIndex(column).takeIf { it >= 0 }?.let { getLong(it) }

    companion object {
        const val AUTHORITY = "com.ichi2.anki.flashcards"
        const val PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
        /** The app's file provider, `${applicationId}.files` in the manifest. */
        const val FILE_PROVIDER_SUFFIX = ".files"
        const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.ichi2.anki"

        private val ROOT: Uri = Uri.parse("content://$AUTHORITY")
        private val NOTES: Uri = Uri.withAppendedPath(ROOT, "notes")
        private val NOTES_V2: Uri = Uri.withAppendedPath(ROOT, "notes_v2")
        private val MODELS: Uri = Uri.withAppendedPath(ROOT, "models")
        private val DECKS: Uri = Uri.withAppendedPath(ROOT, "decks")
        private val MEDIA: Uri = Uri.withAppendedPath(ROOT, "media")

        private val SCHEDULE: Uri = Uri.withAppendedPath(ROOT, "schedule/")

        /** Honmani doesn't time answers, and Anki's statistics need a time. */
        private const val ANSWER_MS = 5_000L
        private const val REVIEW_NOTE = "note_id"
        private const val REVIEW_EASE = "answer_ease"
        private const val REVIEW_TIME = "time_taken"
        private const val NOTE_CHUNK = 100
        private const val SEPARATOR = "\u001f"
        private const val ID = "_id"
        private const val NOTE_TYPE = "mid"
        private const val FIELDS = "flds"
        private const val TAGS = "tags"
        private const val CHECKSUM = "csum"
        private const val MODEL_NAME = "name"
        private const val MODEL_FIELD_NAMES = "field_names"
        private const val FIELD_NAME = "field_name"
        private const val MODEL_NUM_CARDS = "num_cards"
        private const val MODEL_CSS = "css"
        private const val MODEL_SORT_FIELD = "sort_field_index"
        private const val TEMPLATE_NAME = "card_template_name"
        private const val TEMPLATE_FRONT = "question_format"
        private const val TEMPLATE_BACK = "answer_format"
        private const val CARD_ORD = "ord"
        private const val DECK_ID = "deck_id"
        private const val DECK_NAME = "deck_name"
        private const val MEDIA_FILE_URI = "file_uri"
        private const val MEDIA_PREFERRED_NAME = "preferred_name"
    }
}

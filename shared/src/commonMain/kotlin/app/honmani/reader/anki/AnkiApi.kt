package app.honmani.reader.anki

import java.io.File

/** A note as Anki stores it: its [fields] are in the note type's order, as raw HTML or text. */
data class AnkiNote(val id: Long, val noteType: Long, val fields: List<String>)

/** What Honmani needs from Anki (AnkiDroid on Android or AnkiConnect on desktop). */
interface AnkiApi {
    fun packageName(): String?

    fun hasPermission(): Boolean

    fun noteTypeExists(id: Long): Boolean

    /** Every note type in Anki, to choose one for the cards. */
    fun noteTypes(): List<AnkiNoteTypeInfo>

    fun findNoteType(name: String, fields: List<String>): Long?

    fun addNoteType(
        name: String,
        fields: List<String>,
        cardName: String,
        front: String,
        back: String,
        css: String,
    ): Long?

    /**
     * Adds a field at the end of [noteType]; its notes get it empty. False if Anki refused.
     * Anki counts this as a schema change: the next AnkiWeb sync has to go one way.
     */
    fun addField(noteType: Long, name: String): Boolean

    /** The front template of the note type's first card type, if it can be read. */
    fun cardFront(noteType: Long): String?

    /** Sets the note type's first card type. */
    fun setCard(noteType: Long, cardName: String, front: String, back: String): Boolean

    fun deck(name: String): Long?

    /** The names of Anki's decks, for choosing one. */
    fun deckNames(): List<String>

    fun findNote(noteType: Long, first: String, second: String): Long?

    /** The notes of [noteType] whose field number [index] is exactly [value] (raw HTML). */
    fun findNotes(noteType: Long, index: Int, value: String): List<AnkiNote>

    fun addNote(noteType: Long, deck: Long, fields: List<String>, tags: Set<String>): Long?

    /** Takes the note back out with its cards; false if Anki refused. */
    fun deleteNote(note: Long): Boolean = false

    fun addSound(file: File, preferredName: String): String?

    /** Copies an image file into Anki's media collection and returns `<img src="…">`, or null. */
    fun addImage(file: File, preferredName: String): String?

    /** The ids among [ids] that are still notes in Anki; null if it gave no answer. */
    fun existingNotes(ids: Collection<Long>): Set<Long>?

    /** Every note of [noteType]; null if Anki gave no answer. */
    fun notes(noteType: Long): List<AnkiNote>?

    /** The notes in the deck called [deck] (and its subdecks); null if Anki gave no answer. */
    fun deckNotes(deck: String): List<AnkiNote>?

    /**
     * The ids of the notes in [deck] (and its subdecks) that have a card matching [search], in the
     * words of Anki's own search (`prop:ivl>=21`, `is:learn`); null if Anki gave no answer.
     */
    fun deckNoteIds(deck: String, search: String): Set<Long>?

    /** The field names of [noteType], in order. */
    fun fieldNames(noteType: Long): List<String>
}

/** Honmani's note type for [model], also one made before some or all of its [NoteModel.addedFields]. */
fun AnkiApi.findNoteType(model: NoteModel): Long? =
    (0..model.addedFields.size).firstNotNullOfOrNull { drop ->
        findNoteType(model.name, model.fields.dropLast(drop))
    }

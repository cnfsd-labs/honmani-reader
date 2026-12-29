package app.honmani.reader.data.decks

import androidx.sqlite.SQLiteConnection
import app.honmani.reader.data.review.Fsrs
import app.honmani.reader.data.review.FsrsParameters
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.platform.openSqliteConnection
import app.honmani.reader.platform.zstdStream
import java.io.Closeable
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile
import kotlin.math.roundToInt
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Why a file is no deck Honmani can use. */
class AnkiPackageException(val reason: Reason, message: String, cause: Throwable? = null) : IOException(message, cause) {
    enum class Reason {
        /** Not an Anki deck file, or a damaged one. */
        NOT_A_DECK,

        /** It unpacks to more than a phone should take. */
        TOO_LARGE,
    }
}

/** How well a note's best card is remembered: [interval] days, due in [dueInDays] days. */
data class NoteProgress(val interval: Int, val dueInDays: Int)

/** One note: its [fields] as Anki's HTML, and [progress] if the deck was shared with the reviews and the note has been studied. */
class PackageNote(val id: Long, val fields: List<String>, val progress: NoteProgress? = null)

/** How Anki schedules the deck: the reader's fitted FSRS [parameters] and the share to remember; null where it is Anki's standard. */
class DeckSchedule(val parameters: DoubleArray?, val retention: Int?)

/** The notes of one note type, in the order the deck teaches them. */
class PackageNoteType(val id: Long, val name: String, val fieldNames: List<String>, val notes: List<PackageNote>)

/**
 * An Anki deck file (.apkg), read without Anki: a ZIP with the collection as an SQLite file and the media under
 * numbers. Three generations are read: `collection.anki2` and `.anki21` (note types as JSON) and `.anki21b`
 * (Zstandard, note types in tables). The format: https://github.com/ankitects/anki, `rslib/src/import_export/package`.
 */
class AnkiPackage private constructor(
    /** The deck's name as Anki shows it, without its parts ("Core 2k", not "Core 2k::Step 1"); empty if there is none. */
    val name: String,
    /** Those with notes, the largest first. */
    val noteTypes: List<PackageNoteType>,
    /** The schedule of a deck shared with its options; null if there is none or it is the standard. */
    val schedule: DeckSchedule?,
    private val zip: ZipFile,
    /** The name of a media file to its entry in the ZIP. */
    private val media: Map<String, String>,
    private val packed: Boolean,
) : Closeable {
    fun hasMedia(name: String): Boolean = name in media

    /** Copies the media file [name] to [target]; false if the deck lacks it or it is larger than [MAX_MEDIA_BYTES]. */
    fun copyMedia(name: String, target: File): Boolean {
        val entry = media[name]?.let(zip::getEntry) ?: return false
        return try {
            zip.getInputStream(entry).use { raw -> (if (packed) zstdStream(raw) else raw).limited(MAX_MEDIA_BYTES).use { input -> target.outputStream().use(input::copyTo) } }
            true
        } catch (e: AnkiPackageException) {
            target.delete()
            false
        }
    }

    override fun close() = zip.close()

    companion object {
        const val MAX_MEDIA_BYTES = 30L * 1024 * 1024
        private const val MAX_COLLECTION_BYTES = 600L * 1024 * 1024
        private const val MAX_MEDIA_LIST_BYTES = 60L * 1024 * 1024
        private const val DAY_SECONDS = 86_400L

        /** Newest first. */
        private val PARAMETER_FIELDS = listOf(6, 5, 3)

        /** Newest first; a newer file keeps an `anki2` with one note asking to update Anki. */
        private val COLLECTIONS = listOf("collection.anki21b", "collection.anki21", "collection.anki2")

        /** Opens [file]; [workDir] takes the unpacked collection while it is read. Throws [AnkiPackageException]. */
        fun open(file: File, workDir: File, now: Long = System.currentTimeMillis()): AnkiPackage {
            val zip = try {
                ZipFile(file)
            } catch (e: ZipException) {
                throw AnkiPackageException(AnkiPackageException.Reason.NOT_A_DECK, "Not a ZIP file", e)
            }
            try {
                val entry = COLLECTIONS.firstNotNullOfOrNull(zip::getEntry)
                    ?: throw AnkiPackageException(AnkiPackageException.Reason.NOT_A_DECK, "No collection in the file")
                val packed = entry.name == COLLECTIONS[0]
                workDir.mkdirs()
                val database = File(workDir, "collection.db")
                try {
                    zip.getInputStream(entry).use { raw ->
                        (if (packed) zstdStream(raw) else raw).limited(MAX_COLLECTION_BYTES).use { input -> database.outputStream().use(input::copyTo) }
                    }
                    val media = zip.getEntry("media")?.let { list ->
                        zip.getInputStream(list).use { raw -> (if (packed) zstdStream(raw) else raw).limited(MAX_MEDIA_LIST_BYTES).use { it.readBytes() } }
                    }
                    val connection = openSqliteConnection(database.path, readOnly = true)
                    try {
                        val collection = Collection(connection, packed, now)
                        val (name, types) = collection.read()
                        return AnkiPackage(name, types, collection.schedule(), zip, media?.let { if (packed) mediaEntries(it) else mediaJson(it) }.orEmpty(), packed)
                    } finally {
                        connection.close()
                    }
                } finally {
                    workDir.listFiles()?.filter { it.name.startsWith(database.name) }?.forEach { it.delete() }
                }
            } catch (e: AnkiPackageException) {
                zip.close()
                throw e
            } catch (e: Exception) {
                zip.close()
                if (e is IOException && e.message?.contains("ENOSPC") == true) throw e
                throw AnkiPackageException(AnkiPackageException.Reason.NOT_A_DECK, "The deck can't be read", e)
            }
        }

        /** Older decks: `{"0": "word.mp3", …}`. */
        internal fun mediaJson(bytes: ByteArray): Map<String, String> = try {
            Json.parseToJsonElement(bytes.decodeToString()).jsonObject.entries.associate { (entry, name) -> name.jsonPrimitive.content to entry }
        } catch (e: SerializationException) {
            emptyMap()
        }

        /** Newer decks: a protobuf list of `MediaEntry { name = 1; size = 2; sha1 = 3; legacy_zip_filename = 255 }`, in the order of the entries. */
        internal fun mediaEntries(bytes: ByteArray): Map<String, String> {
            val names = HashMap<String, String>()
            var index = 0
            ProtoReader(bytes, 0, bytes.size).forEach { field, message ->
                if (field != 1 || message == null) return@forEach
                var name: String? = null
                var entry = index.toString()
                message.forEach { inner, value ->
                    if (inner == 1 && value != null) name = value.text()
                    if (inner == 255 && value == null) entry = number.toString()
                }
                name?.let { names[it] = entry }
                index++
            }
            return names
        }

        private fun InputStream.limited(max: Long): InputStream = object : FilterInputStream(this) {
            private var left = max

            override fun read(): Int = super.read().also { if (it >= 0) count(1) }

            override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count(it) }

            private fun count(bytes: Int) {
                left -= bytes
                if (left < 0) throw AnkiPackageException(AnkiPackageException.Reason.TOO_LARGE, "Unpacks to more than $max bytes")
            }
        }
    }

    /** The tables of a collection. Never compares a name in SQL: the new format's collation is known to Anki only. */
    private class Collection(private val db: SQLiteConnection, private val packed: Boolean, private val now: Long) {
        private class Row(val id: Long, val type: Long, val fields: List<String>, val progress: NoteProgress?, val deck: Long)

        fun read(): Pair<String, List<PackageNoteType>> {
            val names = if (packed) typesFromTables() else typesFromJson()
            val rows = notes()
            studiedIn = rows.filter { it.progress != null }.groupingBy { it.deck }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
            val byType = rows.groupBy { it.type }
            val types = byType.mapNotNull { (type, notes) ->
                val (name, fields) = names[type] ?: return@mapNotNull null
                PackageNoteType(type, name, fields, notes.map { PackageNote(it.id, it.fields, it.progress) })
            }.sortedByDescending { it.notes.size }
            return deckName(rows.mapTo(HashSet()) { it.deck }) to types
        }

        /** The decks with studied notes, the one with the most first. */
        private var studiedIn: List<Long> = emptyList()

        /** The first schedule of [studiedIn] that is not Anki's standard; none for a deck of others: its author's memory is not the reader's. */
        fun schedule(): DeckSchedule? = try {
            studiedIn.asSequence().mapNotNull(if (packed) ::scheduleFromTables else scheduleFromJson()).firstOrNull { it.parameters != null || it.retention != null }
        } catch (e: Exception) {
            // Only an extra: the words come over without it.
            logWarning("Honmani.decks", "The deck's options can't be read", e)
            null
        }

        /** `Deck.KindContainer { normal = 1 { config_id = 1, desired_retention = 10 } }` names a `DeckConfig.Config` with the parameters of FSRS 4.5, 5 and 6 in 3, 5 and 6 and the retention in 37. */
        private fun scheduleFromTables(deck: Long): DeckSchedule? {
            var options = 0L
            var own: Double? = null
            query("SELECT kind FROM decks WHERE id = $deck") {
                val kind = getBlob(0)
                ProtoReader(kind, 0, kind.size).forEach { field, normal ->
                    if (field == 1) normal?.forEach { inner, value ->
                        if (inner == 1 && value == null) options = number
                        if (inner == 10 && value == null) own = float()
                    }
                }
            }
            val sets = HashMap<Int, List<Double>>()
            var retention: Double? = null
            query("SELECT config FROM deck_config WHERE id = $options") {
                val config = getBlob(0)
                ProtoReader(config, 0, config.size).forEach { field, value ->
                    if (field in PARAMETER_FIELDS && value != null) sets[field] = value.floats()
                    if (field == 37 && value == null) retention = float()
                }
            }
            return schedule(PARAMETER_FIELDS.firstNotNullOfOrNull { sets[it]?.ifEmpty { null } }, own ?: retention)
        }

        private fun scheduleFromJson(): (Long) -> DeckSchedule? {
            var decks = "{}"
            var configs = "{}"
            query("SELECT decks, dconf FROM col") {
                decks = getText(0)
                configs = getText(1)
            }
            val deckList = Json.parseToJsonElement(decks).jsonObject
            val configList = Json.parseToJsonElement(configs).jsonObject
            return { id ->
                val config = deckList[id.toString()]?.jsonObject?.get("conf")?.jsonPrimitive?.content?.let { configList[it] }?.jsonObject
                config?.let {
                    val parameters = listOf("fsrsParams6", "fsrsParams5", "fsrsWeights").firstNotNullOfOrNull { key ->
                        (it[key] as? JsonArray)?.mapNotNull { number -> number.jsonPrimitive.content.toDoubleOrNull() }?.ifEmpty { null }
                    }
                    schedule(parameters, it["desiredRetention"]?.jsonPrimitive?.content?.toDoubleOrNull())
                }
            }
        }

        private fun schedule(parameters: List<Double>?, retention: Double?) = DeckSchedule(
            parameters?.let(FsrsParameters::of),
            retention?.takeIf { it > 0 }?.let { (it * 100).roundToInt() }?.takeIf { it != (Fsrs.DESIRED_RETENTION * 100).roundToInt() },
        )

        private fun typesFromTables(): Map<Long, Pair<String, List<String>>> {
            val fields = HashMap<Long, MutableList<Pair<Long, String>>>()
            query("SELECT ntid, ord, name FROM fields") { fields.getOrPut(getLong(0)) { ArrayList() } += getLong(1) to getText(2) }
            val types = HashMap<Long, Pair<String, List<String>>>()
            query("SELECT id, name FROM notetypes") { types[getLong(0)] = getText(1) to fields[getLong(0)].orEmpty().sortedBy { it.first }.map { it.second } }
            return types
        }

        private fun typesFromJson(): Map<Long, Pair<String, List<String>>> {
            var json = "{}"
            query("SELECT models FROM col") { json = getText(0) }
            return Json.parseToJsonElement(json).jsonObject.entries.associate { (id, model) ->
                val fields = model.jsonObject.getValue("flds").jsonArray.map { it.jsonObject }
                    .sortedBy { it["ord"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0 }
                id.toLong() to (model.jsonObject["name"]?.jsonPrimitive?.content.orEmpty() to fields.map { it.getValue("name").jsonPrimitive.content })
            }
        }

        /** Each note once, by the place of its first card: new cards' `due` is their position. */
        private fun notes(): List<Row> {
            var created = 0L
            query("SELECT crt FROM col") { created = getLong(0) }
            val today = if (created > 0) ((now / 1000 - created) / DAY_SECONDS).toInt() else 0
            val rows = ArrayList<Row>()
            // Studied cards (type 1 to 3) have a date instead of a position in `due`: those notes come first, as they were learned first.
            query(
                "SELECT n.id, n.mid, n.flds, " +
                    "MAX(CASE WHEN c.queue <> -1 AND c.type IN (2, 3) THEN MAX(c.ivl, 1) WHEN c.queue <> -1 AND c.type = 1 THEN 1 ELSE 0 END), " +
                    "MIN(CASE WHEN c.queue <> -1 AND c.type = 2 THEN c.due WHEN c.queue <> -1 AND c.type IN (1, 3) THEN 0 END), " +
                    "MIN(CASE WHEN c.type = 0 THEN c.due ELSE -1 END) AS place, MIN(c.did) " +
                    "FROM notes n JOIN cards c ON c.nid = n.id GROUP BY n.id ORDER BY place, n.id",
            ) {
                val interval = getLong(3).toInt()
                val due = if (isNull(4)) 0 else (getLong(4) - today).coerceIn(0, maxOf(interval, 1).toLong()).toInt()
                rows += Row(
                    id = getLong(0),
                    type = getLong(1),
                    fields = getText(2).split('\u001f'),
                    progress = if (interval > 0) NoteProgress(interval, due) else null,
                    deck = getLong(6),
                )
            }
            return rows
        }

        /** What the names of [decks] have in common from the start ("Core::Step 1", "Core::Step 2": "Core"). */
        private fun deckName(decks: Set<Long>): String {
            val names = ArrayList<List<String>>()
            if (packed) {
                query("SELECT id, name FROM decks") { if (getLong(0) in decks) names += getText(1).split('\u001f') }
            } else {
                var json = "{}"
                query("SELECT decks FROM col") { json = getText(0) }
                for ((id, deck) in Json.parseToJsonElement(json).jsonObject) {
                    if (id.toLongOrNull() in decks) names += deck.jsonObject["name"]?.jsonPrimitive?.content.orEmpty().split("::")
                }
            }
            val shared = names.reduceOrNull { a, b -> a.zip(b).takeWhile { it.first == it.second }.map { it.first } }.orEmpty()
            return shared.joinToString("::").ifEmpty { names.firstOrNull()?.firstOrNull().orEmpty() }
        }

        private fun query(sql: String, row: androidx.sqlite.SQLiteStatement.() -> Unit) {
            val statement = db.prepare(sql)
            try {
                while (statement.step()) statement.row()
            } finally {
                statement.close()
            }
        }
    }
}

/** Just enough protobuf to read a list of messages. */
private class ProtoReader(private val bytes: ByteArray, private var at: Int, private val end: Int) {
    private val start = at

    /** The number of the field just read, for a varint; for four fixed bytes their bits ([float]). */
    var number = 0L
        private set

    fun text(): String = bytes.decodeToString(start, end)

    fun float(): Double = Float.fromBits(number.toInt()).toDouble()

    /** The content as a packed list of floats. */
    fun floats(): List<Double> = (start until end - 3 step 4).map { Float.fromBits(fixed(it)).toDouble() }

    private fun fixed(from: Int): Int = (0..3).fold(0) { bits, i -> bits or ((bytes[from + i].toInt() and 0xff) shl (8 * i)) }

    /** Every field: its number and, for a length-delimited one, its content (null: a [number]). */
    inline fun forEach(field: ProtoReader.(Int, ProtoReader?) -> Unit) {
        while (at < end) {
            val tag = varint()
            when ((tag and 7).toInt()) {
                0 -> {
                    number = varint()
                    field((tag ushr 3).toInt(), null)
                }
                1 -> at += 8
                2 -> {
                    val length = varint().toInt()
                    if (length < 0 || length > end - at) throw IOException("Damaged media list")
                    val content = ProtoReader(bytes, at, at + length)
                    at += length
                    field((tag ushr 3).toInt(), content)
                }
                5 -> {
                    if (end - at < 4) throw IOException("Damaged list")
                    number = fixed(at).toLong()
                    at += 4
                    field((tag ushr 3).toInt(), null)
                }
                else -> throw IOException("Damaged media list")
            }
        }
    }

    private fun varint(): Long {
        var value = 0L
        var shift = 0
        while (true) {
            if (at >= end || shift > 63) throw IOException("Damaged media list")
            val byte = bytes[at++].toInt()
            value = value or ((byte and 0x7f).toLong() shl shift)
            if (byte >= 0) return value
            shift += 7
        }
    }
}

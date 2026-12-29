package app.honmani.reader.data.backup

import app.honmani.reader.data.BoundedInputStream
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromStream
import kotlin.math.roundToLong

/**
 * The reading history of ッツ Ebook Reader, as its zip export has it: a folder per book with
 * `progress_*.json` (the place) and `statistics_*.json` (time and characters per day). Hoshi Reader's
 * "ッツ Backup" and the `ttu-reader-data` folder both keep in Google Drive are the same.
 *
 * It becomes a [BackupFile], so a restore merges it and can be repeated without adding up. The
 * export names books by their title only: their key is [keyOf] the title, which [Backup] finds in
 * the library or keeps waiting. Their days are those of a device of their own, [DEVICE]: they add to
 * what was read here on the same day, and are never exported to Refold as this phone's reading.
 */
object TtuHistory {
    const val KEY_PREFIX = "ttu:"
    const val DEVICE = "ttu"

    private const val MAX_JSON_BYTES = 16L * 1024 * 1024
    private const val MAX_TITLE = 500
    private const val DAY_SECONDS = 24 * 60 * 60L

    /** Far more than anyone reads in a day; a damaged number must not fill the statistics. */
    private const val MAX_DAY_CHARACTERS = 1_000_000L

    /** From here a book counts as read to its end: what follows is the colophon. */
    private const val FINISHED = 0.995

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Serializable
    private class Day(
        val title: String = "",
        val dateKey: String = "",
        val charactersRead: Double = 0.0,
        val readingTime: Double = 0.0,
        val lastStatisticModified: Double = 0.0,
        val completedBook: Double = 0.0,
    )

    @Serializable
    private class Place(
        val exploredCharCount: Double = 0.0,
        val progress: JsonElement? = null,
        val lastBookmarkModified: Double = 0.0,
    )

    private class Book(var title: String) {
        val days = HashMap<String, Day>()
        var place: Place? = null

        fun add(day: Day) {
            val other = days[day.dateKey]
            if (other == null || day.lastStatisticModified > other.lastStatisticModified) days[day.dateKey] = day
        }

        fun moveTo(other: Place) {
            if (other.lastBookmarkModified >= (place?.lastBookmarkModified ?: 0.0)) place = other
        }
    }

    /** What a book titled [title] is called until its file is known. */
    fun keyOf(title: String): String =
        KEY_PREFIX + Normalizer.normalize(title, Normalizer.Form.NFKC).lowercase().filterNot { it.isWhitespace() }

    fun isKey(key: String) = key.startsWith(KEY_PREFIX)

    /** The history in the zip [file]; null if it is no such export. */
    fun read(file: File, now: Long, zone: ZoneId = ZoneId.systemDefault()): BackupFile? {
        val folders = LinkedHashMap<String, Book>()
        try {
            // Not a stream: Google Drive's zips give the sizes only in the directory at the end.
            ZipFile(file).use { zip ->
                for (entry in zip.entries()) {
                    val parts = entry.name.split('/')
                    val name = parts.last()
                    if (parts.size < 2 || !name.endsWith(".json")) continue
                    if (!name.startsWith("progress_") && !name.startsWith("statistics_")) continue
                    fun book() = folders.getOrPut(entry.name.substringBeforeLast('/')) { Book(titleOf(parts[parts.size - 2])) }
                    try {
                        if (name.startsWith("progress_")) {
                            zip.decode(entry, Place.serializer()).let { book().moveTo(it) }
                        } else {
                            val days = zip.decode(entry, ListSerializer(Day.serializer()))
                            days.forEach(book()::add)
                            // The folder's name may be cut or have a number behind it.
                            days.firstOrNull { it.title.isNotBlank() }?.let { book().title = it.title }
                        }
                    } catch (_: SerializationException) {
                        // One damaged file: the other books still come over.
                    }
                }
            }
        } catch (_: IOException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null // Names in another encoding.
        }
        if (folders.isEmpty()) return null
        val books = LinkedHashMap<String, Book>()
        for (folder in folders.values) {
            val book = books.getOrPut(keyOf(folder.title)) { Book(folder.title.trim().take(MAX_TITLE)) }
            folder.days.values.forEach(book::add)
            folder.place?.let(book::moveTo)
        }
        return BackupFile(
            exportedAt = now,
            books = books.map { (key, book) -> BackupBook(key, details(book, now, zone)) },
            readingDays = books.flatMap { (key, book) ->
                book.days.values.mapNotNull { day ->
                    val characters = whole(day.charactersRead).coerceAtMost(MAX_DAY_CHARACTERS)
                    val seconds = whole(day.readingTime).coerceAtMost(DAY_SECONDS)
                    if (dateOf(day) == null || (characters == 0L && seconds == 0L)) null
                    else BackupReadingDay(key, day.dateKey, seconds, characters, device = DEVICE)
                }
            },
            history = true,
        )
    }

    private fun details(book: Book, now: Long, zone: ZoneId): BackupBookDetails {
        val place = book.place
        val progress = (place?.progress as? JsonPrimitive)?.contentOrNull?.let(::fraction) ?: 0.0
        val readAt = whole(place?.lastBookmarkModified ?: 0.0).takeIf { it in 1..now }
        val dates = book.days.values.mapNotNull(::dateOf)
        fun at(date: LocalDate) = minOf(date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli(), now)
        val lastRead = dates.maxOrNull()?.let(::at)
        val completed = book.days.values.filter { it.completedBook > 0 }.mapNotNull(::dateOf).minOrNull()?.let(::at)
        return BackupBookDetails(
            title = book.title,
            format = "EPUB",
            source = "LOCAL",
            addedAt = listOfNotNull(dates.minOrNull()?.let(::at), readAt).minOrNull() ?: now,
            lastOpenedAt = readAt ?: lastRead,
            progress = progress.toFloat(),
            characters = whole(place?.exploredCharCount ?: 0.0),
            finishedAt = completed ?: if (progress >= FINISHED) readAt ?: lastRead else null,
        )
    }

    /** A number from 0 to 1; ッツ wrote it as text with a % once. */
    private fun fraction(text: String): Double {
        val percent = text.endsWith('%')
        val number = text.removeSuffix("%").trim().toDoubleOrNull()?.takeIf { it.isFinite() } ?: return 0.0
        return (if (percent) number / 100 else number).coerceIn(0.0, 1.0)
    }

    private fun whole(number: Double): Long = if (number.isFinite() && number > 0) number.roundToLong() else 0

    private fun dateOf(day: Day): LocalDate? = runCatching { LocalDate.parse(day.dateKey) }.getOrNull()

    /** A folder name as the title it was made from. */
    private fun titleOf(folder: String): String =
        // A plus is a plus here, not a space.
        runCatching { URLDecoder.decode(folder.replace("+", "%2B"), "UTF-8") }.getOrDefault(folder)
            .replace("~ttu-star~", "*").replace("~ttu-dend~", ".").replace("~ttu-spc~", " ")

    @OptIn(ExperimentalSerializationApi::class)
    private fun <T> ZipFile.decode(entry: ZipEntry, serializer: kotlinx.serialization.KSerializer<T>): T =
        getInputStream(entry).use { json.decodeFromStream(serializer, BoundedInputStream(it, MAX_JSON_BYTES)) }
}

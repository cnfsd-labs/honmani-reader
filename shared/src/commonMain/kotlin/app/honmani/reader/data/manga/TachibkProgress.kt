package app.honmani.reader.data.manga

import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * What was read in Honmani, for Mihon: a small `.tachibk` with only the chapters Honmani is further in, made from
 * Mihon's own newest backup, whose addresses of series and chapters Mihon needs to recognise them. Restoring it merges:
 * Mihon keeps the later page and every read mark of its own. Categories, tracking and settings are left out, so nothing
 * else changes there.
 */
object TachibkProgress {
    class Result(val bytes: ByteArray, val chapterCount: Int, val seriesCount: Int)

    /** Null if Mihon knows everything already. [backup] is Mihon's, as it is on disk. */
    fun build(backup: ByteArray, library: MangaLibrarySnapshot): Result? {
        val raw = TachibkParser.inflate(backup.inputStream())
        val findSeries = TachibkSync.seriesFinder(library)
        val chapters = library.chapters
            .filter { it.status != MangaReadStatus.UNREAD }
            .groupBy { it.seriesId }.mapValues { (_, own) -> own.associateBy { it.canonicalChapterKey } }
        val out = ByteArrayOutputStream()
        val found = HashSet<Pair<String, String>>()
        val sources = HashSet<Long>()
        val reader = ProtoReader(raw)
        while (!reader.isAtEnd()) {
            val field = reader.nextField()
            if (field.number != 1 || field.message == null) continue
            val manga = TachibkParser.parseManga(reader.messageOf(field))
            val known = findSeries(manga) ?: continue
            val read = chapters[known.seriesId] ?: continue
            val (bytes, keys) = progressOf(reader, field, manga, read) ?: continue
            out.message(1, bytes)
            keys.mapTo(found) { known.seriesId to it }
            sources += manga.source
        }
        if (found.isEmpty()) return null
        val names = ProtoReader(raw)
        while (!names.isAtEnd()) {
            val field = names.nextField()
            if (field.number == SOURCES && field.message != null && TachibkParser.parseSource(names.messageOf(field)).sourceId in sources) {
                out.write(raw, field.start, field.end - field.start)
            }
        }
        val packed = ByteArrayOutputStream()
        GZIPOutputStream(packed).use { out.writeTo(it) }
        return Result(packed.toByteArray(), found.size, found.distinctBy { it.first }.size)
    }

    /** [manga] with the chapters of [read] that are further than Mihon's, and their keys. */
    private fun progressOf(
        reader: ProtoReader,
        field: ProtoReader.Field,
        manga: TachibkManga,
        read: Map<String, MangaChapter>,
    ): Pair<ByteArray, Set<String>>? {
        val out = ByteArrayOutputStream()
        val keys = HashSet<String>()
        val inside = reader.messageOf(field)
        while (!inside.isAtEnd()) {
            val part = inside.nextField()
            when (part.number) {
                CATEGORIES, TRACKING, HISTORY -> Unit
                CHAPTERS -> {
                    if (part.message == null) continue
                    val chapter = TachibkParser.parseChapter(inside.messageOf(part))
                    val key = TachibkSync.canonicalKeyOf(chapter)
                    val here = read[key] ?: continue
                    val done = here.status == MangaReadStatus.COMPLETED
                    if (chapter.read || !done && here.lastPage <= chapter.lastPageRead) continue
                    out.message(CHAPTERS, marked(inside.messageOf(part), done, here.lastPage))
                    if (here.lastReadAt > 0L) {
                        val history = ByteArrayOutputStream()
                        history.message(1, chapter.url.toByteArray())
                        history.varintField(2, here.lastReadAt)
                        out.message(HISTORY, history.toByteArray())
                    }
                    keys += key
                }
                else -> inside.copy(part, out)
            }
        }
        return if (keys.isEmpty()) null else out.toByteArray() to keys
    }

    private fun marked(chapter: ProtoReader, done: Boolean, page: Int): ByteArray {
        val out = ByteArrayOutputStream()
        while (!chapter.isAtEnd()) {
            val part = chapter.nextField()
            if (part.number != READ && part.number != LAST_PAGE) chapter.copy(part, out)
        }
        if (done) out.varintField(READ, 1L) else out.varintField(LAST_PAGE, page.toLong())
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.varint(value: Long) {
        var left = value
        while (left and 0x7FL.inv() != 0L) {
            write((left and 0x7FL or 0x80L).toInt())
            left = left ushr 7
        }
        write(left.toInt())
    }

    private fun ByteArrayOutputStream.varintField(number: Int, value: Long) {
        varint(number.toLong() shl 3)
        varint(value)
    }

    private fun ByteArrayOutputStream.message(number: Int, bytes: ByteArray) {
        varint(number.toLong() shl 3 or 2L)
        varint(bytes.size.toLong())
        write(bytes, 0, bytes.size)
    }

    private const val READ = 4
    private const val LAST_PAGE = 6
    private const val CHAPTERS = 16
    private const val CATEGORIES = 17
    private const val TRACKING = 18
    private const val HISTORY = 104
    private const val SOURCES = 101
}

package app.honmani.reader.data.manga

import app.honmani.reader.data.BoundedInputStream
import app.honmani.reader.data.readBytesAtMost
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream

/** Decoded Mihon/Tachiyomi `.tachibk` backup payload. */
data class TachibkBackup(
    val manga: List<TachibkManga>,
    val sources: List<TachibkSource>,
    val categories: List<TachibkCategory> = emptyList(),
)

/** One of the reader's categories from `Backup.backupCategories` (field 2); a manga names it by its [order]. */
data class TachibkCategory(val name: String, val order: Long = 0L)

/** One source entry from `Backup.backupSources` (field 101). */
data class TachibkSource(
    val sourceId: Long,
    val name: String,
)

/** One history entry from `BackupManga.history` (field 104). */
data class TachibkHistory(
    val url: String,
    val lastRead: Long = 0L,
    val readDuration: Long = 0L,
)

/** One chapter entry from `BackupManga.chapters` (field 16). */
data class TachibkChapter(
    val url: String = "",
    val name: String = "",
    val read: Boolean = false,
    val lastPageRead: Int = 0,
    val chapterNumber: Float = -1f,
    val volume: String? = null,
    val number: String? = null,
)

/** One manga entry from `Backup.backupManga` (field 1). */
data class TachibkManga(
    val source: Long = 0L,
    val url: String = "",
    val title: String = "",
    val chapters: List<TachibkChapter> = emptyList(),
    val history: List<TachibkHistory> = emptyList(),
    val altTitles: List<String> = emptyList(),
    /** The [TachibkCategory.order] of each category it is in (field 17). */
    val categories: List<Long> = emptyList(),
)

/**
 * Pure-Kotlin GZIP + Protobuf wire decoder for Mihon's public `.tachibk` backup schema.
 * Requires zero external protobuf dependencies and enforces strict size & depth bounds.
 */
object TachibkParser {
    const val MAX_DECOMPRESSED_BYTES = 64 * 1024 * 1024

    /** Parses a GZIP-compressed (or raw protobuf) `.tachibk` stream with bounded inflation. */
    fun parse(input: InputStream, maxBytes: Int = MAX_DECOMPRESSED_BYTES): TachibkBackup = parseProtobuf(inflate(input, maxBytes))

    /** The raw protobuf bytes of a backup. */
    internal fun inflate(input: InputStream, maxBytes: Int = MAX_DECOMPRESSED_BYTES): ByteArray {
        val pushback = PushbackInputStream(input, 2)
        val header = ByteArray(2)
        val headerLen = pushback.read(header)
        if (headerLen <= 0) {
            return ByteArray(0)
        }
        pushback.unread(header, 0, headerLen)

        val isGzip = headerLen == 2 &&
            (header[0].toInt() and 0xFF) == 0x1F &&
            (header[1].toInt() and 0xFF) == 0x8B

        return if (isGzip) {
            GZIPInputStream(pushback).use { gzip ->
                BoundedInputStream(gzip, maxBytes.toLong()).readBytesAtMost(maxBytes)
            }
        } else {
            BoundedInputStream(pushback, maxBytes.toLong()).readBytesAtMost(maxBytes)
        }
    }

    /** Parses a GZIP-compressed or raw protobuf byte array. */
    fun parse(bytes: ByteArray, maxBytes: Int = MAX_DECOMPRESSED_BYTES): TachibkBackup =
        parse(bytes.inputStream(), maxBytes)

    /** Parses raw (uncompressed) protobuf bytes of a Mihon `Backup` message. */
    fun parseProtobuf(bytes: ByteArray): TachibkBackup {
        val reader = ProtoReader(bytes)
        val mangaList = ArrayList<TachibkManga>()
        val sourceList = ArrayList<TachibkSource>()
        val categoryList = ArrayList<TachibkCategory>()

        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED -> {
                    val sub = reader.readSubMessage()
                    mangaList.add(parseManga(sub))
                }
                fieldNumber == 2 && wireType == WIRE_LENGTH_DELIMITED -> categoryList.add(parseCategory(reader.readSubMessage()))
                fieldNumber == 101 && wireType == WIRE_LENGTH_DELIMITED -> {
                    val sub = reader.readSubMessage()
                    sourceList.add(parseSource(sub))
                }
                else -> reader.skipField(wireType)
            }
        }
        return TachibkBackup(manga = mangaList, sources = sourceList, categories = categoryList)
    }

    private fun parseCategory(reader: ProtoReader): TachibkCategory {
        var name = ""
        var order = 0L
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED -> name = reader.readString().trim()
                fieldNumber == 2 && wireType == WIRE_VARINT -> order = reader.readVarint()
                else -> reader.skipField(wireType)
            }
        }
        return TachibkCategory(name, order)
    }

    internal fun parseSource(reader: ProtoReader): TachibkSource {
        var sourceId = 0L
        var name = ""
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                // Handle both (1=sourceId, 2=name) and Mihon's (1=name, 2=sourceId) unambiguously by wire type.
                fieldNumber == 1 && wireType == WIRE_VARINT -> sourceId = reader.readVarint()
                fieldNumber == 2 && wireType == WIRE_LENGTH_DELIMITED -> name = reader.readString()
                fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED -> name = reader.readString()
                fieldNumber == 2 && wireType == WIRE_VARINT -> sourceId = reader.readVarint()
                else -> reader.skipField(wireType)
            }
        }
        return TachibkSource(sourceId = sourceId, name = name)
    }

    internal fun parseManga(reader: ProtoReader): TachibkManga {
        var source = 0L
        var url = ""
        var title = ""
        val chapters = ArrayList<TachibkChapter>()
        val history = ArrayList<TachibkHistory>()
        val altTitles = ArrayList<String>()
        val categories = ArrayList<Long>()

        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 1 && wireType == WIRE_VARINT -> source = reader.readVarint()
                fieldNumber == 2 && wireType == WIRE_LENGTH_DELIMITED -> url = reader.readString()
                fieldNumber == 3 && wireType == WIRE_LENGTH_DELIMITED -> title = reader.readString()
                fieldNumber == 16 && wireType == WIRE_LENGTH_DELIMITED -> chapters.add(parseChapter(reader.readSubMessage()))
                fieldNumber == 17 && wireType == WIRE_VARINT -> categories.add(reader.readVarint())
                // The packed form of the same list.
                fieldNumber == 17 && wireType == WIRE_LENGTH_DELIMITED -> {
                    val packed = reader.readSubMessage()
                    while (!packed.isAtEnd()) categories.add(packed.readVarint())
                }
                fieldNumber == 104 && wireType == WIRE_LENGTH_DELIMITED -> history.add(parseHistory(reader.readSubMessage()))
                fieldNumber == 114 && wireType == WIRE_LENGTH_DELIMITED -> {
                    val alt = reader.readString().trim()
                    if (alt.isNotEmpty()) altTitles.add(alt)
                }
                else -> reader.skipField(wireType)
            }
        }
        return TachibkManga(
            source = source,
            url = url,
            title = title,
            chapters = chapters,
            history = history,
            altTitles = altTitles,
            categories = categories,
        )
    }

    internal fun parseChapter(reader: ProtoReader): TachibkChapter {
        var url = ""
        var name = ""
        var read = false
        var lastPageRead = 0
        var chapterNumber = -1f
        var volume: String? = null
        var number: String? = null

        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED -> url = reader.readString()
                fieldNumber == 2 && wireType == WIRE_LENGTH_DELIMITED -> name = reader.readString()
                fieldNumber == 4 && wireType == WIRE_VARINT -> read = reader.readVarint() != 0L
                fieldNumber == 6 && wireType == WIRE_VARINT -> {
                    lastPageRead = reader.readVarint().coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
                }
                fieldNumber == 9 && wireType == WIRE_FIXED32 -> chapterNumber = reader.readFloat()
                fieldNumber == 14 && wireType == WIRE_LENGTH_DELIMITED -> {
                    volume = reader.readString().trim().takeIf { it.isNotEmpty() }
                }
                fieldNumber == 15 && wireType == WIRE_LENGTH_DELIMITED -> {
                    number = reader.readString().trim().takeIf { it.isNotEmpty() }
                }
                else -> reader.skipField(wireType)
            }
        }
        return TachibkChapter(
            url = url,
            name = name,
            read = read,
            lastPageRead = lastPageRead,
            chapterNumber = chapterNumber,
            volume = volume,
            number = number,
        )
    }

    private fun parseHistory(reader: ProtoReader): TachibkHistory {
        var url = ""
        var lastRead = 0L
        var readDuration = 0L
        while (!reader.isAtEnd()) {
            val tag = reader.readVarint()
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when {
                fieldNumber == 1 && wireType == WIRE_LENGTH_DELIMITED -> url = reader.readString()
                fieldNumber == 2 && wireType == WIRE_VARINT -> lastRead = reader.readVarint()
                fieldNumber == 3 && wireType == WIRE_VARINT -> readDuration = reader.readVarint()
                else -> reader.skipField(wireType)
            }
        }
        return TachibkHistory(url = url, lastRead = lastRead, readDuration = readDuration)
    }
}

private const val MAX_DEPTH = 8
private const val WIRE_VARINT = 0
private const val WIRE_FIXED64 = 1
private const val WIRE_LENGTH_DELIMITED = 2
private const val WIRE_FIXED32 = 5

/** Reads the protobuf wire format field by field. */
internal class ProtoReader(
    private val data: ByteArray,
    private var pos: Int = 0,
    private val limit: Int = data.size,
    private val depth: Int = 0,
) {
    /** A field as it stands, from its tag to its end; [message] is where its content begins if it has a length. */
    class Field(val number: Int, val start: Int, val end: Int, val message: Int?)

    fun isAtEnd(): Boolean = pos >= limit

    /** The next field, without reading what is in it. */
    fun nextField(): Field {
        val start = pos
        val tag = readVarint()
        val wireType = (tag and 0x07L).toInt()
        val message = if (wireType == WIRE_LENGTH_DELIMITED) readLength().let { length -> pos.also { pos += length } } else null.also { skipField(wireType) }
        return Field((tag ushr 3).toInt(), start, pos, message)
    }

    fun messageOf(field: Field): ProtoReader {
        if (depth >= MAX_DEPTH) throw IOException("Protobuf nesting exceeds maximum depth ($MAX_DEPTH)")
        return ProtoReader(data, field.message ?: field.end, field.end, depth + 1)
    }

    fun copy(field: Field, out: OutputStream) = out.write(data, field.start, field.end - field.start)

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            if (pos >= limit) throw IOException("Truncated protobuf varint")
            val b = data[pos++].toInt()
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw IOException("Malformed protobuf varint (> 10 bytes)")
    }

    fun readFixed32(): Int {
        if (pos + 4 > limit) throw IOException("Truncated protobuf fixed32")
        val b0 = data[pos++].toInt() and 0xFF
        val b1 = data[pos++].toInt() and 0xFF
        val b2 = data[pos++].toInt() and 0xFF
        val b3 = data[pos++].toInt() and 0xFF
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun readFloat(): Float = Float.fromBits(readFixed32())

    fun readLength(): Int {
        val raw = readVarint()
        if (raw < 0 || raw > (limit - pos).toLong()) {
            throw IOException("Invalid protobuf length-delimited size: $raw")
        }
        return raw.toInt()
    }

    fun readString(): String {
        val len = readLength()
        val str = String(data, pos, len, Charsets.UTF_8)
        pos += len
        return str
    }

    fun readSubMessage(): ProtoReader {
        if (depth >= MAX_DEPTH) throw IOException("Protobuf nesting exceeds maximum depth ($MAX_DEPTH)")
        val len = readLength()
        val start = pos
        pos += len
        return ProtoReader(data, start, start + len, depth + 1)
    }

    fun skipField(wireType: Int) {
        when (wireType) {
            WIRE_VARINT -> readVarint()
            WIRE_FIXED64 -> {
                if (pos + 8 > limit) throw IOException("Truncated protobuf fixed64")
                pos += 8
            }
            WIRE_LENGTH_DELIMITED -> {
                val len = readLength()
                pos += len
            }
            WIRE_FIXED32 -> {
                if (pos + 4 > limit) throw IOException("Truncated protobuf fixed32")
                pos += 4
            }
            else -> throw IOException("Unsupported protobuf wire type: $wireType")
        }
    }
}

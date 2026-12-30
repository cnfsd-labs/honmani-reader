package app.honmani.reader.data.manga

import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel
import java.nio.charset.CharacterCodingException
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipException

/**
 * Reads single entries of a `.zip`/`.cbz` through a [SeekableByteChannel], for archives without a
 * file path (Android's document tree). `ZipInputStream` can only read from the start, so listing a
 * chapter or showing its last page would unpack everything before it.
 *
 * Reads the table of contents at the end of the file; throws [ZipException] for what it does not
 * support (ZIP64, encryption, other compression), where the caller falls back to streaming.
 */
internal class SeekableZip(private val channel: SeekableByteChannel, maxEntries: Int) : AutoCloseable {
    private class Entry(val name: String, val method: Int, val compressedSize: Long, val headerOffset: Long)

    private val entries = LinkedHashMap<String, Entry>()

    /** The names of the files in the archive, in its own order. */
    val names: Set<String> get() = entries.keys

    init {
        val size = channel.size()
        val tail = readAt(maxOf(0, size - MAX_END_BYTES), minOf(size, MAX_END_BYTES).toInt())
        val end = (tail.limit() - END_BYTES downTo 0).firstOrNull { tail.getInt(it) == END_SIGNATURE }
            ?: throw ZipException("No end of central directory")
        val count = tail.getShort(end + 10).toInt() and 0xFFFF
        val tableSize = tail.getInt(end + 12).toLong() and 0xFFFFFFFFL
        val tableOffset = tail.getInt(end + 16).toLong() and 0xFFFFFFFFL
        if (count == 0xFFFF || tableOffset == 0xFFFFFFFFL) throw ZipException("ZIP64 is not supported")
        if (count > maxEntries) throw IllegalArgumentException("Archive has more than $maxEntries entries")
        if (tableSize > MAX_TABLE_BYTES || tableOffset + tableSize > size) throw ZipException("Bad central directory")

        val table = readAt(tableOffset, tableSize.toInt())
        repeat(count) {
            if (table.remaining() < TABLE_ENTRY_BYTES || table.getInt(table.position()) != TABLE_SIGNATURE) {
                throw ZipException("Bad central directory entry")
            }
            val at = table.position()
            val flags = table.getShort(at + 8).toInt()
            val method = table.getShort(at + 10).toInt()
            val compressedSize = table.getInt(at + 20).toLong() and 0xFFFFFFFFL
            val nameLength = table.getShort(at + 28).toInt() and 0xFFFF
            val extraLength = table.getShort(at + 30).toInt() and 0xFFFF
            val commentLength = table.getShort(at + 32).toInt() and 0xFFFF
            val headerOffset = table.getInt(at + 42).toLong() and 0xFFFFFFFFL
            val next = at + TABLE_ENTRY_BYTES + nameLength + extraLength + commentLength
            if (next > table.limit()) throw ZipException("Bad central directory entry")
            if (flags and FLAG_ENCRYPTED != 0) throw ZipException("Encrypted entry")
            if (method != STORED && method != DEFLATED) throw ZipException("Unsupported compression $method")
            // Names only need to be stable, different and end in the right extension: those in Shift_JIS are kept byte by byte.
            val name = try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(table.array(), at + TABLE_ENTRY_BYTES, nameLength)).toString()
            } catch (_: CharacterCodingException) {
                String(table.array(), at + TABLE_ENTRY_BYTES, nameLength, Charsets.ISO_8859_1)
            }
            if (!name.endsWith('/')) entries[name] = Entry(name, method, compressedSize, headerOffset)
            table.position(next)
        }
    }

    /** The unpacked content of [name], or null if there is no such file. Safe to call from several threads. */
    fun open(name: String): InputStream? {
        val entry = entries[name] ?: return null
        val packed = synchronized(channel) {
            val header = readAt(entry.headerOffset, LOCAL_HEADER_BYTES)
            if (header.getInt(0) != LOCAL_SIGNATURE) throw ZipException("Bad local header")
            val skip = (header.getShort(26).toInt() and 0xFFFF) + (header.getShort(28).toInt() and 0xFFFF)
            if (entry.compressedSize > MAX_ENTRY_BYTES) throw ZipException("Entry too large")
            readAt(entry.headerOffset + LOCAL_HEADER_BYTES + skip, entry.compressedSize.toInt()).array()
        }
        val raw = ByteArrayInputStream(packed)
        if (entry.method == STORED) return raw
        val inflater = Inflater(true)
        return object : InflaterInputStream(raw, inflater) {
            override fun close() {
                super.close()
                inflater.end()
            }
        }
    }

    private fun readAt(position: Long, length: Int): ByteBuffer {
        val buffer = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN)
        channel.position(position)
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) throw EOFException("Archive ends early")
        }
        buffer.flip()
        return buffer
    }

    override fun close() = channel.close()

    private companion object {
        const val END_SIGNATURE = 0x06054b50
        const val TABLE_SIGNATURE = 0x02014b50
        const val LOCAL_SIGNATURE = 0x04034b50
        const val END_BYTES = 22
        const val TABLE_ENTRY_BYTES = 46
        const val LOCAL_HEADER_BYTES = 30

        /** The end record plus the longest comment that can follow it. */
        const val MAX_END_BYTES = 22L + 65_535
        const val MAX_TABLE_BYTES = 16L * 1024 * 1024
        const val MAX_ENTRY_BYTES = 64L * 1024 * 1024
        const val FLAG_ENCRYPTED = 1
        const val STORED = 0
        const val DEFLATED = 8
    }
}

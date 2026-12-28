package app.honmani.reader.data.fonts

import java.io.File
import java.io.RandomAccessFile

/**
 * A font file the reader added. It is kept under a name made from its content ([id], the start of its
 * SHA-256), so the same file added on another device is the same font to a restored setting.
 */
data class OwnFont(val id: String, val name: String, val fileName: String) {
    /** The CSS font family; never the font's own name, which may hold anything. */
    val family: String get() = "Honmani own x$id"

    companion object {
        private val FILE_NAME = Regex("own-([0-9a-f]{12})\\.(ttf|otf)")
        private const val MAX_NAME = 60

        fun isFileName(name: String): Boolean = FILE_NAME.matches(name)

        /** The font stored as [file] with its [name] beside it; null for any other file. */
        fun of(file: File): OwnFont? {
            val id = FILE_NAME.matchEntire(file.name)?.groupValues?.get(1) ?: return null
            val name = runCatching { nameFile(file).readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: id
            return OwnFont(id, name, file.name)
        }

        fun nameFile(file: File): File = File(file.parentFile, file.nameWithoutExtension + ".name")

        /** "NotoSerifJP-Regular.ttf" as shown in the list. */
        fun displayName(pickedName: String): String =
            pickedName.substringAfterLast('/').substringBeforeLast('.').filterNot { it.isISOControl() }.trim().take(MAX_NAME)

        /**
         * "ttf" or "otf" if [file] is a single font whose tables all lie inside it and which can draw
         * characters; null otherwise (a damaged or cut file, a collection, a web font, anything else).
         */
        fun extensionOf(file: File): String? = runCatching {
            RandomAccessFile(file, "r").use { input ->
                val extension = when (input.readInt()) {
                    0x00010000, 0x74727565 -> "ttf" // 1.0, "true"
                    0x4F54544F -> "otf" // "OTTO"
                    else -> return null
                }
                val count = input.readUnsignedShort()
                input.skipBytes(6)
                val tables = HashSet<String>()
                repeat(count) {
                    val tag = ByteArray(4).also(input::readFully).decodeToString()
                    input.skipBytes(4)
                    val offset = input.readInt().toLong() and 0xFFFFFFFFL
                    val length = input.readInt().toLong() and 0xFFFFFFFFL
                    if (offset + length > file.length()) return null
                    tables += tag
                }
                extension.takeIf { tables.containsAll(REQUIRED) }
            }
        }.getOrNull()

        private val REQUIRED = listOf("cmap", "head", "hhea", "hmtx", "maxp")
    }
}

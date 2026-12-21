package app.honmani.reader.data.manga

import app.honmani.reader.data.SafeXml
import app.honmani.reader.data.readBytesAtMost
import java.io.InputStream
import java.util.Locale
import kotlinx.serialization.Serializable
import org.w3c.dom.Element
import org.w3c.dom.Node

/** Parsed fields from a `ComicInfo.xml` metadata file inside a CBZ archive or chapter folder. */
@Serializable
data class ComicInfo(
    val series: String? = null,
    val title: String? = null,
    val number: String? = null,
    val volume: String? = null,
    val pageCount: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val manga: String? = null,
) {
    /** True when the metadata explicitly marks this book as right-to-left manga. */
    val isRightToLeft: Boolean
        get() = manga.equals("YesAndRightToLeft", ignoreCase = true) ||
            manga.equals("Yes", ignoreCase = true)

    /** Numeric chapter number when [number] parses as a finite non-negative float. */
    val chapterNumberFloat: Float?
        get() = number?.trim()?.toFloatOrNull()?.takeIf { it.isFinite() && it >= 0f }
}

/**
 * Parses `ComicInfo.xml` safely via [SafeXml] (blocking entity declarations, external DTDs,
 * and XXE payloads).
 */
object ComicInfoParser {
    const val MAX_XML_BYTES = 1 * 1024 * 1024

    fun parse(bytes: ByteArray): ComicInfo {
        val root = SafeXml.parse(bytes)
        val values = HashMap<String, String>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val elem = node as Element
            val name = (elem.localName ?: elem.nodeName).lowercase(Locale.ROOT)
            val text = elem.textContent?.trim().orEmpty()
            if (text.isNotEmpty() && name !in values) {
                values[name] = text
            }
        }
        return ComicInfo(
            series = values["series"],
            title = values["title"],
            number = values["number"],
            volume = values["volume"],
            pageCount = values["pagecount"]?.toIntOrNull()?.takeIf { it >= 0 },
            summary = values["summary"],
            writer = values["writer"],
            manga = values["manga"],
        )
    }

    fun parse(input: InputStream, maxBytes: Int = MAX_XML_BYTES): ComicInfo =
        parse(input.readBytesAtMost(maxBytes))
}

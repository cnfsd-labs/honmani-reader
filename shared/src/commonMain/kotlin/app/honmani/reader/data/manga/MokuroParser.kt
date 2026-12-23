package app.honmani.reader.data.manga

import app.honmani.reader.data.readBytesAtMost
import java.io.InputStream
import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Parsed `.mokuro` sidecar document containing pre-computed OCR for an entire volume or chapter. */
data class MokuroDocument(
    val version: String? = null,
    val title: String? = null,
    val volume: String? = null,
    val pages: List<MokuroPageEntry>,
)

/** One page entry inside a [MokuroDocument], retaining its optional `img_path` for filename alignment. */
data class MokuroPageEntry(
    val pageIndex: Int,
    val imgPath: String?,
    val pageOcr: MangaPageOcr,
)

/**
 * Parses `.mokuro` JSON sidecars into normalized [MangaPageOcr] models so chapters that already
 * have Mokuro annotations require zero on-device OCR compute.
 */
object MokuroParser {
    const val MAX_MOKURO_BYTES = 32 * 1024 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Parses a `.mokuro` JSON string into ordered [MangaPageOcr] entries (`0..N-1`). */
    fun parse(jsonText: String): List<MangaPageOcr> =
        parseDocument(jsonText).pages.map { it.pageOcr }

    /** Parses a `.mokuro` JSON stream (bounded to [maxBytes]) into ordered [MangaPageOcr] entries. */
    fun parse(input: InputStream, maxBytes: Int = MAX_MOKURO_BYTES): List<MangaPageOcr> =
        parse(input.readBytesAtMost(maxBytes).toString(Charsets.UTF_8))

    /** Parses a `.mokuro` JSON string preserving document metadata and per-page `img_path`. */
    fun parseDocument(jsonText: String): MokuroDocument {
        val raw = json.decodeFromString(RawMokuroFile.serializer(), jsonText)
        val pages = raw.pages.mapIndexed { pageIdx, rawPage ->
            val width = rawPage.imgWidth.coerceAtLeast(1)
            val height = rawPage.imgHeight.coerceAtLeast(1)
            val bubbles = rawPage.blocks.mapIndexedNotNull { blockIdx, block ->
                if (block.box.size < 4) return@mapIndexedNotNull null
                val x1 = block.box[0].toFloat()
                val y1 = block.box[1].toFloat()
                val x2 = block.box[2].toFloat()
                val y2 = block.box[3].toFloat()
                val box = MangaBox.fromPixelRect(x1, y1, x2, y2, width, height)
                if (box.isEmpty) return@mapIndexedNotNull null
                val written = block.lines.withIndex().map { (i, line) -> line.trim() to block.lineCorners.getOrNull(i) }
                    .filter { (line, _) -> line.isNotEmpty() }
                val lines = written.map { it.first }
                val text = lines.joinToString("")
                if (text.isBlank()) return@mapIndexedNotNull null
                val vertical = block.vertical ?: ((y2 - y1) >= (x2 - x1))
                MangaBubble(
                    id = "mokuro-${pageIdx}-$blockIdx",
                    box = box,
                    text = text,
                    lines = lines,
                    vertical = vertical,
                    confidence = 1f,
                    engine = MangaOcrSource.MOKURO,
                    characters = charactersOf(written, vertical, width, height),
                )
            }
            MokuroPageEntry(
                pageIndex = pageIdx,
                imgPath = rawPage.imgPath,
                pageOcr = MangaPageOcr(
                    pageIndex = pageIdx,
                    imageWidth = width,
                    imageHeight = height,
                    bubbles = bubbles,
                    source = MangaOcrSource.MOKURO,
                ),
            )
        }
        return MokuroDocument(
            version = raw.version,
            title = raw.title,
            volume = raw.volume,
            pages = pages,
        )
    }

    /** A .mokuro file knows where each line is, not each character: they share the line evenly. */
    private fun charactersOf(
        lines: List<Pair<String, List<List<Double>>?>>,
        vertical: Boolean,
        width: Int,
        height: Int,
    ): List<Int> {
        val boxes = ArrayList<MangaBox>()
        for ((line, corners) in lines) {
            val points = corners?.filter { it.size >= 2 }.orEmpty()
            if (points.size < 2) return emptyList()
            val left = points.minOf { it[0] }.toFloat()
            val top = points.minOf { it[1] }.toFloat()
            val stepX = if (vertical) 0f else (points.maxOf { it[0] }.toFloat() - left) / line.length
            val stepY = if (vertical) (points.maxOf { it[1] }.toFloat() - top) / line.length else 0f
            val right = if (vertical) points.maxOf { it[0] }.toFloat() else left + stepX
            val bottom = if (vertical) top + stepY else points.maxOf { it[1] }.toFloat()
            for (i in line.indices) {
                boxes += MangaBox.fromPixelRect(left + i * stepX, top + i * stepY, right + i * stepX, bottom + i * stepY, width, height)
            }
        }
        return MangaBubble.packCharacters(boxes)
    }

    /**
     * Parses [jsonText] and aligns each `.mokuro` page against [pageNames] using `img_path` when
     * present (exact normalized path -> basename -> stem), falling back to positional index.
     */
    fun parseMapped(jsonText: String, pageNames: List<String>): Map<Int, MangaPageOcr> {
        val doc = parseDocument(jsonText)
        if (pageNames.isEmpty()) {
            return doc.pages.associate { it.pageIndex to it.pageOcr }
        }
        val byNormalizedPath = HashMap<String, Int>(pageNames.size)
        val byBasename = HashMap<String, Int>(pageNames.size)
        val byStem = HashMap<String, Int>(pageNames.size)
        for ((idx, name) in pageNames.withIndex()) {
            val norm = normalizePath(name)
            byNormalizedPath.putIfAbsent(norm, idx)
            val base = norm.substringAfterLast('/')
            byBasename.putIfAbsent(base, idx)
            val stem = base.substringBeforeLast('.')
            byStem.putIfAbsent(stem, idx)
        }

        val mapped = LinkedHashMap<Int, MangaPageOcr>(doc.pages.size)
        val unmatched = ArrayList<MokuroPageEntry>()
        for (entry in doc.pages) {
            val matchedIndex = entry.imgPath?.takeIf { it.isNotBlank() }?.let { rawPath ->
                val norm = normalizePath(rawPath)
                val base = norm.substringAfterLast('/')
                val stem = base.substringBeforeLast('.')
                byNormalizedPath[norm] ?: byBasename[base] ?: byStem[stem]
            }
            when (matchedIndex) {
                null -> unmatched.add(entry)
                !in mapped -> mapped[matchedIndex] = entry.pageOcr.copy(pageIndex = matchedIndex)
            }
        }
        // By position only where no name matched, so a guess never takes a named page's place.
        for (entry in unmatched) {
            val index = entry.pageIndex
            if (index in pageNames.indices && index !in mapped) mapped[index] = entry.pageOcr.copy(pageIndex = index)
        }
        return mapped
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').trim().trimStart('/').lowercase(Locale.ROOT)

    @Serializable
    private data class RawMokuroFile(
        val version: String? = null,
        val title: String? = null,
        val volume: String? = null,
        val pages: List<RawMokuroPage> = emptyList(),
    )

    @Serializable
    private data class RawMokuroPage(
        @SerialName("img_width") val imgWidth: Int = 1,
        @SerialName("img_height") val imgHeight: Int = 1,
        @SerialName("img_path") val imgPath: String? = null,
        val blocks: List<RawMokuroBlock> = emptyList(),
    )

    @Serializable
    private data class RawMokuroBlock(
        val box: List<Double> = emptyList(),
        val vertical: Boolean? = null,
        @SerialName("font_size") val fontSize: Double? = null,
        val lines: List<String> = emptyList(),
        @SerialName("lines_coords") val lineCorners: List<List<List<Double>>> = emptyList(),
    )
}

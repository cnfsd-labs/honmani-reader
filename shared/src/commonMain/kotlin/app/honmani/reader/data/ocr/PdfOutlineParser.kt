package app.honmani.reader.data.ocr

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.Inflater
import kotlin.math.abs

/** Optional document info (`/Title`, `/Author`) extracted alongside PDF outlines. */
data class PdfDocumentInfo(
    val title: String? = null,
    val author: String? = null,
)

/** [value], unless it is what a program puts there by itself: its web address, or a word for "nothing". */
internal fun realName(value: String?): String? = value?.trim()?.takeUnless {
    it.isEmpty() || it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) ||
        it.lowercase() in PLACEHOLDER_NAMES
}

private val PLACEHOLDER_NAMES = setOf("untitled", "unknown", "anonymous", "無題")

/**
 * Pure-Kotlin, bounded parser for PDF `/Outlines` bookmark trees and `/Info` metadata.
 * Reads via random access so multi-hundred-megabyte scanned PDFs are never loaded into RAM.
 * Supports classic xref tables, PDF 1.5+ cross-reference streams, compressed object streams,
 * `/Dest` and `/A /GoTo /D` actions, named destinations, UTF-16BE BOM, UTF-8 BOM, and
 * PDFDocEncoding titles. Never throws or allocates unboundedly on malformed input.
 */
object PdfOutlineParser {
    private const val TAIL_READ_BYTES = 64 * 1024
    private const val MAX_OBJECT_WINDOW_BYTES = 256 * 1024
    private const val MAX_STREAM_READ_BYTES = 4 * 1024 * 1024
    private const val MAX_INFLATE_BYTES = 4 * 1024 * 1024
    private const val MAX_FALLBACK_SCAN_BYTES = 16 * 1024 * 1024L
    private const val MAX_XREF_SECTIONS = 32
    private const val MAX_XREF_ENTRIES = 200_000
    private const val MAX_PAGES = 20_000
    private const val MAX_OUTLINE_ENTRIES = 2_000
    private const val MAX_DEPTH = 32
    private const val MAX_OUTLINE_DEPTH = 16
    private const val MAX_OBJ_STM_CACHE = 8

    /** Parses `/Outlines` from [pdfFile]. Returns an empty list if none exist or the file is malformed. */
    fun parse(pdfFile: File): List<PdfOutlineEntry> {
        if (!pdfFile.isFile || pdfFile.length() <= 0L) return emptyList()
        return try {
            FileSource(pdfFile).use { source ->
                ParserSession(source).parseOutlines()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Parses `/Outlines` from raw PDF [bytes]. Returns an empty list on malformed input. */
    fun parse(bytes: ByteArray): List<PdfOutlineEntry> {
        if (bytes.isEmpty()) return emptyList()
        return try {
            ByteArraySource(bytes).use { source ->
                ParserSession(source).parseOutlines()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Best-effort extraction of `/Info` `/Title` and `/Author` from [pdfFile]. */
    fun parseInfo(pdfFile: File): PdfDocumentInfo {
        if (!pdfFile.isFile || pdfFile.length() <= 0L) return PdfDocumentInfo()
        return try {
            FileSource(pdfFile).use { source ->
                ParserSession(source).parseInfo()
            }
        } catch (_: Exception) {
            PdfDocumentInfo()
        }
    }

    private interface RandomSource : Closeable {
        val length: Long
        fun read(offset: Long, count: Int): ByteArray
    }

    private class FileSource(file: File) : RandomSource {
        private val raf = RandomAccessFile(file, "r")
        override val length: Long = raf.length()

        override fun read(offset: Long, count: Int): ByteArray {
            if (offset < 0L || offset >= length || count <= 0) return ByteArray(0)
            val toRead = minOf(count.toLong(), length - offset).toInt()
            val buf = ByteArray(toRead)
            raf.seek(offset)
            var total = 0
            while (total < toRead) {
                val n = raf.read(buf, total, toRead - total)
                if (n <= 0) break
                total += n
            }
            return if (total == toRead) buf else buf.copyOf(total)
        }

        override fun close() = raf.close()
    }

    private class ByteArraySource(private val data: ByteArray) : RandomSource {
        override val length: Long = data.size.toLong()

        override fun read(offset: Long, count: Int): ByteArray {
            if (offset < 0L || offset >= length || count <= 0) return ByteArray(0)
            val start = offset.toInt()
            val end = minOf(data.size, start + count)
            return data.copyOfRange(start, end)
        }

        override fun close() {}
    }

    private sealed interface XrefTarget {
        data class Uncompressed(val offset: Long) : XrefTarget
        data class Compressed(val streamObjNum: Int, val indexInStream: Int) : XrefTarget
    }

    private sealed interface PdfVal {
        data class Dict(val map: Map<String, PdfVal>) : PdfVal
        data class Arr(val items: List<PdfVal>) : PdfVal
        data class Ref(val objNum: Int, val gen: Int) : PdfVal
        data class Name(val value: String) : PdfVal
        data class Str(val bytes: ByteArray) : PdfVal
        data class Num(val value: Double) : PdfVal {
            val asInt: Int get() = value.toInt()
            val asLong: Long get() = value.toLong()
        }
        data class Bool(val value: Boolean) : PdfVal
        data object Null : PdfVal
    }

    private data class ObjWithStream(
        val value: PdfVal,
        val streamBytes: ByteArray?,
    )

    private class ParserSession(private val source: RandomSource) {
        private val xref = HashMap<Int, XrefTarget>()
        private var rootRef: PdfVal.Ref? = null
        private var infoRef: PdfVal.Ref? = null
        private val objectCache = HashMap<Int, PdfVal>()
        private val objStmCache = LinkedHashMap<Int, Map<Int, ByteArray>>()
        private var pageObjToIndex: Map<Int, Int>? = null
        private var namedDests: Map<String, PdfVal>? = null
        private var xrefLoaded = false

        fun parseOutlines(): List<PdfOutlineEntry> {
            ensureXrefLoaded()
            val root = resolveDict(rootRef ?: return emptyList()) ?: return emptyList()
            val outlinesDict = resolveDict(root["Outlines"]) ?: return emptyList()
            val firstRef = outlinesDict["First"] ?: return emptyList()

            val pagesMap = buildPageIndexMap(root)
            if (pagesMap.isEmpty()) return emptyList()
            pageObjToIndex = pagesMap

            val visited = HashSet<Int>()
            val counter = IntArray(1)
            return walkOutlineSiblings(firstRef, level = 0, visited = visited, counter = counter)
        }

        fun parseInfo(): PdfDocumentInfo {
            ensureXrefLoaded()
            val infoDict = resolveDict(infoRef) ?: return PdfDocumentInfo()
            val title = (resolve(infoDict["Title"]) as? PdfVal.Str)?.let { decodePdfString(it.bytes) }
                ?.trim()?.takeIf { it.isNotEmpty() }
            val author = (resolve(infoDict["Author"]) as? PdfVal.Str)?.let { decodePdfString(it.bytes) }
                ?.trim()?.takeIf { it.isNotEmpty() }
            return PdfDocumentInfo(title = realName(title), author = realName(author))
        }

        private fun ensureXrefLoaded() {
            if (xrefLoaded) return
            xrefLoaded = true
            val startXref = findStartXref()
            if (startXref != null && startXref in 0L until source.length) {
                loadXrefChain(startXref)
            }
            if (rootRef == null || xref.isEmpty()) {
                fallbackScan()
            }
        }

        private fun findStartXref(): Long? {
            val tailLen = minOf(source.length, TAIL_READ_BYTES.toLong()).toInt()
            val tailStart = source.length - tailLen
            val tail = String(source.read(tailStart, tailLen), Charsets.ISO_8859_1)
            val idx = tail.lastIndexOf("startxref")
            if (idx < 0) return null
            var pos = idx + "startxref".length
            while (pos < tail.length && isPdfWhitespace(tail[pos].code)) pos++
            val numStart = pos
            while (pos < tail.length && tail[pos] in '0'..'9') pos++
            if (pos == numStart) return null
            return tail.substring(numStart, pos).toLongOrNull()
        }

        private fun loadXrefChain(initialOffset: Long) {
            val visitedOffsets = HashSet<Long>()
            var offset: Long? = initialOffset
            var sections = 0
            while (offset != null && sections < MAX_XREF_SECTIONS) {
                if (offset < 0L || offset >= source.length || !visitedOffsets.add(offset)) break
                sections++
                val header = source.read(offset, 64)
                val trimmed = skipLeadingWhitespace(header)
                val isClassicXref = trimmed.startsWithAscii("xref")
                offset = if (isClassicXref) {
                    parseClassicXrefSection(offset)
                } else {
                    parseXrefStreamSection(offset)
                }
            }
        }

        private fun parseClassicXrefSection(offset: Long): Long? {
            // Read bounded chunk covering xref table + trailer; expand up to MAX_STREAM_READ_BYTES if needed.
            var chunkSize = 256 * 1024
            var bytes = source.read(offset, chunkSize)
            var text = String(bytes, Charsets.ISO_8859_1)
            while (!text.contains("trailer") && chunkSize < MAX_STREAM_READ_BYTES && offset + chunkSize < source.length) {
                chunkSize = minOf(chunkSize * 2, MAX_STREAM_READ_BYTES)
                bytes = source.read(offset, chunkSize)
                text = String(bytes, Charsets.ISO_8859_1)
            }
            val trailerIdx = text.indexOf("trailer")
            val tablePart = if (trailerIdx >= 0) text.substring(0, trailerIdx) else text
            val lines = tablePart.split('\n', '\r')
            var i = 0
            while (i < lines.size && !lines[i].trim().startsWith("xref")) i++
            i++
            var currentObj = -1
            var remaining = 0
            while (i < lines.size && xref.size < MAX_XREF_ENTRIES) {
                val line = lines[i++].trim()
                if (line.isEmpty()) continue
                if (remaining <= 0) {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 2) {
                        val startObj = parts[0].toIntOrNull()
                        val count = parts[1].toIntOrNull()
                        if (startObj != null && count != null && count >= 0) {
                            currentObj = startObj
                            remaining = minOf(count, MAX_XREF_ENTRIES - xref.size)
                        }
                    }
                } else {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val entryOffset = parts[0].toLongOrNull()
                        val inUse = parts[2] == "n"
                        if (inUse && entryOffset != null && entryOffset > 0L) {
                            xref.putIfAbsent(currentObj, XrefTarget.Uncompressed(entryOffset))
                        }
                    }
                    currentObj++
                    remaining--
                }
            }

            if (trailerIdx < 0) return null
            val trailerDict = Tokenizer(bytes, trailerIdx + "trailer".length).readValue() as? PdfVal.Dict
                ?: return null
            if (rootRef == null) rootRef = trailerDict.map["Root"] as? PdfVal.Ref
            if (infoRef == null) infoRef = trailerDict.map["Info"] as? PdfVal.Ref

            // Hybrid PDFs may also carry /XRefStm inside trailer.
            val xrefStmOffset = (trailerDict.map["XRefStm"] as? PdfVal.Num)?.asLong
            if (xrefStmOffset != null && xrefStmOffset in 0L until source.length) {
                parseXrefStreamSection(xrefStmOffset)
            }
            return (trailerDict.map["Prev"] as? PdfVal.Num)?.asLong
        }

        private fun parseXrefStreamSection(offset: Long): Long? {
            val parsed = readIndirectObjectWithStream(offset) ?: return null
            val dict = parsed.value as? PdfVal.Dict ?: return null
            if ((dict.map["Type"] as? PdfVal.Name)?.value != "XRef") return null

            if (rootRef == null) rootRef = dict.map["Root"] as? PdfVal.Ref
            if (infoRef == null) infoRef = dict.map["Info"] as? PdfVal.Ref

            val wArr = (dict.map["W"] as? PdfVal.Arr)?.items ?: return (dict.map["Prev"] as? PdfVal.Num)?.asLong
            if (wArr.size < 3) return (dict.map["Prev"] as? PdfVal.Num)?.asLong
            val w0 = (wArr[0] as? PdfVal.Num)?.asInt ?: 0
            val w1 = (wArr[1] as? PdfVal.Num)?.asInt ?: 0
            val w2 = (wArr[2] as? PdfVal.Num)?.asInt ?: 0
            val entryWidth = w0 + w1 + w2
            if (entryWidth <= 0 || entryWidth > 24) return (dict.map["Prev"] as? PdfVal.Num)?.asLong

            val rawStream = parsed.streamBytes ?: return (dict.map["Prev"] as? PdfVal.Num)?.asLong
            val decoded = decodeStream(rawStream, dict) ?: return (dict.map["Prev"] as? PdfVal.Num)?.asLong

            val sizeVal = (dict.map["Size"] as? PdfVal.Num)?.asInt ?: 0
            val indexRanges = mutableListOf<Pair<Int, Int>>()
            val indexArr = (dict.map["Index"] as? PdfVal.Arr)?.items
            if (indexArr != null && indexArr.size >= 2) {
                var k = 0
                while (k + 1 < indexArr.size) {
                    val startObj = (indexArr[k] as? PdfVal.Num)?.asInt ?: break
                    val count = (indexArr[k + 1] as? PdfVal.Num)?.asInt ?: break
                    if (count > 0) indexRanges.add(startObj to count)
                    k += 2
                }
            } else if (sizeVal > 0) {
                indexRanges.add(0 to sizeVal)
            }

            var pos = 0
            for ((startObj, count) in indexRanges) {
                for (i in 0 until count) {
                    if (pos + entryWidth > decoded.size || xref.size >= MAX_XREF_ENTRIES) break
                    val type = if (w0 == 0) 1L else readBigEndianUInt(decoded, pos, w0)
                    val field2 = readBigEndianUInt(decoded, pos + w0, w1)
                    val field3 = readBigEndianUInt(decoded, pos + w0 + w1, w2)
                    pos += entryWidth
                    val objNum = startObj + i
                    when (type) {
                        1L -> if (field2 > 0L) xref.putIfAbsent(objNum, XrefTarget.Uncompressed(field2))
                        2L -> xref.putIfAbsent(objNum, XrefTarget.Compressed(field2.toInt(), field3.toInt()))
                    }
                }
            }
            return (dict.map["Prev"] as? PdfVal.Num)?.asLong
        }

        private fun fallbackScan() {
            if (source.length > MAX_FALLBACK_SCAN_BYTES) return
            val all = source.read(0L, source.length.toInt())
            val text = String(all, Charsets.ISO_8859_1)
            val objRegex = Regex("""(?:^|[\r\n])(\d{1,7})\s+(\d{1,5})\s+obj\b""")
            for (match in objRegex.findAll(text)) {
                if (xref.size >= MAX_XREF_ENTRIES) break
                val objNum = match.groupValues[1].toIntOrNull() ?: continue
                val startOffset = match.range.first.toLong()
                val adjusted = if (text[match.range.first] == '\n' || text[match.range.first] == '\r') {
                    startOffset + 1L
                } else {
                    startOffset
                }
                xref.putIfAbsent(objNum, XrefTarget.Uncompressed(adjusted))
            }
            if (rootRef == null) {
                val rootMatch = Regex("""/Root\s+(\d+)\s+(\d+)\s+R""").findAll(text).lastOrNull()
                if (rootMatch != null) {
                    val obj = rootMatch.groupValues[1].toIntOrNull()
                    val gen = rootMatch.groupValues[2].toIntOrNull()
                    if (obj != null && gen != null) rootRef = PdfVal.Ref(obj, gen)
                }
            }
            if (infoRef == null) {
                val infoMatch = Regex("""/Info\s+(\d+)\s+(\d+)\s+R""").findAll(text).lastOrNull()
                if (infoMatch != null) {
                    val obj = infoMatch.groupValues[1].toIntOrNull()
                    val gen = infoMatch.groupValues[2].toIntOrNull()
                    if (obj != null && gen != null) infoRef = PdfVal.Ref(obj, gen)
                }
            }
        }

        private fun resolve(value: PdfVal?, depth: Int = 0): PdfVal? {
            if (value == null || depth > MAX_DEPTH) return null
            if (value !is PdfVal.Ref) return value
            val cached = objectCache[value.objNum]
            if (cached != null) return cached
            val loaded = loadObject(value.objNum) ?: return null
            objectCache[value.objNum] = loaded
            return if (loaded is PdfVal.Ref) resolve(loaded, depth + 1) else loaded
        }

        private fun resolveDict(value: PdfVal?): Map<String, PdfVal>? =
            (resolve(value) as? PdfVal.Dict)?.map

        private fun loadObject(objNum: Int): PdfVal? {
            val target = xref[objNum] ?: return null
            return when (target) {
                is XrefTarget.Uncompressed -> readIndirectObject(target.offset)
                is XrefTarget.Compressed -> loadCompressedObject(target.streamObjNum, objNum)
            }
        }

        private fun readIndirectObject(offset: Long): PdfVal? {
            val buf = source.read(offset, MAX_OBJECT_WINDOW_BYTES)
            if (buf.isEmpty()) return null
            val tokenizer = Tokenizer(buf, 0)
            // Expect: <objNum> <gen> obj <value>
            tokenizer.readValue() ?: return null
            tokenizer.readValue() ?: return null
            if (!tokenizer.expectKeyword("obj")) return null
            return tokenizer.readValue()
        }

        private fun readIndirectObjectWithStream(offset: Long): ObjWithStream? {
            val headerBuf = source.read(offset, 64 * 1024)
            if (headerBuf.isEmpty()) return null
            val tokenizer = Tokenizer(headerBuf, 0)
            tokenizer.readValue() ?: return null
            tokenizer.readValue() ?: return null
            if (!tokenizer.expectKeyword("obj")) return null
            val value = tokenizer.readValue() ?: return null
            val dict = value as? PdfVal.Dict ?: return ObjWithStream(value, null)

            if (!tokenizer.expectKeyword("stream")) return ObjWithStream(value, null)
            var streamRelStart = tokenizer.position
            if (streamRelStart < headerBuf.size && headerBuf[streamRelStart].toInt() == '\r'.code) {
                streamRelStart++
                if (streamRelStart < headerBuf.size && headerBuf[streamRelStart].toInt() == '\n'.code) {
                    streamRelStart++
                }
            } else if (streamRelStart < headerBuf.size && headerBuf[streamRelStart].toInt() == '\n'.code) {
                streamRelStart++
            }
            val streamAbsStart = offset + streamRelStart
            val declaredLength = (resolve(dict.map["Length"]) as? PdfVal.Num)?.asInt
            val streamBytes = if (declaredLength != null && declaredLength in 0..MAX_STREAM_READ_BYTES) {
                source.read(streamAbsStart, declaredLength)
            } else {
                val window = source.read(streamAbsStart, minOf(MAX_STREAM_READ_BYTES, 512 * 1024))
                val endIdx = indexOfAscii(window, "endstream")
                if (endIdx >= 0) trimTrailingLineBreak(window, endIdx) else null
            }
            return ObjWithStream(value, streamBytes)
        }

        private fun loadCompressedObject(streamObjNum: Int, targetObjNum: Int): PdfVal? {
            val map = objStmCache[streamObjNum] ?: run {
                val target = xref[streamObjNum] as? XrefTarget.Uncompressed ?: return null
                val obj = readIndirectObjectWithStream(target.offset) ?: return null
                val dict = obj.value as? PdfVal.Dict ?: return null
                val n = (dict.map["N"] as? PdfVal.Num)?.asInt ?: return null
                val first = (dict.map["First"] as? PdfVal.Num)?.asInt ?: return null
                if (n <= 0 || n > MAX_XREF_ENTRIES || first < 0) return null
                val raw = obj.streamBytes ?: return null
                val decoded = decodeStream(raw, dict) ?: return null
                if (first > decoded.size) return null

                val headerTok = Tokenizer(decoded, 0)
                val entries = ArrayList<Pair<Int, Int>>(n)
                for (i in 0 until n) {
                    val oNum = (headerTok.readValue() as? PdfVal.Num)?.asInt ?: break
                    val relOff = (headerTok.readValue() as? PdfVal.Num)?.asInt ?: break
                    entries.add(oNum to relOff)
                }
                val slices = HashMap<Int, ByteArray>(entries.size)
                for (i in entries.indices) {
                    val (oNum, relOff) = entries[i]
                    val start = first + relOff
                    val end = if (i + 1 < entries.size) first + entries[i + 1].second else decoded.size
                    if (start in 0..decoded.size && end in start..decoded.size) {
                        slices[oNum] = decoded.copyOfRange(start, end)
                    }
                }
                if (objStmCache.size >= MAX_OBJ_STM_CACHE) {
                    val oldest = objStmCache.keys.firstOrNull()
                    if (oldest != null) objStmCache.remove(oldest)
                }
                objStmCache[streamObjNum] = slices
                slices
            }
            val slice = map[targetObjNum] ?: return null
            return Tokenizer(slice, 0).readValue()
        }

        private fun buildPageIndexMap(root: Map<String, PdfVal>): Map<Int, Int> {
            val pagesRef = root["Pages"] ?: return emptyMap()
            val result = LinkedHashMap<Int, Int>()
            val visited = HashSet<Int>()

            fun walk(nodeVal: PdfVal, depth: Int) {
                if (depth > MAX_DEPTH || result.size >= MAX_PAGES) return
                val ref = nodeVal as? PdfVal.Ref
                if (ref != null && !visited.add(ref.objNum)) return
                val dict = resolveDict(nodeVal) ?: return
                val type = (dict["Type"] as? PdfVal.Name)?.value
                val kids = (resolve(dict["Kids"]) as? PdfVal.Arr)?.items
                if (type == "Page" || (type != "Pages" && kids == null)) {
                    if (ref != null) {
                        result[ref.objNum] = result.size
                    }
                    return
                }
                if (kids != null) {
                    for (kid in kids) {
                        walk(kid, depth + 1)
                    }
                }
            }

            walk(pagesRef, 0)
            return result
        }

        private fun walkOutlineSiblings(
            firstNode: PdfVal,
            level: Int,
            visited: HashSet<Int>,
            counter: IntArray,
        ): List<PdfOutlineEntry> {
            if (level > MAX_OUTLINE_DEPTH || counter[0] >= MAX_OUTLINE_ENTRIES) return emptyList()
            val entries = ArrayList<PdfOutlineEntry>()
            var current: PdfVal? = firstNode
            while (current != null && counter[0] < MAX_OUTLINE_ENTRIES) {
                val ref = current as? PdfVal.Ref
                if (ref != null && !visited.add(ref.objNum)) break
                val dict = resolveDict(current) ?: break
                counter[0]++

                val title = (resolve(dict["Title"]) as? PdfVal.Str)?.let { decodePdfString(it.bytes) }
                    ?.replace(Regex("""[\r\n\t]+"""), " ")
                    ?.trim()
                    .orEmpty()

                val children = dict["First"]?.let { firstChild ->
                    walkOutlineSiblings(firstChild, level + 1, visited, counter)
                }.orEmpty()

                val resolvedPage = resolveOutlinePageIndex(dict)
                val effectivePage = resolvedPage ?: children.firstOrNull()?.pageIndex
                if (title.isNotEmpty() && effectivePage != null && effectivePage >= 0) {
                    entries.add(
                        PdfOutlineEntry(
                            title = title,
                            pageIndex = effectivePage,
                            level = level,
                            children = children,
                        ),
                    )
                } else if (children.isNotEmpty()) {
                    entries.addAll(children)
                }

                current = dict["Next"]
            }
            return entries
        }

        private fun resolveOutlinePageIndex(itemDict: Map<String, PdfVal>): Int? {
            itemDict["Dest"]?.let { dest ->
                resolveDestination(dest)?.let { return it }
            }
            val action = resolveDict(itemDict["A"]) ?: return null
            val actionType = (action["S"] as? PdfVal.Name)?.value
            if (actionType == "GoTo" || actionType == null) {
                action["D"]?.let { dest ->
                    resolveDestination(dest)?.let { return it }
                }
            }
            return null
        }

        private fun resolveDestination(destVal: PdfVal, depth: Int = 0): Int? {
            if (depth > 6) return null
            return when (val resolved = resolve(destVal)) {
                is PdfVal.Arr -> {
                    val first = resolved.items.firstOrNull() ?: return null
                    when (first) {
                        is PdfVal.Ref -> pageObjToIndex?.get(first.objNum)
                        is PdfVal.Num -> first.asInt.takeIf { it >= 0 && it < (pageObjToIndex?.size ?: 0) }
                        else -> null
                    }
                }
                is PdfVal.Dict -> resolved.map["D"]?.let { resolveDestination(it, depth + 1) }
                is PdfVal.Str -> lookupNamedDest(decodePdfString(resolved.bytes))?.let {
                    resolveDestination(it, depth + 1)
                }
                is PdfVal.Name -> lookupNamedDest(resolved.value)?.let {
                    resolveDestination(it, depth + 1)
                }
                else -> null
            }
        }

        private fun lookupNamedDest(name: String): PdfVal? {
            val map = namedDests ?: buildNamedDests().also { namedDests = it }
            return map[name]
        }

        private fun buildNamedDests(): Map<String, PdfVal> {
            val root = resolveDict(rootRef) ?: return emptyMap()
            val out = HashMap<String, PdfVal>()

            // PDF 1.1 /Dests dictionary on Catalog
            val legacyDests = resolveDict(root["Dests"])
            if (legacyDests != null) {
                for ((k, v) in legacyDests) {
                    if (out.size >= MAX_OUTLINE_ENTRIES * 2) break
                    out[k] = v
                }
            }

            // PDF 1.2+ /Names -> /Dests name tree
            val namesDict = resolveDict(root["Names"])
            val destsTree = namesDict?.get("Dests")
            if (destsTree != null) {
                val visited = HashSet<Int>()
                fun walkNameTree(node: PdfVal, depth: Int) {
                    if (depth > MAX_DEPTH || out.size >= MAX_OUTLINE_ENTRIES * 4) return
                    val ref = node as? PdfVal.Ref
                    if (ref != null && !visited.add(ref.objNum)) return
                    val dict = resolveDict(node) ?: return
                    val pairs = (resolve(dict["Names"]) as? PdfVal.Arr)?.items
                    if (pairs != null) {
                        var i = 0
                        while (i + 1 < pairs.size && out.size < MAX_OUTLINE_ENTRIES * 4) {
                            val key = (resolve(pairs[i]) as? PdfVal.Str)?.let { decodePdfString(it.bytes) }
                            if (key != null) out[key] = pairs[i + 1]
                            i += 2
                        }
                    }
                    val kids = (resolve(dict["Kids"]) as? PdfVal.Arr)?.items
                    if (kids != null) {
                        for (kid in kids) walkNameTree(kid, depth + 1)
                    }
                }
                walkNameTree(destsTree, 0)
            }
            return out
        }

        private fun decodeStream(raw: ByteArray, dict: PdfVal.Dict): ByteArray? {
            val filterVal = resolve(dict.map["Filter"])
            val filters = when (filterVal) {
                is PdfVal.Name -> listOf(filterVal.value)
                is PdfVal.Arr -> filterVal.items.mapNotNull { (resolve(it) as? PdfVal.Name)?.value }
                else -> emptyList()
            }
            if (filters.isEmpty()) return raw
            if (filters.size != 1 || filters[0] != "FlateDecode") return null
            val inflated = inflateBounded(raw) ?: return null

            val parms = resolveDict(dict.map["DecodeParms"]) ?: return inflated
            val predictor = (parms["Predictor"] as? PdfVal.Num)?.asInt ?: 1
            if (predictor <= 1) return inflated
            val columns = (parms["Columns"] as? PdfVal.Num)?.asInt ?: 1
            val colors = (parms["Colors"] as? PdfVal.Num)?.asInt ?: 1
            val bpc = (parms["BitsPerComponent"] as? PdfVal.Num)?.asInt ?: 8
            if (predictor >= 10 && bpc == 8 && colors == 1 && columns > 0) {
                return undoPngPredictor(inflated, columns)
            }
            return null
        }

        private fun inflateBounded(compressed: ByteArray): ByteArray? {
            val inflater = Inflater()
            return try {
                inflater.setInput(compressed)
                val out = ByteArrayOutputStream(minOf(compressed.size * 2, 64 * 1024))
                val buf = ByteArray(8192)
                var total = 0
                while (!inflater.finished()) {
                    val n = inflater.inflate(buf)
                    if (n == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        total += n
                        if (total > MAX_INFLATE_BYTES) return null
                        out.write(buf, 0, n)
                    }
                }
                out.toByteArray()
            } catch (_: Exception) {
                null
            } finally {
                inflater.end()
            }
        }

        private fun undoPngPredictor(data: ByteArray, columns: Int): ByteArray? {
            val rowStride = columns + 1
            if (rowStride <= 1 || data.size % rowStride != 0) return null
            val rows = data.size / rowStride
            val out = ByteArray(rows * columns)
            var inPos = 0
            var outPos = 0
            for (r in 0 until rows) {
                val filter = data[inPos++].toInt() and 0xFF
                for (c in 0 until columns) {
                    val raw = data[inPos++].toInt() and 0xFF
                    val left = if (c > 0) out[outPos - 1].toInt() and 0xFF else 0
                    val up = if (r > 0) out[outPos - columns].toInt() and 0xFF else 0
                    val upLeft = if (r > 0 && c > 0) out[outPos - columns - 1].toInt() and 0xFF else 0
                    val value = when (filter) {
                        0 -> raw
                        1 -> (raw + left) and 0xFF
                        2 -> (raw + up) and 0xFF
                        3 -> (raw + ((left + up) ushr 1)) and 0xFF
                        4 -> (raw + paethPredictor(left, up, upLeft)) and 0xFF
                        else -> return null
                    }
                    out[outPos++] = value.toByte()
                }
            }
            return out
        }

        private fun paethPredictor(a: Int, b: Int, c: Int): Int {
            val p = a + b - c
            val pa = abs(p - a)
            val pb = abs(p - b)
            val pc = abs(p - c)
            return when {
                pa <= pb && pa <= pc -> a
                pb <= pc -> b
                else -> c
            }
        }
    }

    private class Tokenizer(private val bytes: ByteArray, startPos: Int) {
        var position: Int = startPos
            private set

        fun readValue(depth: Int = 0): PdfVal? {
            if (depth > MAX_DEPTH) return null
            skipWhitespaceAndComments()
            if (position >= bytes.size) return null
            val b = bytes[position].toInt() and 0xFF
            return when {
                b == '<'.code && peek(1) == '<'.code -> readDict(depth)
                b == '<'.code -> readHexString()
                b == '('.code -> readLiteralString()
                b == '['.code -> readArray(depth)
                b == '/'.code -> readName()
                b == '+'.code || b == '-'.code || b == '.'.code || b in '0'.code..'9'.code -> readNumberOrRef()
                else -> {
                    val word = readWord()
                    when (word) {
                        "true" -> PdfVal.Bool(true)
                        "false" -> PdfVal.Bool(false)
                        "null" -> PdfVal.Null
                        else -> null
                    }
                }
            }
        }

        fun expectKeyword(expected: String): Boolean {
            skipWhitespaceAndComments()
            val saved = position
            val word = readWord()
            if (word == expected) return true
            position = saved
            return false
        }

        private fun readDict(depth: Int): PdfVal.Dict {
            position += 2 // skip <<
            val map = LinkedHashMap<String, PdfVal>()
            var entries = 0
            while (entries < 4096) {
                skipWhitespaceAndComments()
                if (position >= bytes.size) break
                if (bytes[position].toInt() == '>'.code && peek(1) == '>'.code) {
                    position += 2
                    break
                }
                val key = readValue(depth + 1) as? PdfVal.Name ?: break
                val value = readValue(depth + 1) ?: break
                map[key.value] = value
                entries++
            }
            return PdfVal.Dict(map)
        }

        private fun readArray(depth: Int): PdfVal.Arr {
            position++ // skip [
            val items = ArrayList<PdfVal>()
            while (items.size < 16_384) {
                skipWhitespaceAndComments()
                if (position >= bytes.size) break
                if (bytes[position].toInt() == ']'.code) {
                    position++
                    break
                }
                val item = readValue(depth + 1) ?: break
                items.add(item)
            }
            return PdfVal.Arr(items)
        }

        private fun readName(): PdfVal.Name {
            position++ // skip /
            val out = StringBuilder()
            while (position < bytes.size) {
                val c = bytes[position].toInt() and 0xFF
                if (isPdfWhitespace(c) || isPdfDelimiter(c)) break
                if (c == '#'.code && position + 2 < bytes.size) {
                    val h1 = hexDigit(bytes[position + 1].toInt() and 0xFF)
                    val h2 = hexDigit(bytes[position + 2].toInt() and 0xFF)
                    if (h1 >= 0 && h2 >= 0) {
                        out.append(((h1 shl 4) or h2).toChar())
                        position += 3
                        continue
                    }
                }
                out.append(c.toChar())
                position++
            }
            return PdfVal.Name(out.toString())
        }

        private fun readHexString(): PdfVal.Str {
            position++ // skip <
            val out = ByteArrayOutputStream()
            var high = -1
            while (position < bytes.size) {
                val c = bytes[position++].toInt() and 0xFF
                if (c == '>'.code) break
                val digit = hexDigit(c)
                if (digit < 0) continue
                if (high < 0) {
                    high = digit
                } else {
                    out.write((high shl 4) or digit)
                    high = -1
                }
            }
            if (high >= 0) {
                out.write(high shl 4)
            }
            return PdfVal.Str(out.toByteArray())
        }

        private fun readLiteralString(): PdfVal.Str {
            position++ // skip (
            val out = ByteArrayOutputStream()
            var parenDepth = 1
            while (position < bytes.size && parenDepth > 0) {
                val c = bytes[position++].toInt() and 0xFF
                when (c) {
                    '('.code -> {
                        parenDepth++
                        out.write(c)
                    }
                    ')'.code -> {
                        parenDepth--
                        if (parenDepth > 0) out.write(c)
                    }
                    '\\'.code -> {
                        if (position >= bytes.size) break
                        val next = bytes[position++].toInt() and 0xFF
                        when (next) {
                            'n'.code -> out.write('\n'.code)
                            'r'.code -> out.write('\r'.code)
                            't'.code -> out.write('\t'.code)
                            'b'.code -> out.write('\b'.code)
                            'f'.code -> out.write(0x0C)
                            '('.code, ')'.code, '\\'.code -> out.write(next)
                            '\r'.code -> {
                                if (position < bytes.size && bytes[position].toInt() == '\n'.code) position++
                            }
                            '\n'.code -> {}
                            in '0'.code..'7'.code -> {
                                var octal = next - '0'.code
                                var digits = 1
                                while (digits < 3 && position < bytes.size) {
                                    val d = bytes[position].toInt() and 0xFF
                                    if (d in '0'.code..'7'.code) {
                                        octal = (octal shl 3) or (d - '0'.code)
                                        position++
                                        digits++
                                    } else {
                                        break
                                    }
                                }
                                out.write(octal and 0xFF)
                            }
                            else -> out.write(next)
                        }
                    }
                    else -> out.write(c)
                }
            }
            return PdfVal.Str(out.toByteArray())
        }

        private fun readNumberOrRef(): PdfVal? {
            val start = position
            val firstToken = readWord()
            val num = firstToken.toDoubleOrNull() ?: run {
                position = start
                return null
            }
            // Check for indirect reference: <int> <int> R
            val intObj = firstToken.toIntOrNull()
            if (intObj != null && intObj >= 0) {
                val afterFirst = position
                skipWhitespaceAndComments()
                val secondToken = readWord()
                val gen = secondToken.toIntOrNull()
                if (gen != null && gen >= 0) {
                    skipWhitespaceAndComments()
                    val thirdToken = readWord()
                    if (thirdToken == "R") {
                        return PdfVal.Ref(intObj, gen)
                    }
                }
                position = afterFirst
            }
            return PdfVal.Num(num)
        }

        private fun readWord(): String {
            val start = position
            while (position < bytes.size) {
                val c = bytes[position].toInt() and 0xFF
                if (isPdfWhitespace(c) || isPdfDelimiter(c)) break
                position++
            }
            return String(bytes, start, position - start, Charsets.ISO_8859_1)
        }

        private fun skipWhitespaceAndComments() {
            while (position < bytes.size) {
                val c = bytes[position].toInt() and 0xFF
                when {
                    isPdfWhitespace(c) -> position++
                    c == '%'.code -> {
                        while (position < bytes.size) {
                            val ch = bytes[position++].toInt() and 0xFF
                            if (ch == '\n'.code || ch == '\r'.code) break
                        }
                    }
                    else -> return
                }
            }
        }

        private fun peek(delta: Int): Int =
            if (position + delta < bytes.size) bytes[position + delta].toInt() and 0xFF else -1
    }

    /** Decodes a PDF string payload (UTF-16BE BOM, UTF-8 BOM, or PDFDocEncoding). */
    internal fun decodePdfString(bytes: ByteArray): String {
        if (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFE && (bytes[1].toInt() and 0xFF) == 0xFF) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xEF &&
            (bytes[1].toInt() and 0xFF) == 0xBB &&
            (bytes[2].toInt() and 0xFF) == 0xBF
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val out = StringBuilder(bytes.size)
        for (raw in bytes) {
            val b = raw.toInt() and 0xFF
            out.append(
                if (b in 0x80..0x9F) PDF_DOC_ENCODING_80_9F[b - 0x80] else b.toChar(),
            )
        }
        return out.toString()
    }

    private val PDF_DOC_ENCODING_80_9F = charArrayOf(
        '\u2022', '\u2020', '\u2021', '\u2026', '\u2014', '\u2013', '\u0192', '\u2044',
        '\u2039', '\u203A', '\u2212', '\u2030', '\u201E', '\u201C', '\u201D', '\u2018',
        '\u2019', '\u201A', '\u2122', '\uFB01', '\uFB02', '\u0141', '\u0152', '\u0160',
        '\u0178', '\u017D', '\u0131', '\u0142', '\u0153', '\u0161', '\u017E', '\uFFFD',
    )

    private fun readBigEndianUInt(data: ByteArray, offset: Int, width: Int): Long {
        var value = 0L
        for (i in 0 until width) {
            value = (value shl 8) or (data[offset + i].toInt() and 0xFF).toLong()
        }
        return value
    }

    private fun isPdfWhitespace(c: Int): Boolean =
        c == 0x00 || c == 0x09 || c == 0x0A || c == 0x0C || c == 0x0D || c == 0x20

    private fun isPdfDelimiter(c: Int): Boolean =
        c == '('.code || c == ')'.code || c == '<'.code || c == '>'.code ||
            c == '['.code || c == ']'.code || c == '{'.code || c == '}'.code ||
            c == '/'.code || c == '%'.code

    private fun hexDigit(c: Int): Int = when (c) {
        in '0'.code..'9'.code -> c - '0'.code
        in 'a'.code..'f'.code -> c - 'a'.code + 10
        in 'A'.code..'F'.code -> c - 'A'.code + 10
        else -> -1
    }

    private fun skipLeadingWhitespace(bytes: ByteArray): ByteArray {
        var i = 0
        while (i < bytes.size && isPdfWhitespace(bytes[i].toInt() and 0xFF)) i++
        return if (i == 0) bytes else bytes.copyOfRange(i, bytes.size)
    }

    private fun ByteArray.startsWithAscii(prefix: String): Boolean {
        if (size < prefix.length) return false
        for (i in prefix.indices) {
            if ((this[i].toInt() and 0xFF) != prefix[i].code) return false
        }
        return true
    }

    private fun indexOfAscii(haystack: ByteArray, needle: String): Int {
        val nLen = needle.length
        if (nLen == 0 || haystack.size < nLen) return -1
        outer@ for (i in 0..(haystack.size - nLen)) {
            for (j in 0 until nLen) {
                if ((haystack[i + j].toInt() and 0xFF) != needle[j].code) continue@outer
            }
            return i
        }
        return -1
    }

    private fun trimTrailingLineBreak(data: ByteArray, end: Int): ByteArray {
        var len = end
        if (len > 0 && data[len - 1].toInt() == '\n'.code) len--
        if (len > 0 && data[len - 1].toInt() == '\r'.code) len--
        return data.copyOf(len)
    }
}

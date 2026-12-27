package app.honmani.reader.data.ocr

import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.manga.MangaPageOcr
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the text in one picture, such as a screenshot shared to Honmani, with the models for
 * scanned books: they know horizontal and vertical lines, which screens mix. The models are opened
 * for the picture and closed again, since one picture is mostly all that is asked for.
 */
class PictureReader(
    private val modelStore: OcrModelStore,
    private val openSession: (File, Int) -> OnnxSession = { file, threads -> OnnxRuntime.openSession(file, threads) },
    private val threads: OcrThreads = OcrThreads(),
) {
    /** The Japanese text in [picture], in blocks of lines that belong together. */
    suspend fun read(picture: RgbImage): MangaPageOcr = withContext(Dispatchers.Default) {
        check(modelStore.checkInstalled()) { "The models for reading pictures are not installed" }
        // The models learned from paper: dark letters on white.
        val page = if (picture.isDark()) picture.inverted() else picture
        val sessions = ArrayList<OnnxSession>()
        try {
            fun open(model: OcrModelSpec, threads: Int) = openSession(modelStore.modelFile(model), threads).also { sessions += it }
            val detector = DeimLayoutDetector(open(OcrModelCatalog.layoutModel, threads.finding))
            val areas = slices(page.width, page.height)
                .flatMap { rows ->
                    detector.detect(if (rows.count() == page.height) page else page.crop(0, rows.first, page.width, rows.count()))
                        .filter { it.layoutClass.isTextLine && it.width > 0 && it.height > 0 }
                        .map { Found.of(it, rows, page.height) }
                }
                .let(::whole)
                .let(::onceEach)
            val recognizer = ParseqRecognizer(
                open(OcrModelCatalog.parseq30Model, threads.perLine),
                open(OcrModelCatalog.parseq50Model, threads.perLine),
                open(OcrModelCatalog.parseq100Model, threads.perLine),
            )
            val texts = areas.mapParallel(threads.linesAtOnce) { area ->
                val line = page.crop(area.x1, area.y1, area.width, area.height)
                recognizer.recognizeLine(if (line.isDark()) line.inverted() else line, area.predCharCount)
            }
            val lines = areas.zip(texts) { area, text ->
                OcrLine(text.trim(), area.layoutClass.classIndex, area.x1, area.y1, area.x2, area.y2, area.score)
            }
            MangaPageOcr(0, picture.width, picture.height, blocks(lines, picture.width, picture.height), MangaOcrSource.LOCAL_NDL_OCR)
        } finally {
            sessions.forEach { runCatching { it.close() } }
        }
    }

    companion object {
        /** A picture is looked at in pieces at most this much higher than wide: the model sees everything in one small square. */
        private const val SLICE = 2.4f

        /** How much of its width two pieces share, so a line cut by one is whole in the other. */
        private const val SHARED = 0.25f

        /** The rows of the pieces a very long picture (a scrolled screenshot) is read in; one piece for others. */
        internal fun slices(width: Int, height: Int): List<IntRange> {
            val size = (width * SLICE).toInt()
            if (height <= size * 1.2f) return listOf(0 until height)
            val shared = (width * SHARED).toInt()
            val count = ceil((height - shared).toFloat() / (size - shared)).toInt()
            return List(count) { i ->
                // The last piece reaches the end and is as high as the others.
                val from = minOf(i * (size - shared), height - size)
                from until from + size
            }
        }

        /** A line found in a piece, in the whole picture's places; [cutAbove] and [cutBelow]: it runs over the piece's edge. */
        internal class Found(val line: LayoutDetection, val cutAbove: Boolean, val cutBelow: Boolean, val edge: Int) {
            companion object {
                fun of(line: LayoutDetection, rows: IntRange, height: Int): Found {
                    // The model sees the piece much smaller: one of its steps is several rows of the picture.
                    val edge = maxOf(EDGE, EDGE * rows.count() / MODEL_SIDE)
                    return Found(
                        line.copy(y1 = line.y1 + rows.first, y2 = line.y2 + rows.first),
                        cutAbove = rows.first > 0 && line.y1 <= edge,
                        cutBelow = rows.last < height - 1 && line.y2 >= rows.count() - edge,
                        edge = edge,
                    )
                }
            }
        }

        /**
         * The lines of all pieces, from the top down. What an edge cuts is mostly whole in the next piece and left out;
         * a column longer than two pieces share is cut in both, and its parts are joined.
         */
        internal fun whole(found: List<Found>): List<LayoutDetection> {
            val (cut, whole) = found.partition { it.cutAbove || it.cutBelow }
            val columns = ArrayList<Found>()
            for (part in cut.sortedBy { it.line.y1 }) {
                if (whole.any { covers(it.line, part.line) }) continue
                val above = columns.indexOfFirst { part.cutAbove && it.cutBelow && goesOn(it.line, part.line, part.edge) }
                if (above < 0) {
                    columns += part
                    continue
                }
                val start = columns[above].line
                val joined = start.copy(
                    x1 = minOf(start.x1, part.line.x1), x2 = maxOf(start.x2, part.line.x2), y2 = maxOf(start.y2, part.line.y2),
                    score = minOf(start.score, part.line.score),
                    // How many characters it has is no longer known: the model for long lines reads short ones too.
                    predCharCount = LONGEST,
                )
                columns[above] = Found(joined, columns[above].cutAbove, part.cutBelow, part.edge)
            }
            // A row that is still cut has only half its letters.
            val joined = columns.map { it.line }.filter { it.height > it.width }
            // Cut between two letters, the lower part of a column looks whole.
            return whole.map { it.line }.filter { line -> joined.none { covers(it, line) } } + joined
        }

        private fun covers(line: LayoutDetection, part: LayoutDetection): Boolean {
            val width = (minOf(line.x2, part.x2) - maxOf(line.x1, part.x1)).coerceAtLeast(0).toLong()
            val height = (minOf(line.y2, part.y2) - maxOf(line.y1, part.y1)).coerceAtLeast(0).toLong()
            return width * height * 10 > part.area * 7
        }

        /** [below] is the same column further down: at the same place across, and meeting it. */
        private fun goesOn(above: LayoutDetection, below: LayoutDetection, edge: Int): Boolean {
            val shared = minOf(above.x2, below.x2) - maxOf(above.x1, below.x1)
            return shared * 2 > minOf(above.width, below.width) && below.y1 <= above.y2 + edge && below.y2 > above.y2
        }

        private const val LONGEST = 100

        /** How near a piece's edge a line counts as cut, in steps of the model, which sees [MODEL_SIDE] of them. */
        private const val EDGE = 3

        private const val MODEL_SIDE = 800

        /** The model may take one line for two kinds, such as text and caption: of boxes at the same place the surest stays. */
        internal fun onceEach(areas: List<LayoutDetection>): List<LayoutDetection> {
            val kept = ArrayList<LayoutDetection>()
            for (area in areas.sortedByDescending { it.score }) {
                if (kept.none { samePlace(it, area) }) kept += area
            }
            return kept
        }

        private fun samePlace(a: LayoutDetection, b: LayoutDetection): Boolean {
            val width = (minOf(a.x2, b.x2) - maxOf(a.x1, b.x1)).coerceAtLeast(0).toLong()
            val height = (minOf(a.y2, b.y2) - maxOf(a.y1, b.y1)).coerceAtLeast(0).toLong()
            val shared = width * height
            return shared * 2 > a.width.toLong() * a.height + b.width.toLong() * b.height - shared
        }

        /**
         * [lines] with Japanese on them, joined where a sentence runs on: the next line begins under
         * (or left of) the one before, is as large, and the one before is full and ends no sentence.
         */
        internal fun blocks(lines: List<OcrLine>, width: Int, height: Int): List<MangaBubble> {
            val (columns, rows) = lines.filter { line -> line.text.any(::isJapanese) }.partition { it.isColumn }
            val joined = join(rows.sortedWith(compareBy({ it.y1 }, { it.x1 })), vertical = false) +
                join(columns.sortedWith(compareBy({ -it.x2 }, { it.y1 })), vertical = true)
            return joined.mapIndexed { index, block -> bubble(index, block, width, height) }
        }

        private val OcrLine.isColumn get() = height > width * 1.3f && text.length > 1

        private fun join(lines: List<OcrLine>, vertical: Boolean): List<List<OcrLine>> {
            val blocks = ArrayList<MutableList<OcrLine>>()
            for (line in lines) {
                val before = blocks.lastOrNull { runsOn(it.last(), line, vertical) }
                if (before != null) before += line else blocks += mutableListOf(line)
            }
            return blocks
        }

        private fun runsOn(before: OcrLine, next: OcrLine, vertical: Boolean): Boolean {
            if (before.text.last() in SENTENCE_ENDS) return false
            // Across the lines, along them: columns go right to left, rows top to bottom.
            val size = if (vertical) before.width else before.height
            val nextSize = if (vertical) next.width else next.height
            val gap = if (vertical) before.x1 - next.x2 else next.y1 - before.y2
            val startOffset = if (vertical) next.y1 - before.y1 else next.x1 - before.x1
            val short = if (vertical) next.y2 - before.y2 else next.x2 - before.x2
            return nextSize.toFloat() in (size * 0.7f)..(size * 1.4f) &&
                gap > -size * 0.6f && gap < size * 1.3f &&
                abs(startOffset) < size * 2.2f && short < size * 2.5f
        }

        private fun bubble(index: Int, lines: List<OcrLine>, width: Int, height: Int): MangaBubble {
            val vertical = lines.first().isColumn
            fun box(x1: Float, y1: Float, x2: Float, y2: Float) = MangaBox.fromPixelRect(x1, y1, x2, y2, width, height)
            val characters = lines.flatMap { line ->
                // Every character of a line takes its share: a Latin letter or a digit half of a Japanese one.
                val shares = if (vertical) UprightNumbers.shares(line.text).toList() else line.text.map { if (it.code < 0x100) 0.5f else 1f }
                val along = (if (vertical) line.height else line.width) / shares.sum()
                var at = (if (vertical) line.y1 else line.x1).toFloat()
                shares.map { share ->
                    val from = at
                    at += share * along
                    if (vertical) box(line.x1.toFloat(), from, line.x2.toFloat(), at) else box(from, line.y1.toFloat(), at, line.y2.toFloat())
                }
            }
            return MangaBubble(
                id = "t$index",
                box = box(
                    lines.minOf { it.x1 }.toFloat(), lines.minOf { it.y1 }.toFloat(),
                    lines.maxOf { it.x2 }.toFloat(), lines.maxOf { it.y2 }.toFloat(),
                ),
                text = lines.joinToString("") { it.text },
                lines = lines.map { it.text },
                vertical = vertical,
                confidence = lines.minOf { it.score },
                engine = MangaOcrSource.LOCAL_NDL_OCR,
                characters = MangaBubble.packCharacters(characters),
            )
        }

        private const val SENTENCE_ENDS = "。！？!?」』"

        private fun isJapanese(c: Char) = c in 'ぁ'..'ヿ' || c in '一'..'鿿' || c == '々'
    }
}

/** Whether most of the picture is dark: light letters on a dark ground. */
internal fun RgbImage.isDark(): Boolean {
    val step = maxOf(1, rgb.size / 4_000)
    var dark = 0
    var seen = 0
    for (i in rgb.indices step step) {
        val color = rgb[i]
        // Green alone is close enough to the brightness.
        if ((color shr 8 and 0xFF) < 110) dark++
        seen++
    }
    return dark * 2 > seen
}

internal fun RgbImage.inverted() = RgbImage(width, height, IntArray(rgb.size) { rgb[it] xor 0xFFFFFF })

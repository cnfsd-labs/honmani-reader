package app.honmani.reader.data.ocr

import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.manga.MangaPageOcr
import java.io.File
import kotlin.math.abs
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
            val areas = DeimLayoutDetector(open(OcrModelCatalog.layoutModel, threads.finding)).detect(page)
                .filter { it.layoutClass.isTextLine && it.width > 0 && it.height > 0 }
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
                val shares = line.text.map { if (it.code < 0x100) 0.5f else 1f }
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

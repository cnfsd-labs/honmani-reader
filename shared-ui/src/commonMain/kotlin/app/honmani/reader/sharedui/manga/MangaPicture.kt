package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaCut
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import app.honmani.reader.ui.theme.LocalEInk
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A part of a manga page, and where in it the word stands (in shares of the picture). */
class MangaPicture internal constructor(val image: ImageBitmap, val word: List<Rect>)

/**
 * The pictures that sentences from manga were read in, cut out of the manga itself when they are
 * wanted: nothing is stored, and there is none once the chapter is gone. The last few stay in memory.
 */
class MangaPictures(private val container: HonmaniContainer) {
    private val lock = Mutex()
    private val kept = object : LinkedHashMap<ReviewSentence, MangaPicture>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ReviewSentence, MangaPicture>) = size > KEPT
    }

    /** The picture if it was loaded just now. */
    fun loaded(sentence: ReviewSentence?): MangaPicture? = if (sentence == null) null else synchronized(kept) { kept[sentence] }

    suspend fun load(sentence: ReviewSentence): MangaPicture? = lock.withLock {
        synchronized(kept) { kept[sentence] }?.let { return@withLock it }
        val picture = withContext(Dispatchers.IO) {
            try {
                cut(sentence)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w("Honmani.manga.ui", "No picture for a card", e)
                null
            }
        }
        // None is not remembered: the chapter may be downloaded again.
        if (picture != null) synchronized(kept) { kept[sentence] = picture }
        picture
    }

    private fun cut(sentence: ReviewSentence): MangaPicture? {
        val place = sentence.manga ?: return null
        val store = container.mangaLibraryStore
        val chapter = store.chaptersOf(place.series).firstOrNull { it.canonicalChapterKey == place.chapter } ?: return null
        return openChapterInPlace(chapter, store.watchedFolders(), container::openDocumentTree)?.use { opened ->
            val page = opened.mokuroPages[place.page] ?: container.mangaOcrCache.get(place.series, place.chapter, place.page) ?: return@use null
            // Without a bubble that says it there is no picture, and nothing to decode.
            MangaCut.find(page, sentence.text, sentence.start, sentence.end) ?: return@use null
            val whole = opened.source.readPageBytes(place.page)?.let(::decodeImageBitmap) ?: return@use null
            val fromRight = store.seriesById(place.series)?.readingMode != MangaReadingMode.LTR_PAGED
            val cut = MangaCut.find(page, sentence.text, sentence.start, sentence.end, MangaPanels.find(whole, fromRight)) ?: return@use null
            with(cut.part) {
                val from = IntOffset((x * whole.width).toInt(), (y * whole.height).toInt())
                val size = IntSize(
                    (width * whole.width).roundToInt().coerceIn(1, whole.width - from.x),
                    (height * whole.height).roundToInt().coerceIn(1, whole.height - from.y),
                )
                val scale = minOf(1f, MAX_WIDTH / size.width)
                val target = IntSize((size.width * scale).roundToInt().coerceAtLeast(1), (size.height * scale).roundToInt().coerceAtLeast(1))
                val image = ImageBitmap(target.width, target.height)
                Canvas(image).drawImageRect(whole, from, size, IntOffset.Zero, target, Paint().apply { filterQuality = FilterQuality.Medium })
                MangaPicture(
                    image,
                    cut.word.map { Rect((it.x - x) / width, (it.y - y) / height, (it.right - x) / width, (it.bottom - y) / height) },
                )
            }
        }
    }

    private companion object {
        const val KEPT = 4

        /** Sharp on a phone's card, and a page kept at 300 dots an inch doesn't fill the memory. */
        const val MAX_WIDTH = 1_200f
    }
}

/** The picture with the word tinted, as a marker pen would. */
@Composable
fun MangaPictureView(picture: MangaPicture, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val eInk = LocalEInk.current
    val tint = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outline
    val image = picture.image
    Canvas(
        modifier
            .aspectRatio(image.width.toFloat() / image.height, matchHeightConstraintsFirst = image.height > image.width)
            .clip(shape)
            .then(if (eInk) Modifier.border(1.dp, outline, shape) else Modifier),
    ) {
        drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Medium)
        val edge = 2.dp.toPx()
        for (box in picture.word) {
            drawRoundRect(
                if (eInk) outline else tint,
                Offset(box.left * size.width - edge, box.top * size.height - edge),
                Size(box.width * size.width + 2 * edge, box.height * size.height + 2 * edge),
                CornerRadius(3.dp.toPx()),
                alpha = 0.4f,
                blendMode = BlendMode.Multiply,
            )
        }
    }
}

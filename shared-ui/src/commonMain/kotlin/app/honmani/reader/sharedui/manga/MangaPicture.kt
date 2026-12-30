package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MAX_PAGE_PIXELS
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaCut
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.MangaPictureStore
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.ocr.RgbImage
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.decodeImageBitmap
import app.honmani.reader.sharedui.platform.decodePictureWithin
import app.honmani.reader.ui.theme.LocalEInk
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A part of a manga page, and where in it the word stands (in shares of the picture). */
class MangaPicture internal constructor(val image: ImageBitmap, val word: List<Rect>)

/**
 * The pictures that sentences from manga were read in, cut out of the page when the word is looked up and kept
 * ([MangaPictureStore]), so that they outlive the chapter. The last few stay in memory.
 */
class MangaPictures(private val container: HonmaniContainer, private val store: MangaPictureStore) {
    private val lock = Mutex()
    private val shown = object : LinkedHashMap<ReviewSentence, MangaPicture>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ReviewSentence, MangaPicture>) = size > SHOWN
    }

    /** Counts the reader's changes: what shows a picture loads it anew. */
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /** The picture if it was loaded just now. */
    fun loaded(sentence: ReviewSentence?): MangaPicture? = if (sentence == null) null else synchronized(shown) { shown[sentence] }

    suspend fun load(sentence: ReviewSentence): MangaPicture? = lock.withLock {
        synchronized(shown) { shown[sentence] }?.let { return@withLock it }
        val picture = quietly {
            val kept = store.find(sentence) ?: make(sentence) ?: return@quietly null
            store.file(kept)?.readBytes()?.let(::decodeImageBitmap)?.let { image ->
                MangaPicture(image, kept.word.map { Rect(it.x, it.y, it.right, it.bottom) })
            }
        }
        // None is not remembered: the chapter may be downloaded again.
        if (picture != null) synchronized(shown) { shown[sentence] = picture }
        picture
    }

    /** The picture's file, for a card in Anki. */
    suspend fun file(sentence: ReviewSentence): File? = lock.withLock { quietly { (store.find(sentence) ?: make(sentence))?.let(store::file) } }

    /** A word was looked up there: its picture is kept while the chapter is still here. */
    fun keep(sentence: ReviewSentence) {
        if (container.reviewSettings.mangaPicture.value) container.applicationScope.launch { file(sentence) }
    }

    private suspend fun <T> quietly(work: () -> T?): T? = withContext(Dispatchers.IO) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HonmaniLog.w("Honmani.manga.ui", "No picture for a card", e)
            null
        }
    }

    private fun make(sentence: ReviewSentence): MangaPictureStore.Kept? = onPage(sentence) { opened, place, page ->
        // Without a bubble that says it there is no picture, and nothing to decode.
        if (page == null || MangaCut.find(page, sentence.text, sentence.start, sentence.end) == null) return@onPage null
        val whole = opened.source.decodePage(place.page) ?: return@onPage null
        val cut = MangaCut.find(page, sentence.text, sentence.start, sentence.end, panelsOf(whole, place)) ?: return@onPage null
        store.put(sentence, jpeg(whole, cut.part), within(cut.word, cut.part), chosen = false)
    }

    private fun panelsOf(whole: RgbImage, place: MangaPlace) =
        MangaPanels.find(whole, container.mangaLibraryStore.seriesById(place.series)?.readingMode != MangaReadingMode.LTR_PAGED)

    private fun <T> onPage(sentence: ReviewSentence, work: (OpenedMangaChapter, MangaPlace, MangaPageOcr?) -> T?): T? {
        val place = sentence.manga ?: return null
        val library = container.mangaLibraryStore
        val chapter = library.chapterOf(place.series, place.chapter) ?: return null
        return openChapterInPlace(chapter, library.watchedFolders(), container::openDocumentTree)?.use { opened ->
            work(opened, place, opened.mokuroPages[place.page] ?: container.mangaOcrCache.get(place.series, place.chapter, place.page))
        }
    }

    /** What the reader can cut a word's picture from: the page, or what is kept once the chapter is gone. */
    class Source internal constructor(
        internal val bytes: ByteArray,
        val image: ImageBitmap,
        val word: List<MangaBox>,
        /** The part shown unless another is chosen; null if [image] is all there is. */
        val panel: MangaBox?,
    )

    suspend fun source(sentence: ReviewSentence): Source? = quietly {
        val page = onPage(sentence) { opened, place, page ->
            val bytes = opened.source.readPageBytes(place.page) ?: return@onPage null
            val image = decodePictureWithin(bytes, SOURCE_SIDE) ?: return@onPage null
            val panels = PlatformImages.decode(bytes, SOURCE_SIDE)?.let { panelsOf(it, place) }.orEmpty()
            val cut = page?.let { MangaCut.find(it, sentence.text, sentence.start, sentence.end, panels) }
            Source(bytes, image, cut?.word.orEmpty(), cut?.part ?: WHOLE)
        }
        page ?: store.find(sentence)?.let { kept ->
            store.file(kept)?.readBytes()?.let { bytes -> decodeImageBitmap(bytes)?.let { Source(bytes, it, kept.word, null) } }
        }
    }

    /** The reader wants [part] of [source] on the card. */
    suspend fun choose(sentence: ReviewSentence, source: Source, part: MangaBox) = change(sentence) {
        PlatformImages.decode(source.bytes, maxPixels = MAX_PAGE_PIXELS)?.let { store.put(sentence, jpeg(it, part), within(source.word, part), chosen = true) }
    }

    suspend fun chooseNone(sentence: ReviewSentence) = change(sentence) { store.hide(sentence) }

    private suspend fun change(sentence: ReviewSentence, work: () -> Unit) {
        lock.withLock {
            quietly(work)
            synchronized(shown) { shown.remove(sentence) }
        }
        _changes.update { it + 1 }
    }

    private companion object {
        const val SHOWN = 4

        /** Sharp on a phone's card, and a few hundred kilobytes at most. */
        const val MAX_WIDTH = 1_000
        const val MAX_HEIGHT = 1_400
        const val SOURCE_SIDE = 1_800
        const val QUALITY = 80
        val WHOLE = MangaBox(0f, 0f, 1f, 1f)

        fun jpeg(whole: RgbImage, part: MangaBox): ByteArray {
            val px = part.toPixelBox(whole.width, whole.height)
            val cut = whole.crop(px.x, px.y, px.width, px.height)
            val scale = minOf(1f, MAX_WIDTH.toFloat() / cut.width, MAX_HEIGHT.toFloat() / cut.height)
            val small = if (scale == 1f) cut else cut.resizeBicubic((cut.width * scale).roundToInt().coerceAtLeast(1), (cut.height * scale).roundToInt().coerceAtLeast(1))
            return PlatformImages.encodeJpeg(small, QUALITY)
        }

        /** [boxes] of the page in shares of its [part], without what lies outside of it. */
        fun within(boxes: List<MangaBox>, part: MangaBox): List<MangaBox> = boxes.mapNotNull { box ->
            val left = ((box.x - part.x) / part.width).coerceIn(0f, 1f)
            val top = ((box.y - part.y) / part.height).coerceIn(0f, 1f)
            val right = ((box.right - part.x) / part.width).coerceIn(0f, 1f)
            val bottom = ((box.bottom - part.y) / part.height).coerceIn(0f, 1f)
            MangaBox(left, top, right - left, bottom - top).takeIf { it.width > 0f && it.height > 0f }
        }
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

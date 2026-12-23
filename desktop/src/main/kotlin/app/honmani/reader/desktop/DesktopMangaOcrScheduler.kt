package app.honmani.reader.desktop

import app.honmani.reader.data.manga.CoroutineMangaOcrScheduler
import app.honmani.reader.data.manga.MangaOcrJobState
import app.honmani.reader.data.manga.MangaOcrScheduler
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.data.manga.MangaPageOcrService
import app.honmani.reader.data.ocr.RgbImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * Desktop coroutine-backed [MangaOcrScheduler] delegating batch chapter OCR to
 * [MangaPageOcrService.ocrChapter] via [CoroutineMangaOcrScheduler].
 */
class DesktopMangaOcrScheduler(
    service: MangaPageOcrService,
    scope: CoroutineScope,
) : MangaOcrScheduler {
    private val delegate = CoroutineMangaOcrScheduler(service, scope)

    override val state: StateFlow<MangaOcrJobState> = delegate.state

    override fun enqueue(
        seriesId: String,
        chapterKey: String,
        chapterTitle: String,
        pageCount: Int,
        pageLoader: suspend (Int) -> RgbImage?,
        mokuroPages: Map<Int, MangaPageOcr>,
        rightToLeft: Boolean,
        inAdvance: Boolean,
    ): Boolean = delegate.enqueue(
        seriesId = seriesId,
        chapterKey = chapterKey,
        chapterTitle = chapterTitle,
        pageCount = pageCount,
        pageLoader = pageLoader,
        mokuroPages = mokuroPages,
        rightToLeft = rightToLeft,
        inAdvance = inAdvance,
    )

    override fun cancel(seriesId: String?, chapterKey: String?) =
        delegate.cancel(seriesId, chapterKey)

    override fun dismissFinished() = delegate.dismissFinished()
}

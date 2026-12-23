package app.honmani.reader.data.manga

import app.honmani.reader.platform.HonmaniLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reads the text of the next chapters ([MangaShelf.toReadAhead]) one after the other, so that words can be tapped
 * right away and a series can be graded. A chapter the reader asks for goes first: it replaces the one running here,
 * which is taken up again later (its finished pages are kept).
 */
class MangaReadAhead(
    private val scope: CoroutineScope,
    private val enabled: () -> Boolean,
    private val scheduler: MangaOcrScheduler,
    /** What is left to read, best first. */
    private val candidates: () -> List<MangaChapter>,
    /** Hands a chapter to the [scheduler]; false if it can't be opened. */
    private val start: suspend (MangaChapter) -> Boolean,
    /** After the last chapter, or when stopped. */
    private val onDone: suspend () -> Unit = {},
) {
    private val lock = Any()
    private var job: Job? = null
    private val tried = HashSet<Pair<String, String>>()
    private val _running = MutableStateFlow<Pair<String, String>?>(null)

    /** The series and chapter being read in advance. */
    val running: StateFlow<Pair<String, String>?> = _running.asStateFlow()

    /** Goes on if there is anything to read. [again]: also after a cancel, and with chapters that failed. */
    fun wake(again: Boolean = false): Job = synchronized(lock) {
        job?.takeIf { it.isActive }?.let { return it }
        if (again) {
            tried.clear()
            cancelled = false
        }
        scope.launch(Dispatchers.Default) { work() }.also { job = it }
    }

    /** The reader stopped it; it stays quiet until it is woken with `again`. */
    @Volatile
    private var cancelled = false

    fun stop() {
        val (series, chapter) = _running.value ?: return
        scheduler.cancel(series, chapter)
    }

    private suspend fun work() {
        while (enabled() && !cancelled) {
            scheduler.state.first { it.status != MangaOcrJobStatus.RUNNING }
            if (!enabled()) break
            val next = candidates().firstOrNull { (it.seriesId to it.canonicalChapterKey) !in tried } ?: break
            val id = next.seriesId to next.canonicalChapterKey
            tried += id
            _running.value = id
            try {
                val started = try {
                    start(next)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    HonmaniLog.w("Honmani.manga.ahead", "Could not read ${next.title} in advance", e)
                    false
                }
                if (!started) continue
                val end = scheduler.state.first { it.status != MangaOcrJobStatus.RUNNING || (it.seriesId to it.chapterKey) != id }
                when {
                    // Another chapter took its place: this one's turn comes again.
                    (end.seriesId to end.chapterKey) != id && end.status == MangaOcrJobStatus.RUNNING -> tried -= id
                    end.status == MangaOcrJobStatus.CANCELLED -> cancelled = true
                }
            } finally {
                _running.value = null
            }
        }
        onDone()
    }
}

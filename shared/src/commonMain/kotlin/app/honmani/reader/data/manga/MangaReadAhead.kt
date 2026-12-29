package app.honmani.reader.data.manga

import java.util.concurrent.ConcurrentHashMap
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
    /** After every third chapter, after the last, or when stopped. */
    private val onDone: suspend () -> Unit = {},
) {
    private val lock = Any()
    private var job: Job? = null
    private val tried: MutableSet<Pair<String, String>> = ConcurrentHashMap.newKeySet()

    /** Woken while it was running: it looks once more before it ends. */
    private var wanted = false

    /** How often it was switched on or asked for, to tell a cancel from before that. */
    @Volatile
    private var asked = 0
    private val _running = MutableStateFlow<Pair<String, String>?>(null)

    /** The series and chapter being read in advance. */
    val running: StateFlow<Pair<String, String>?> = _running.asStateFlow()

    /** Goes on if there is anything to read. [again]: also after a cancel, and with chapters that failed. */
    fun wake(again: Boolean = false): Job = synchronized(lock) {
        if (again) {
            tried.clear()
            cancelled = false
            asked++
        }
        job?.takeIf { it.isActive }?.let {
            // It may be past looking for chapters already.
            wanted = true
            return it
        }
        scope.launch(Dispatchers.Default) { work() }.also { job = it }
    }

    /** The reader stopped it; it stays quiet until it is woken with `again`. */
    @Volatile
    private var cancelled = false

    fun stop() {
        // Also a job left from before the app was started again.
        val job = scheduler.state.value
        if (job.inAdvance && job.status == MangaOcrJobStatus.RUNNING) scheduler.cancel()
    }

    private suspend fun work() {
        scheduler.ready()
        while (true) {
            readAll()
            onDone()
            synchronized(lock) {
                if (!wanted) {
                    job = null
                    return
                }
                wanted = false
            }
        }
    }

    private suspend fun readAll() {
        var finished = 0
        while (enabled() && !cancelled) {
            val askedBefore = asked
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
                if (!started) {
                    // The reader's own chapter came first: this one's turn comes again.
                    if (scheduler.state.value.status == MangaOcrJobStatus.RUNNING) tried -= id
                    continue
                }
                if (!enabled()) scheduler.cancel(id.first, id.second)
                val end = scheduler.state.first { it.status != MangaOcrJobStatus.RUNNING || (it.seriesId to it.chapterKey) != id }
                when {
                    // Another chapter took its place: this one's turn comes again.
                    (end.seriesId to end.chapterKey) != id && end.status == MangaOcrJobStatus.RUNNING -> tried -= id
                    end.status == MangaOcrJobStatus.CANCELLED -> if (asked == askedBefore) cancelled = true
                    ++finished % DONE_EVERY == 0 -> onDone()
                }
            } finally {
                _running.value = null
            }
        }
    }

    companion object {
        /** With many new manga, the first levels show long before the last chapter is read. */
        private const val DONE_EVERY = 3
    }
}

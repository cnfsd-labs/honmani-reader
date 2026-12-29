package app.honmani.reader.data.manga

import app.honmani.reader.data.ocr.RgbImage
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MangaReadAheadTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val scheduler = FakeScheduler()
    private val left = CopyOnWriteArrayList(listOf("a", "b"))
    private val started = CopyOnWriteArrayList<String>()

    @After
    fun stop() = scope.cancel()

    private class FakeScheduler : MangaOcrScheduler {
        override val state = MutableStateFlow(MangaOcrJobState())
        fun set(status: MangaOcrJobStatus, chapter: String, inAdvance: Boolean = true) {
            state.value = MangaOcrJobState(status, "s", chapter, inAdvance = inAdvance)
        }

        override fun enqueue(
            seriesId: String, chapterKey: String, chapterTitle: String, pageCount: Int, pageLoader: suspend (Int) -> RgbImage?,
            mokuroPages: Map<Int, MangaPageOcr>, rightToLeft: Boolean, inAdvance: Boolean,
        ): Boolean {
            set(MangaOcrJobStatus.RUNNING, chapterKey)
            return true
        }

        override fun cancel(seriesId: String?, chapterKey: String?) = set(MangaOcrJobStatus.CANCELLED, chapterKey.orEmpty())
        override fun dismissFinished() = Unit
    }

    private fun ahead(opens: (String) -> Boolean = { true }) = MangaReadAhead(
        scope = scope,
        enabled = { true },
        scheduler = scheduler,
        candidates = { left.map { MangaChapter("s", it, it) } },
        start = { chapter ->
            started += chapter.canonicalChapterKey
            opens(chapter.canonicalChapterKey).also { if (it) scheduler.set(MangaOcrJobStatus.RUNNING, chapter.canonicalChapterKey) }
        },
    )

    private suspend fun MangaReadAhead.reading(chapter: String) = withTimeout(5_000) {
        running.first { it?.second == chapter }
        scheduler.state.first { it.chapterKey == chapter && it.status == MangaOcrJobStatus.RUNNING }
    }

    private fun finish(chapter: String) {
        left -= chapter
        scheduler.set(MangaOcrJobStatus.COMPLETED, chapter)
    }

    @Test
    fun readsOneChapterAfterTheOther() {
        runBlocking {
            val ahead = ahead()
            val job = ahead.wake()
            ahead.reading("a")
            finish("a")
            ahead.reading("b")
            finish("b")
            withTimeout(5_000) { job.join() }
            assertNull(ahead.running.value)
            assertEquals(listOf("a", "b"), started)
        }
    }

    @Test
    fun manyChaptersAreGradedOnTheWay() {
        runBlocking {
            left += listOf("c", "d")
            var graded = 0
            val ahead = MangaReadAhead(
                scope, { true }, scheduler, { left.map { MangaChapter("s", it, it) } },
                start = { scheduler.set(MangaOcrJobStatus.RUNNING, it.canonicalChapterKey); true },
                onDone = { graded++ },
            )
            val job = ahead.wake()
            for (chapter in listOf("a", "b", "c")) {
                ahead.reading(chapter)
                assertEquals(0, graded)
                finish(chapter)
            }
            ahead.reading("d")
            assertEquals(1, graded)
            finish("d")
            withTimeout(5_000) { job.join() }
            assertEquals(2, graded)
        }
    }

    @Test
    fun aChapterAskedForGoesFirstAndTheOtherIsTakenUpAgain() {
        runBlocking {
            val ahead = ahead()
            val job = ahead.wake()
            ahead.reading("a")
            scheduler.set(MangaOcrJobStatus.RUNNING, "asked", inAdvance = false)
            withTimeout(5_000) { ahead.running.first { it == null } }
            scheduler.set(MangaOcrJobStatus.COMPLETED, "asked")
            ahead.reading("a")
            finish("a")
            ahead.reading("b")
            finish("b")
            withTimeout(5_000) { job.join() }
            assertEquals(listOf("a", "a", "b"), started)
        }
    }

    @Test
    fun aCancelEndsItUntilItIsAskedForAgain() {
        runBlocking {
            val ahead = ahead()
            val job = ahead.wake()
            ahead.reading("a")
            ahead.stop()
            withTimeout(5_000) { job.join() }
            withTimeout(5_000) { ahead.wake().join() }
            assertEquals(listOf("a"), started)
            ahead.wake(again = true)
            ahead.reading("a")
            assertEquals(listOf("a", "a"), started)
        }
    }

    @Test
    fun switchedOffAndOnAgainAtOnceItGoesOn() {
        runBlocking {
            val ahead = ahead()
            ahead.wake()
            ahead.reading("a")
            ahead.stop()
            ahead.wake(again = true)
            withTimeout(5_000) { while (started.size < 2) delay(5) }
            assertEquals(listOf("a", "a"), started)
        }
    }

    @Test
    fun switchingOffEndsAJobLeftFromBeforeTheAppStarted() {
        scheduler.set(MangaOcrJobStatus.RUNNING, "a")
        ahead().stop()
        assertEquals(MangaOcrJobStatus.CANCELLED, scheduler.state.value.status)
        // Not one the reader asked for.
        scheduler.set(MangaOcrJobStatus.RUNNING, "asked", inAdvance = false)
        ahead().stop()
        assertEquals(MangaOcrJobStatus.RUNNING, scheduler.state.value.status)
    }

    @Test
    fun aChapterThatDoesNotOpenIsSkipped() {
        runBlocking {
            val ahead = ahead(opens = { it != "a" })
            val job = ahead.wake()
            ahead.reading("b")
            finish("b")
            withTimeout(5_000) { job.join() }
            assertEquals(listOf("a", "b"), started)
        }
    }
}

package app.honmani.reader.data.ocr

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class OcrThreadsTest {
    @Test
    fun atMostHalfTheCoresAreUsed() {
        for (cores in 1..32) {
            val threads = OcrThreads(cores)
            val half = maxOf(1, cores / 2)
            assertTrue("$cores", threads.finding in 1..half)
            assertTrue("$cores", threads.perBubble * threads.bubblesAtOnce in 1..half)
            assertTrue("$cores", threads.perLine * threads.linesAtOnce in 1..half)
        }
        assertEquals(4, OcrThreads(8).finding)
    }

    @Test
    fun parallelResultsKeepTheirOrder() = runBlocking {
        val running = AtomicInteger()
        val most = AtomicInteger()
        val result = (1..12).toList().mapParallel(3) {
            most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            Thread.sleep((13L - it) * 2)
            running.decrementAndGet()
            it * it
        }
        assertEquals((1..12).map { it * it }, result)
        assertTrue(most.get() in 2..3)
    }

    @Test
    fun aFailureOfOneIsTheFailureOfAll() {
        try {
            runBlocking { (1..5).toList().mapParallel(2) { if (it == 3) throw IllegalStateException("page") else it } }
            fail("expected the failure")
        } catch (e: IllegalStateException) {
            assertEquals("page", e.message)
        }
    }
}

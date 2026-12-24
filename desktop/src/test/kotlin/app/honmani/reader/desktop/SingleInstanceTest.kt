package app.honmani.reader.desktop

import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SingleInstanceTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun aSecondStartShowsTheFirst() {
        val dir = folder.newFolder("instance")
        val shown = AtomicInteger()
        SingleInstance(dir).use { first ->
            assertEquals(SingleInstance.Start.FIRST, first.start())
            first.onStartedAgain { shown.incrementAndGet(); true }

            assertEquals(SingleInstance.Start.SHOWN_ELSEWHERE, SingleInstance(dir).start())
            assertEquals(1, shown.get().coerceAtMost(1))
        }
    }

    @Test
    fun oneThatIsEndingIsWaitedFor() {
        val dir = folder.newFolder("instance")
        val first = SingleInstance(dir)
        first.start()
        thread {
            Thread.sleep(300)
            first.close()
        }
        SingleInstance(dir).use { assertEquals(SingleInstance.Start.FIRST, it.start()) }
    }

    @Test
    fun withoutAnAnswerTheSecondDoesNotRun() {
        val dir = folder.newFolder("instance")
        SingleInstance(dir).use { first ->
            first.start()
            assertEquals(SingleInstance.Start.BUSY, SingleInstance(dir).start(waitMs = 200))
        }
    }
}

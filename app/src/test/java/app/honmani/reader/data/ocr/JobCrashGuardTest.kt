package app.honmani.reader.data.ocr

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class JobCrashGuardTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** As after a new start of the app. */
    private fun guard() = JobCrashGuard(File(folder.root, "jobs/manga"))

    @Test
    fun aJobThatEndsTheAppEachTimeIsGivenUp() {
        repeat(3) { assertTrue(guard().mayStart("a\nb")) }
        assertFalse(guard().mayStart("a\nb"))
        assertTrue("the reader can try again", guard().mayStart("a\nb"))
    }

    @Test
    fun aJobThatGetsFurtherGoesOn() {
        repeat(6) { round ->
            val guard = guard()
            assertTrue(guard.mayStart("a"))
            (1..round + 1).forEach { guard.progressed("a", it) }
        }
        repeat(2) {
            val guard = guard()
            assertTrue(guard.mayStart("a"))
            guard.progressed("a", 3)
        }
        assertFalse(guard().mayStart("a"))
    }

    @Test
    fun aCancelledOrOtherJobCountsFromTheStart() {
        repeat(5) {
            val guard = guard()
            assertTrue(guard.mayStart("a"))
            guard.ended()
        }
        repeat(3) { assertTrue(guard().mayStart("a")) }
        assertTrue(guard().mayStart("b"))
    }
}

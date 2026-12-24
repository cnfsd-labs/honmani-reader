package app.honmani.reader.data.ocr

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AbandonedConversionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun onlyOldLeftoversGo() {
        val pending = folder.newFolder("pending")
        val jobs = folder.newFolder("jobs")
        fun pdf(name: String, days: Long) = File(pending, name).apply { writeText("x"); setLastModified(now - days * day) }
        fun job(name: String, days: Long) = File(jobs, name).apply {
            mkdirs()
            File(this, "checkpoint.json").apply { writeText("{}"); setLastModified(now - days * day) }
            setLastModified(now - days * day)
        }
        pdf("old.pdf", 3)
        pdf("waiting.pdf", 3)
        pdf("new.pdf", 0)
        job("old", 40)
        job("waiting", 40)
        job("resumable", 3)

        sweepAbandonedConversions(pending, jobs, now) { it.name.startsWith("waiting") }

        assertEquals(setOf("waiting.pdf", "new.pdf"), pending.list()!!.toSet())
        assertEquals(setOf("waiting", "resumable"), jobs.list()!!.toSet())
    }
}

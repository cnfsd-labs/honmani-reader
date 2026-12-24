package app.honmani.reader.data.ocr

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.workDataOf
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShownPdfJobTest {
    private fun job(state: WorkInfo.State, endedAt: Long = 0L, progress: Data = Data.EMPTY) =
        WorkInfo(UUID.randomUUID(), state, emptySet(), workDataOf(PdfOcrWorker.KEY_ENDED_AT to endedAt), progress)

    private fun shown(vararg infos: WorkInfo, last: UUID? = null, dismissed: UUID? = null) =
        WorkManagerPdfOcrScheduler.shownJob(infos.toList(), last, dismissed)

    @Test
    fun theOneAtWorkComesBeforeOneWaitingForIt() {
        val waiting = job(WorkInfo.State.RUNNING)
        val working = job(WorkInfo.State.RUNNING, progress = workDataOf(PdfOcrWorker.KEY_PHASE to PdfOcrWorker.PHASE_RUNNING))
        assertEquals(working, shown(job(WorkInfo.State.SUCCEEDED, 9), waiting, working))
    }

    @Test
    fun anOldFinishedOneDoesNotHideTheLatest() {
        val latest = job(WorkInfo.State.SUCCEEDED, 5)
        val old = job(WorkInfo.State.SUCCEEDED, 2)
        assertEquals(latest, shown(latest, old))
        assertEquals(latest, shown(latest, old, last = latest.id))
    }

    @Test
    fun aCancelledOneShownBeforeStays() {
        val cancelled = job(WorkInfo.State.CANCELLED)
        assertEquals(cancelled, shown(job(WorkInfo.State.SUCCEEDED, 5), cancelled, last = cancelled.id))
    }

    @Test
    fun aDismissedOneIsNotShown() {
        val only = job(WorkInfo.State.SUCCEEDED, 5)
        assertNull(shown(only, dismissed = only.id))
    }
}

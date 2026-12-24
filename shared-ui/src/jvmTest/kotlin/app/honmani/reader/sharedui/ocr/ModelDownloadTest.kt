package app.honmani.reader.sharedui.ocr

import app.honmani.reader.data.dictionary.FailureReason
import java.net.UnknownHostException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelDownloadTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Test
    fun runsOnceUntilItEnds() {
        val end = CompletableDeferred<Unit>()
        var started = 0
        val download = ModelDownload(scope) { onFraction ->
            started++
            onFraction(0.4f)
            end.await()
        }

        download.start()
        download.start()

        assertEquals(1, started)
        assertEquals(ModelDownload.State(running = true, fraction = 0.4f), download.state.value)
        end.complete(Unit)
        assertEquals(ModelDownload.State(), download.state.value)
    }

    @Test
    fun aFailureIsShownUntilTheNextStart() {
        var fails = true
        val download = ModelDownload(scope) { if (fails) throw UnknownHostException("github.com") }

        download.start()
        assertEquals(FailureReason.OFFLINE, download.state.value.error)

        fails = false
        download.start()
        assertEquals(ModelDownload.State(), download.state.value)
    }
}

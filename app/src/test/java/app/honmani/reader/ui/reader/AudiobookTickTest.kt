package app.honmani.reader.ui.reader

import app.honmani.reader.readaloud.AudiobookPhase
import app.honmani.reader.readaloud.AudiobookState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudiobookTickTest {
    @Test
    fun ticksOnlyWhileRunning_andFollowsStateChangesDirectly() = runTest {
        val state = MutableStateFlow(AudiobookState(phase = AudiobookPhase.LOADING))
        var ticks = 0
        val job = launch { tickAudiobookWhileRunning(state, { ticks++ }, intervalMs = 200L) }

        advanceTimeBy(600L)
        runCurrent()
        assertEquals(0, ticks)

        // Transitioning to PLAYING starts ticking right away and every interval thereafter.
        state.value = AudiobookState(phase = AudiobookPhase.PLAYING)
        runCurrent()
        assertEquals(1, ticks)
        advanceTimeBy(400L)
        runCurrent()
        assertEquals(3, ticks)

        // Unrelated state changes while still running do not restart the loop or double-tick.
        state.value = AudiobookState(phase = AudiobookPhase.PLAYING, detached = true)
        runCurrent()
        assertEquals(3, ticks)

        // Pausing stops the loop immediately.
        state.value = AudiobookState(phase = AudiobookPhase.PAUSED)
        advanceTimeBy(1000L)
        runCurrent()
        assertEquals(3, ticks)

        // Resuming starts ticking again.
        state.value = AudiobookState(phase = AudiobookPhase.PLAYING)
        runCurrent()
        assertEquals(4, ticks)

        job.cancel()
    }
}

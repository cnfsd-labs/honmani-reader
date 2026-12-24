package app.honmani.reader.sharedui.ocr

import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.platform.HonmaniLog
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The download of one model bundle. Runs in the app's [scope], so it goes on when its screen is left. */
class ModelDownload(
    private val scope: CoroutineScope,
    private val download: suspend (onFraction: (Float) -> Unit) -> Unit,
) {
    data class State(val running: Boolean = false, val fraction: Float = 0f, val error: FailureReason? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Starts the download; does nothing while it runs. */
    fun start() {
        while (true) {
            val before = _state.value
            if (before.running) return
            if (_state.compareAndSet(before, State(running = true))) break
        }
        scope.launch {
            var error: FailureReason? = null
            try {
                download { fraction -> _state.update { it.copy(fraction = fraction.coerceIn(0f, 1f)) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w("Honmani.ocr", "Downloading the models failed", e)
                error = FailureReason.of(e)
            } finally {
                _state.value = State(error = error)
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }
}

package app.honmani.reader.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The view models of a test, ended before `Dispatchers.resetMain`. One left behind wakes up on Main up to 5 s later (a
 * `WhileSubscribed`), just while another test sets it: "Dispatchers.Main is used concurrently with setting it".
 */
class OwnedViewModels {
    private val models = mutableListOf<ViewModel>()

    infix fun <T : ViewModel> keep(model: T): T = model.also { models += it }

    fun end() {
        runBlocking { withTimeoutOrNull(5_000) { models.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } } }
        models.clear()
    }
}

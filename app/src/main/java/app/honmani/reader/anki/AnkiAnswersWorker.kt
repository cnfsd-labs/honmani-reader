package app.honmani.reader.anki

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.diagnostics.logWarning
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Passes answers on to AnkiDroid once Undo is over ([AnkiAnswers]), also when Honmani was closed by then. */
class AnkiAnswersWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as HonmaniApplication).container
        if (!container.ankiApi.hasPermission()) return Result.success()
        val more = try {
            // Planning anew ([plan]) stops a run, which must not leave half of the answers told twice.
            withContext(NonCancellable) { container.ankiAnswers?.send() == true }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Another app's provider. The answers stay, and go with the next ones.
            logWarning("Honmani.anki", "Could not pass answers on to AnkiDroid", e)
            false
        }
        // After this run: replacing the work here would cancel the run itself.
        if (more) enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        private const val NAME = "anki-answers"
        private const val DELAY_MS = AnkiAnswers.UNDO_MS + 30_000L

        /** After each answer: the run waits until the last of them can no longer be undone. */
        fun plan(context: Context) = enqueue(context, ExistingWorkPolicy.REPLACE)

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<AnkiAnswersWorker>().setInitialDelay(DELAY_MS, TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}

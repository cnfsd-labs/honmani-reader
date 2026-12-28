package app.honmani.reader.data.dictionary

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkManagerDictionaryImportSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Runs until stopped, like a long download. */
    private class Endless(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result = never.await()
    }

    private companion object {
        /** Holds the waiting workers: with `awaitCancellation` nothing does, and a garbage collection in mid-test fails them. */
        val never = CompletableDeferred<ListenableWorker.Result>()
    }

    @Before
    fun setUp() {
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                Endless(appContext, workerParameters)
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setWorkerFactory(factory).build(),
        )
    }

    /**
     * A worker left running is ended by the garbage collector, which then uses WorkManager's closed
     * database and fails whichever test runs next (UncaughtExceptionsBeforeTest).
     */
    @After
    fun stopWorkers() {
        WorkManager.getInstance(context).cancelAllWork().result.get()
    }

    private val dictionary = DictionaryCatalog.dictionaries.first()

    private fun works() = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(WorkManagerDictionaryImportScheduler.DICTIONARY_TAG + dictionary.id).get()

    @Test
    fun aSecondTapKeepsTheDownloadOnItsWay() = runBlocking {
        val scheduler = WorkManagerDictionaryImportScheduler(context)
        scheduler.download(dictionary)
        val first = works().single()
        scheduler.download(dictionary)

        assertEquals(first.id, works().single().id)
        val status = scheduler.imports.first().single()
        assertEquals(dictionary.id, status.dictionaryId)
    }

    @Test
    fun aCancelledDownloadIsOfferedAgainAndCanBeRequestedAgain() = runBlocking {
        val scheduler = WorkManagerDictionaryImportScheduler(context)
        scheduler.download(dictionary)
        val id = works().single().id

        scheduler.cancel(id.toString())

        assertEquals(WorkInfo.State.CANCELLED, works().single().state)
        val status = scheduler.imports.first().single() as ImportStatus.Failed
        assertTrue(status.cancelled)
        assertEquals(dictionary.id, status.dictionaryId)

        scheduler.download(dictionary)
        val again = works().single()
        assertTrue(again.id != id && !again.state.isFinished)
    }
}

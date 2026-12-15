package app.honmani.reader.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.diagnostics.logWarning
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * The widget's hourly refresh, chosen by the reader (off by default): scheduled only while the
 * switch is on and a widget is placed ([HourlyRefreshRule]). It reads the local database only.
 */
class WidgetRefreshWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        HonmaniWidget.update(applicationContext)
        return Result.success()
    }

    companion object {
        private const val NAME = "widget-hourly-refresh"

        /** Schedules or cancels the hourly refresh as the switch and the placed widgets say. */
        fun sync(context: Context, widgetCount: Int? = null) {
            val app = context.applicationContext as HonmaniApplication
            app.container.applicationScope.launch {
                try {
                    val count = widgetCount ?: GlanceAppWidgetManager(app).getGlanceIds(HonmaniWidget::class.java).size
                    val workManager = WorkManager.getInstance(app)
                    if (HourlyRefreshRule.shouldSchedule(app.container.widgetSettings.hourly.value, count)) {
                        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(1, TimeUnit.HOURS).build()
                        workManager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
                    } else {
                        workManager.cancelUniqueWork(NAME)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Tried again with the next placed or removed widget, or a change of the switch.
                    logWarning(HonmaniWidget.TAG, "Could not schedule the hourly widget refresh", e)
                }
            }
        }
    }
}

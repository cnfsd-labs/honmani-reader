package app.honmani.reader.review

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.HonmaniActivity
import app.honmani.reader.R
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.ui.search.SearchRequests
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** How long from [now] until the next time it is [hour] o'clock; a whole day if that is now. */
fun untilReminder(now: ZonedDateTime, hour: Int): Duration {
    val today = now.toLocalDate().atTime(hour, 0).atZone(now.zone)
    return Duration.between(now, if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(now.zone))
}

/**
 * The daily reminder of due reviews (Settings → Flashcards, off by default): silent, only while cards wait,
 * and only from the local database. Each run plans the next, so it stays at its hour over a clock change.
 */
class ReviewReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as HonmaniApplication).container
        val hour = container.reminderSettings.hour.value ?: return Result.success()
        try {
            val waiting = container.reviewRepository.sessionSize(
                container.reviewSettings.reviewsPerDay.value,
                container.reviewSettings.newPerDay.value,
                withNew = container.reviewScope.value != ReviewScope.DueOnly,
            )
            if (waiting > 0) notify(waiting)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning(TAG, "The review reminder failed", e)
        }
        // After this run: replacing the work here would cancel the run itself.
        enqueue(applicationContext, hour, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    // Without the permission Android drops the notification.
    @SuppressLint("MissingPermission")
    private fun notify(waiting: Int) {
        val context = applicationContext
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel_reminder), NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, HonmaniActivity::class.java).setAction(SearchRequests.ACTION_REVIEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.resources.getQuantityString(R.plurals.reminder_title, waiting, waiting))
            .setContentText(context.getString(R.string.reminder_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val NAME = "review-reminder"
        private const val CHANNEL_ID = "review_reminder"
        private const val NOTIFICATION_ID = 7301
        private const val TAG = "Honmani.reminder"

        /** Plans or cancels the reminder as the setting says. */
        fun schedule(context: Context) {
            val container = (context.applicationContext as HonmaniApplication).container
            container.applicationScope.launch {
                val hour = container.reminderSettings.hour.value
                if (hour == null) WorkManager.getInstance(context).cancelUniqueWork(NAME) else enqueue(context, hour, ExistingWorkPolicy.REPLACE)
            }
        }

        private fun enqueue(context: Context, hour: Int, policy: ExistingWorkPolicy) {
            val request = OneTimeWorkRequestBuilder<ReviewReminderWorker>().setInitialDelay(untilReminder(ZonedDateTime.now(), hour)).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}

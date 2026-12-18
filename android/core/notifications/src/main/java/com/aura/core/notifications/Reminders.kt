package com.aura.core.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object NotificationHelper {
    const val CHANNEL_ID = "aura_reminders"
    const val ACTION_SNOOZE = "com.aura.action.SNOOZE"
    const val ACTION_DISMISS = "com.aura.action.DISMISS"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID, "AURA reminders", NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Task and schedule reminders you create in AURA."
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun showReminder(context: Context, title: String, notificationId: Int) {
        createChannel(context)
        if (!canNotify(context)) return
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setPackage(context.packageName)
        val contentIntent = PendingIntent.getActivity(
            context, notificationId, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun actionIntent(action: String, offset: Int): PendingIntent {
            val intent = Intent(context, ReminderActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            return PendingIntent.getBroadcast(
                context, notificationId + offset, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("AURA reminder")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setDeleteIntent(actionIntent(ACTION_DISMISS, 2000))
            .addAction(0, "Snooze 10 min", actionIntent(ACTION_SNOOZE, 1000))
            .addAction(0, "Dismiss", actionIntent(ACTION_DISMISS, 2000))
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission was revoked between the check and notify. The task is still saved locally.
        }
    }
}

object ReminderScheduler {
    fun schedule(context: Context, taskId: String, title: String, triggerAtMillis: Long) {
        val delay = triggerAtMillis - System.currentTimeMillis()
        if (delay <= 1000L) return
        val notificationId = (taskId.hashCode() and 0x7fffffff).let { if (it == 0) 1 else it }
        val data = Data.Builder()
            .putString(NotificationHelper.EXTRA_TITLE, title.take(160))
            .putInt(NotificationHelper.EXTRA_NOTIFICATION_ID, notificationId)
            .build()
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .addTag("aura-reminder-$taskId")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "aura-reminder-$taskId", ExistingWorkPolicy.REPLACE, request
        )
    }
}

class ReminderWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString(NotificationHelper.EXTRA_TITLE) ?: return Result.failure()
        val id = inputData.getInt(NotificationHelper.EXTRA_NOTIFICATION_ID, 1)
        NotificationHelper.showReminder(applicationContext, title, id)
        return Result.success()
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, 1)
        val title = intent.getStringExtra(NotificationHelper.EXTRA_TITLE).orEmpty()
        try {
            NotificationManagerCompat.from(context).cancel(id)
        } catch (_: SecurityException) {
        }
        if (intent.action == NotificationHelper.ACTION_SNOOZE && title.isNotBlank()) {
            ReminderScheduler.schedule(context, "snooze-$id-${System.currentTimeMillis()}", title, System.currentTimeMillis() + 10 * 60 * 1000L)
        }
    }
}

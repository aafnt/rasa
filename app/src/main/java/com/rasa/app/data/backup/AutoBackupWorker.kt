package com.rasa.app.data.backup

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.rasa.app.R
import com.rasa.app.RasaApp
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class AutoBackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as RasaApp).container
        val cfg = container.settings.autoBackup.first()
        if (!cfg.enabled) return Result.success()
        val folder = cfg.folderUri
        if (folder == null) {
            fail(container, "پوشه پشتیبان انتخاب نشده است")
            return Result.failure()
        }
        return try {
            val name = container.backup.autoBackupTo(Uri.parse(folder))
            container.settings.recordBackupResult("موفق: $name", true, System.currentTimeMillis())
            Result.success()
        } catch (e: Exception) {
            fail(container, e.message ?: "خطای ناشناخته")
            Result.retry()
        }
    }

    private suspend fun fail(container: com.rasa.app.data.AppContainer, message: String) {
        container.settings.recordBackupResult("ناموفق: $message", false, 0)
        notifyFailure(applicationContext, message)
    }

    companion object {
        private const val UNIQUE = "rasa_auto_backup"
        private const val CHANNEL = "rasa_backup"

        fun schedule(context: Context, enabled: Boolean, intervalDays: Int) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) { wm.cancelUniqueWork(UNIQUE); return }
            val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(intervalDays.toLong().coerceAtLeast(1), TimeUnit.DAYS)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        @SuppressLint("MissingPermission")
        fun notifyFailure(context: Context, message: String) {
            try {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, context.getString(R.string.backup_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
                )
                if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
                val n = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.stat_notify_error)
                    .setContentTitle("پشتیبان‌گیری خودکار رَسا ناموفق بود")
                    .setContentText(message)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(context).notify(4101, n)
            } catch (e: SecurityException) {
                // مجوز اعلان داده نشده؛ وضعیت خطا در تنظیمات نمایش داده می‌شود
            }
        }
    }
}

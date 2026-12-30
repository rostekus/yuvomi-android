package dev.rostekus.yuvomi.notify

import android.app.AlarmManager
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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.rostekus.yuvomi.MainActivity
import dev.rostekus.yuvomi.YuvomiApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "yuvomi_reminders"

class ReminderSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as YuvomiApp
        if (!applicationContext.getSharedPreferences("preferences", Context.MODE_PRIVATE).getBoolean("reminders_enabled", true)) {
            return@withContext Result.success()
        }
        if (app.secretStore.getDeviceCredential().isNullOrBlank()) return@withContext Result.success()
        try {
            val now = Instant.now()
            val reminders = app.apiClient.requireApi().getUpcomingReminders(
                now.toString(), now.plus(14, ChronoUnit.DAYS).toString()
            ).data
            val manager = applicationContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val scheduled = reminders.mapNotNull { reminder ->
                val intent = Intent(applicationContext, ReminderAlarmReceiver::class.java).apply {
                    putExtra("id", reminder.id)
                    putExtra("title", reminder.entityTitle)
                    putExtra("url", reminder.targetUrl.orEmpty())
                }
                val pending = PendingIntent.getBroadcast(applicationContext, reminder.id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val time = runCatching { Instant.parse(reminder.firesAt).toEpochMilli() }.getOrNull()
                if (time != null && time > System.currentTimeMillis()) {
                    manager.set(AlarmManager.RTC_WAKEUP, time, pending)
                    reminder.id
                } else {
                    manager.cancel(pending)
                    null
                }
            }.toSet()
            val preferences = applicationContext.getSharedPreferences("reminder_alarms", Context.MODE_PRIVATE)
            val previous = preferences.getStringSet("scheduled", emptySet()).orEmpty()
            (previous - scheduled.map(Int::toString).toSet()).forEach { old ->
                val staleId = old.toIntOrNull() ?: return@forEach
                val stale = PendingIntent.getBroadcast(applicationContext, staleId, Intent(applicationContext, ReminderAlarmReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                if (stale != null) manager.cancel(stale)
            }
            preferences.edit().putStringSet("scheduled", scheduled.map(Int::toString).toSet()).apply()
            Result.success()
        } catch (_: java.io.IOException) { Result.retry() }
    catch (error: retrofit2.HttpException) {
        if (error.code() == 401) Result.success() else Result.success()
    }
        catch (_: Throwable) { Result.success() }
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        createChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val pending = PendingIntent.getActivity(context, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(intent.getStringExtra("title") ?: "Yuvomi reminder")
            .setContentText("Tap to open Yuvomi")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val permissionGranted = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (permissionGranted) {
            runCatching { NotificationManagerCompat.from(context).notify(intent.getIntExtra("id", 0), notification) }
        }
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { scheduleReminderSync(context) }
}

fun scheduleReminderSync(context: Context) {
    createChannel(context)
    val request = PeriodicWorkRequestBuilder<ReminderSyncWorker>(6, TimeUnit.HOURS).build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork("yuvomi-reminder-sync", ExistingPeriodicWorkPolicy.UPDATE, request)
}

fun clearReminderWork(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork("yuvomi-reminder-sync")
    val preferences = context.getSharedPreferences("reminder_alarms", Context.MODE_PRIVATE)
    val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    preferences.getStringSet("scheduled", emptySet()).orEmpty().forEach { raw ->
        val id = raw.toIntOrNull() ?: return@forEach
        val pending = PendingIntent.getBroadcast(context, id, Intent(context, ReminderAlarmReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pending != null) manager.cancel(pending)
    }
    preferences.edit().clear().apply()
}

private fun createChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }
}

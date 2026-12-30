package dev.rostekus.yuvomi.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.rostekus.yuvomi.MainActivity
import dev.rostekus.yuvomi.YuvomiApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.concurrent.TimeUnit

private const val CHANGES_CHANNEL = "yuvomi_changes"
private const val PREFS = "change_watch"
private const val KEY_SNAPSHOT = "snapshot"
private const val KEY_SILENT = "silent"
private const val PERIODIC_NAME = "yuvomi-change-watch"
private const val SILENT_NAME = "yuvomi-change-watch-silent"
private const val MAX_INDIVIDUAL = 4

/** One tracked item: a signature that changes whenever the item changes, plus a human label. */
private data class Tracked(val signature: String, val label: String, val byMe: Boolean)

private val snapshotSerializer = MapSerializer(String.serializer(), String.serializer())
private val json = Json { ignoreUnknownKeys = true }

/**
 * Polls the server (no server-side push is available), diffs against the last snapshot
 * and shows a notification for new/changed tasks, shopping lists, notes and events.
 */
class ChangeWatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as YuvomiApp
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (app.secretStore.getDeviceCredential().isNullOrBlank()) return@withContext Result.success()
        val silent = inputData.getBoolean(KEY_SILENT, false)
        val enabled = applicationContext.getSharedPreferences("preferences", Context.MODE_PRIVATE).getBoolean("change_notifications_enabled", true)
        if (!enabled && !silent) return@withContext Result.success()

        val me = app.settingsStore.state.value.userId
        val api = runCatching { app.apiClient.requireApi() }.getOrNull() ?: return@withContext Result.success()
        val previous: Map<String, String>? = prefs.getString(KEY_SNAPSHOT, null)
            ?.let { runCatching { json.decodeFromString(snapshotSerializer, it) }.getOrNull() }

        // Each section is null when its request failed, so we keep the old state for it.
        val sections = linkedMapOf<String, Map<String, Tracked>?>(
            "task" to runCatching {
                api.getTasks().data.associate { "task:${it.id}" to Tracked("${it.title}|${it.status}|${it.assignedTo}|${it.updatedAt}", "Task: ${it.title}", it.createdBy == me) }
            }.getOrNull(),
            "list" to runCatching {
                api.getShoppingLists().data.associate { "list:${it.id}" to Tracked("${it.name}|${it.itemTotal}|${it.itemChecked}|${it.updatedAt}", "Shopping list: ${it.name}", false) }
            }.getOrNull(),
            "note" to runCatching {
                api.getNotes().data.associate { "note:${it.id}" to Tracked("${it.title}|${it.content.hashCode()}|${it.updatedAt}", "Note: ${it.title?.takeIf(String::isNotBlank) ?: it.content.lineSequence().firstOrNull().orEmpty().take(40)}", it.createdBy == me) }
            }.getOrNull(),
            "event" to runCatching {
                val from = LocalDate.now()
                api.getCalendar(from.toString(), from.plusDays(30).toString()).data.associate {
                    "event:${it.id}_${it.recurrenceId.orEmpty()}" to Tracked("${it.title}|${it.startDateTime}|${it.endDateTime}", "Event: ${it.title}", it.createdBy == me)
                }
            }.getOrNull()
        )
        if (sections.values.all { it == null }) return@withContext Result.retry()

        val newSnapshot = HashMap<String, String>()
        val added = mutableListOf<String>()
        val changed = mutableListOf<String>()
        for ((prefix, items) in sections) {
            if (items == null) {
                previous?.filterKeys { it.startsWith("$prefix:") }?.let { newSnapshot.putAll(it) }
                continue
            }
            for ((key, item) in items) {
                newSnapshot[key] = item.signature
                val old = previous?.get(key)
                if (previous == null || old == item.signature) continue
                // Our own new items are not news; our own edits to them are also skipped.
                if (item.byMe) continue
                if (old == null) added += item.label else changed += item.label
            }
        }
        prefs.edit().putString(KEY_SNAPSHOT, json.encodeToString(snapshotSerializer, newSnapshot)).apply()

        if (!silent && enabled && previous != null) notifyChanges(applicationContext, added, changed)
        dev.rostekus.yuvomi.widget.updateAllWidgets(applicationContext)
        Result.success()
    }
}

private fun notifyChanges(context: Context, added: List<String>, changed: List<String>) {
    val events = added.map { "New · $it" } + changed.map { "Updated · $it" }
    if (events.isEmpty()) return
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    createChangesChannel(context)
    val open = PendingIntent.getActivity(
        context, 1,
        Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    fun build(title: String, text: String, group: Boolean = false, summary: Boolean = false) =
        NotificationCompat.Builder(context, CHANGES_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
            .setGroup("yuvomi_changes_group").setGroupSummary(summary)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
    val manager = NotificationManagerCompat.from(context)
    runCatching {
        if (events.size <= MAX_INDIVIDUAL) {
            events.forEach { manager.notify(it.hashCode(), build("Yuvomi", it)) }
        } else {
            manager.notify(1001, build("Yuvomi: ${events.size} changes", events.joinToString("\n")))
        }
    }
}

private fun createChangesChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANGES_CHANNEL, "Family changes", NotificationManager.IMPORTANCE_DEFAULT))
    }
}

fun scheduleChangeWatch(context: Context) {
    createChangesChannel(context)
    val request = PeriodicWorkRequestBuilder<ChangeWatchWorker>(15, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
}

/** Records the current server state without notifying, so the user's own edits are not reported later. */
fun refreshChangeSnapshotSilently(context: Context) {
    val request = OneTimeWorkRequestBuilder<ChangeWatchWorker>()
        .setInputData(Data.Builder().putBoolean(KEY_SILENT, true).build())
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(SILENT_NAME, ExistingWorkPolicy.REPLACE, request)
}

fun clearChangeWatch(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
}

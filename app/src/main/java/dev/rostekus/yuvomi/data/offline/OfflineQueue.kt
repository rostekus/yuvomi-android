package dev.rostekus.yuvomi.data.offline

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.rostekus.yuvomi.YuvomiApp
import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.net.ShoppingItemCreateRequestDto
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import dev.rostekus.yuvomi.data.net.TaskCreateRequestDto
import dev.rostekus.yuvomi.data.net.TaskListItemDto
import dev.rostekus.yuvomi.data.net.TaskStatusRequestDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** A change made while offline that still has to reach the server. */
@Serializable
data class PendingOp(
    val id: String,
    val type: String,
    val seq: Int,
    val createdAt: Long,
    val listId: Int? = null,
    val itemId: Int? = null,
    val name: String? = null,
    val quantity: String? = null,
    val category: String? = null,
    val checked: Boolean? = null,
    val idemKey: String? = null,
    val taskId: Int? = null,
    val status: String? = null,
    val title: String? = null,
    val description: String? = null,
    val dueDate: String? = null,
    val dueTime: String? = null,
    val priority: String? = null,
    val assignedTo: Int? = null
)

object OpType {
    const val SHOP_ADD = "shop_add"
    const val SHOP_TOGGLE = "shop_toggle"
    const val SHOP_DELETE = "shop_delete"
    const val TASK_STATUS = "task_status"
    const val TASK_CREATE = "task_create"
    const val TASK_DELETE = "task_delete"
}

/**
 * Persistent queue of offline edits (shopping items and tasks).
 * - Repositories enqueue when a request fails because there is no network.
 * - [overlayItems] / [overlayTasks] make cached lists show the pending changes right away.
 * - [flush] replays the queue in order once the server is reachable.
 */
class OfflineQueue(
    private val appContext: Context,
    private val apiClient: ApiClient,
    dir: File
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val file = File(dir, "offline_queue.json")
    private val lock = Any()
    private val flushMutex = Mutex()
    private var ops: MutableList<PendingOp> = load()
    private var nextSeq: Int = (ops.maxOfOrNull { it.seq } ?: 0) + 1

    private val _ops = MutableStateFlow(ops.toList())
    /** Emits whenever the queue changes, so lists can re-apply pending edits. */
    val opsFlow: StateFlow<List<PendingOp>> = _ops.asStateFlow()
    private val _pending = MutableStateFlow(ops.size)
    val pending: StateFlow<Int> = _pending.asStateFlow()
    private val _dropped = MutableStateFlow(0)
    /** Number of changes the server rejected for good (for example, the item no longer exists). */
    val dropped: StateFlow<Int> = _dropped.asStateFlow()

    fun dismissDropped() { _dropped.value = 0 }

    private fun load(): MutableList<PendingOp> = runCatching {
        if (!file.exists()) mutableListOf() else json.decodeFromString(ListSerializer(PendingOp.serializer()), file.readText()).toMutableList()
    }.getOrDefault(mutableListOf())

    private fun persistLocked() {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(json.encodeToString(ListSerializer(PendingOp.serializer()), ops))
        if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
        _pending.value = ops.size
        _ops.value = ops.toList()
    }

    private fun add(build: (seq: Int) -> PendingOp, replaceIf: (PendingOp) -> Boolean = { false }): PendingOp = synchronized(lock) {
        ops.removeAll(replaceIf)
        val op = build(nextSeq++)
        ops.add(op)
        persistLocked()
        op
    }

    fun snapshot(): List<PendingOp> = synchronized(lock) { ops.toList() }
    fun hasPending(): Boolean = synchronized(lock) { ops.isNotEmpty() }

    /** Forget everything (sign-out or server change). */
    fun clear() = synchronized(lock) { ops.clear(); persistLocked() }

    // ---- enqueue ---------------------------------------------------------------------------

    /** Returns the temporary (negative) id the item has until it reaches the server. */
    fun enqueueShopAdd(listId: Int, name: String, quantity: String?, category: String?): Int {
        val op = add({ PendingOp(UUID.randomUUID().toString(), OpType.SHOP_ADD, it, now(), listId = listId, name = name, quantity = quantity, category = category, idemKey = UUID.randomUUID().toString()) })
        scheduleFlush(); return -op.seq
    }

    fun enqueueShopToggle(itemId: Int, checked: Boolean) {
        add({ PendingOp(UUID.randomUUID().toString(), OpType.SHOP_TOGGLE, it, now(), itemId = itemId, checked = checked) },
            replaceIf = { it.type == OpType.SHOP_TOGGLE && it.itemId == itemId })
        scheduleFlush()
    }

    fun enqueueShopDelete(itemId: Int) {
        if (itemId < 0) { removeBySeq(-itemId, OpType.SHOP_ADD); return }
        add({ PendingOp(UUID.randomUUID().toString(), OpType.SHOP_DELETE, it, now(), itemId = itemId) },
            replaceIf = { it.itemId == itemId && (it.type == OpType.SHOP_TOGGLE || it.type == OpType.SHOP_DELETE) })
        scheduleFlush()
    }

    fun enqueueTaskStatus(taskId: Int, status: String) {
        add({ PendingOp(UUID.randomUUID().toString(), OpType.TASK_STATUS, it, now(), taskId = taskId, status = status) },
            replaceIf = { it.type == OpType.TASK_STATUS && it.taskId == taskId })
        scheduleFlush()
    }

    fun enqueueTaskCreate(title: String, description: String?, dueDate: String?, dueTime: String?, priority: String?, category: String?, assignedTo: Int?) {
        add({ PendingOp(UUID.randomUUID().toString(), OpType.TASK_CREATE, it, now(), title = title, description = description, dueDate = dueDate, dueTime = dueTime, priority = priority, category = category, assignedTo = assignedTo) })
        scheduleFlush()
    }

    fun enqueueTaskDelete(taskId: Int) {
        if (taskId < 0) { removeBySeq(-taskId, OpType.TASK_CREATE); return }
        add({ PendingOp(UUID.randomUUID().toString(), OpType.TASK_DELETE, it, now(), taskId = taskId) },
            replaceIf = { it.taskId == taskId && (it.type == OpType.TASK_STATUS || it.type == OpType.TASK_DELETE) })
        scheduleFlush()
    }

    private fun removeBySeq(seq: Int, type: String) = synchronized(lock) {
        if (ops.removeAll { it.seq == seq && it.type == type }) persistLocked()
    }

    private fun now() = System.currentTimeMillis()

    // ---- overlay: show pending changes on top of cached/server data -----------------------------

    fun overlayItems(listId: Int, items: List<ShoppingItemDto>): List<ShoppingItemDto> {
        val pendingOps = snapshot()
        if (pendingOps.isEmpty()) return items
        var result = items
        for (op in pendingOps) when (op.type) {
            OpType.SHOP_TOGGLE -> result = result.map { if (it.id == op.itemId) it.copy(isChecked = if (op.checked == true) 1 else 0) else it }
            OpType.SHOP_DELETE -> result = result.filter { it.id != op.itemId }
            OpType.SHOP_ADD -> if (op.listId == listId) result = result + ShoppingItemDto(
                id = -op.seq, listId = listId, name = op.name.orEmpty(), quantity = op.quantity, category = op.category.orEmpty()
            )
        }
        return result
    }

    fun overlayTasks(statuses: List<String>?, tasks: List<TaskListItemDto>): List<TaskListItemDto> {
        val pendingOps = snapshot()
        if (pendingOps.isEmpty()) return tasks
        var result = tasks
        for (op in pendingOps) when (op.type) {
            OpType.TASK_STATUS -> result = result.map { if (it.id == op.taskId) it.copy(status = op.status ?: it.status) else it }
            OpType.TASK_DELETE -> result = result.filter { it.id != op.taskId }
            OpType.TASK_CREATE -> result = result + TaskListItemDto(
                id = -op.seq, title = op.title.orEmpty(), description = op.description, priority = op.priority ?: "none",
                category = op.category ?: "misc", status = "open", dueDate = op.dueDate, dueTime = op.dueTime, assignedTo = op.assignedTo
            )
        }
        // The visible filter (Open / Done) decides which tasks belong on screen.
        return if (statuses == null) result else result.filter { it.status in statuses }
    }

    // ---- sync ------------------------------------------------------------------------------------

    private enum class Outcome { DONE, DROP, STOP }

    /** Sends queued changes in order. Stops at the first one that cannot be sent because we are offline. Returns how many were sent. */
    suspend fun flush(): Int = flushMutex.withLock {
        var sent = 0
        while (true) {
            val op = synchronized(lock) { ops.firstOrNull() } ?: break
            when (execute(op)) {
                Outcome.STOP -> break
                Outcome.DROP -> { _dropped.value = _dropped.value + 1; remove(op) }
                Outcome.DONE -> { sent++; remove(op) }
            }
        }
        sent
    }

    private fun remove(op: PendingOp) = synchronized(lock) { if (ops.removeAll { it.id == op.id }) persistLocked() }

    private suspend fun execute(op: PendingOp): Outcome {
        return try {
            val api = apiClient.requireApi()
            when (op.type) {
                OpType.SHOP_ADD -> {
                    api.createShoppingItem(op.listId ?: return Outcome.DROP, op.idemKey ?: UUID.randomUUID().toString(),
                        ShoppingItemCreateRequestDto(op.name.orEmpty(), op.quantity, op.category)); Outcome.DONE
                }
                OpType.SHOP_TOGGLE -> {
                    val body: JsonObject = buildJsonObject { put("is_checked", if (op.checked == true) 1 else 0) }
                    api.updateShoppingItem(op.itemId ?: return Outcome.DROP, body); Outcome.DONE
                }
                OpType.SHOP_DELETE -> classify(api.deleteShoppingItem(op.itemId ?: return Outcome.DROP), okOn404 = true)
                OpType.TASK_STATUS -> { api.updateTaskStatus(op.taskId ?: return Outcome.DROP, TaskStatusRequestDto(op.status ?: return Outcome.DROP)); Outcome.DONE }
                OpType.TASK_CREATE -> classify(api.createTask(TaskCreateRequestDto(op.title.orEmpty(), op.description, op.dueDate, op.dueTime, op.priority, op.category, op.assignedTo)))
                OpType.TASK_DELETE -> classify(api.deleteTask(op.taskId ?: return Outcome.DROP), okOn404 = true)
                else -> Outcome.DROP
            }
        } catch (t: Throwable) {
            when {
                t is retrofit2.HttpException -> classifyCode(t.code(), okOn404 = op.type == OpType.SHOP_DELETE || op.type == OpType.TASK_DELETE)
                t is IOException -> Outcome.STOP
                t is dev.rostekus.yuvomi.data.net.AppError.Offline -> Outcome.STOP
                else -> Outcome.STOP
            }
        }
    }

    private fun classify(response: retrofit2.Response<okhttp3.ResponseBody>, okOn404: Boolean = false): Outcome =
        if (response.isSuccessful) Outcome.DONE else classifyCode(response.code(), okOn404)

    private fun classifyCode(code: Int, okOn404: Boolean): Outcome = when {
        code == 404 && okOn404 -> Outcome.DONE
        code == 408 || code == 429 || code >= 500 -> Outcome.STOP   // try again later
        code == 401 || code == 403 -> Outcome.STOP                   // sign-in or Cloudflare problem, keep the changes
        code in 400..499 -> Outcome.DROP                             // the server will never accept this change
        else -> Outcome.STOP
    }

    fun scheduleFlush() {
        val request = OneTimeWorkRequestBuilder<OfflineSyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork("yuvomi-offline-sync", ExistingWorkPolicy.REPLACE, request)
    }
}

class OfflineSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as YuvomiApp
        if (app.secretStore.getDeviceCredential().isNullOrBlank()) return Result.success()
        val sent = app.offlineQueue.flush()
        if (sent > 0) runCatching { dev.rostekus.yuvomi.widget.updateAllWidgets(applicationContext) }
        return if (app.offlineQueue.hasPending()) Result.retry() else Result.success()
    }
}

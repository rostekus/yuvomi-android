package dev.rostekus.yuvomi.data.repo

import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.net.AppError
import dev.rostekus.yuvomi.data.net.ErrorMapper
import dev.rostekus.yuvomi.data.net.TaskCreateRequestDto
import dev.rostekus.yuvomi.data.net.TaskDetailDto
import dev.rostekus.yuvomi.data.net.TaskDetailResponseDto
import dev.rostekus.yuvomi.data.net.TaskListItemDto
import dev.rostekus.yuvomi.data.net.TaskListResponseDto
import dev.rostekus.yuvomi.data.net.TaskOptionsResponseDto
import dev.rostekus.yuvomi.data.net.TaskStatusRequestDto
import dev.rostekus.yuvomi.data.net.TaskStatusResultDto
import dev.rostekus.yuvomi.data.net.TaskSubtaskCreateRequestDto
import dev.rostekus.yuvomi.data.net.isCloudflareBlocked
import dev.rostekus.yuvomi.data.store.JsonCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID
import dev.rostekus.yuvomi.data.db.AppDatabase
import dev.rostekus.yuvomi.data.db.isFresh
import dev.rostekus.yuvomi.data.db.markSynced
import dev.rostekus.yuvomi.data.db.toDto
import dev.rostekus.yuvomi.data.db.toRow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TaskRepository(
    private val apiClient: ApiClient,
    private val jsonCache: JsonCache,
    private val offlineQueue: dev.rostekus.yuvomi.data.offline.OfflineQueue? = null,
    private val db: AppDatabase
) {
    private val q get() = offlineQueue

    /** Tasks straight from the local database, with offline edits applied, filtered the way the screen asks. */
    fun observeTasks(assignedTo: Int?, statuses: List<String>?): kotlinx.coroutines.flow.Flow<List<TaskListItemDto>> =
        kotlinx.coroutines.flow.combine(db.tasks().observeAll(), q?.opsFlow ?: kotlinx.coroutines.flow.flowOf(emptyList())) { rows, _ ->
            val all = rows.map { it.toDto() }
            val withPending = q?.overlayTasks(null, all) ?: all
            withPending.filter { (assignedTo == null || it.assignedTo == assignedTo) && (statuses == null || it.status in statuses) }
        }.flowOn(Dispatchers.Default)

    fun tasksSyncedAt() = db.sync().observe(SYNC_TASKS)

    private val syncMutex = Mutex()

    /** Refreshes the local task list from the server. Skipped when the data is newer than [FRESH_MS] unless [force]. */
    suspend fun syncTasks(force: Boolean = false): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            if (!force && isFresh(db.sync(), SYNC_TASKS)) return@withLock Result.success(Unit)
            try {
                q?.takeIf { it.hasPending() }?.flush()
                val api = apiClient.requireApi()
                val open = api.getTasks(assignedTo = null, statuses = listOf("open", "in_progress")).data
                val done = api.getTasks(assignedTo = null, statuses = listOf("done")).data
                val all = (open + done).distinctBy { it.id }
                db.tasks().replaceAll(all.mapIndexed { index, task -> task.toRow(index) })
                markSynced(db.sync(), SYNC_TASKS)
                val now = System.currentTimeMillis()
                all.forEach { task ->
                    val detail = TaskDetailDto(
                        id = task.id, title = task.title, description = task.description, category = task.category,
                        priority = task.priority, status = task.status, dueDate = task.dueDate, dueTime = task.dueTime,
                        assignedTo = task.assignedTo, assignedName = task.assignedName, createdBy = task.createdBy,
                        locked = task.locked, externalRrule = task.externalRrule,
                        subtasks = task.subtasks.map { sub -> TaskListItemDto(id = sub.id, title = sub.title, status = sub.status) }
                    )
                    jsonCache.write(detailCacheKey(task.id), TaskDetailResponseDto.serializer(), TaskDetailResponseDto(detail), now)
                }
                Result.success(Unit)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                Result.failure(ErrorMapper.fromThrowable(t))
            }
        }
    }

    fun getCachedOptions(): CachedResult<TaskOptionsResponseDto>? {
        val cached = jsonCache.read(CACHE_OPTIONS_KEY, TaskOptionsResponseDto.serializer()) ?: return null
        return CachedResult(cached.data, isOffline = false, updatedAtEpochMs = cached.updatedAtEpochMs)
    }

    suspend fun refreshOptions(): Result<CachedResult<TaskOptionsResponseDto>> = withContext(Dispatchers.IO) {
        try {
            val response = apiClient.requireApi().getTaskOptions()
            val now = System.currentTimeMillis()
            jsonCache.write(CACHE_OPTIONS_KEY, TaskOptionsResponseDto.serializer(), response, now)
            Result.success(CachedResult(response, isOffline = false, updatedAtEpochMs = now))
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline) {
                val cached = jsonCache.read(CACHE_OPTIONS_KEY, TaskOptionsResponseDto.serializer())
                if (cached != null) {
                    return@withContext Result.success(
                        CachedResult(cached.data, isOffline = true, updatedAtEpochMs = cached.updatedAtEpochMs)
                    )
                }
            }
            Result.failure(mapped)
        }
    }

    fun getCachedTaskDetail(id: Int): CachedResult<TaskDetailDto>? {
        val cached = jsonCache.read(detailCacheKey(id), TaskDetailResponseDto.serializer()) ?: return null
        return CachedResult(cached.data.data, isOffline = false, updatedAtEpochMs = cached.updatedAtEpochMs)
    }

    suspend fun refreshTaskDetail(id: Int): Result<CachedResult<TaskDetailDto>> = withContext(Dispatchers.IO) {
        val key = detailCacheKey(id)
        try {
            val response = apiClient.requireApi().getTaskDetail(id)
            val now = System.currentTimeMillis()
            jsonCache.write(key, TaskDetailResponseDto.serializer(), response, now)
            Result.success(CachedResult(response.data, isOffline = false, updatedAtEpochMs = now))
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline) {
                val cached = jsonCache.read(key, TaskDetailResponseDto.serializer())
                if (cached != null) {
                    return@withContext Result.success(
                        CachedResult(cached.data.data, isOffline = true, updatedAtEpochMs = cached.updatedAtEpochMs)
                    )
                }
            }
            Result.failure(mapped)
        }
    }

    suspend fun createTask(
        title: String,
        description: String?,
        dueDate: String?,
        priority: String,
        category: String?,
        assignedTo: Int?,
        dueTime: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = apiClient.requireApi().createTask(
                TaskCreateRequestDto(
                    title = title.trim(),
                    description = description?.trim()?.takeIf { it.isNotEmpty() },
                    dueDate = dueDate?.trim()?.takeIf { it.isNotEmpty() },
                    dueTime = dueTime?.trim()?.takeIf { it.isNotEmpty() && !dueDate.isNullOrBlank() },
                    priority = priority.takeIf { it.isNotBlank() },
                    category = category?.takeIf { it.isNotBlank() },
                    assignedTo = assignedTo
                )
            )
            if (response.isCloudflareBlocked()) return@withContext Result.failure(AppError.CloudflareBlocked())
            if (!response.isSuccessful) return@withContext Result.failure(ErrorMapper.fromResponse(response))
            Result.success(Unit)
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline && q != null) {
                q!!.enqueueTaskCreate(title.trim(), description?.trim()?.takeIf { it.isNotEmpty() }, dueDate?.trim()?.takeIf { it.isNotEmpty() }, dueTime?.trim()?.takeIf { it.isNotEmpty() && !dueDate.isNullOrBlank() }, priority.takeIf { it.isNotBlank() }, category?.takeIf { it.isNotBlank() }, assignedTo)
                Result.success(Unit)
            } else Result.failure(mapped)
        }
    }

    suspend fun updateTaskDiff(
        original: TaskDetailDto,
        title: String,
        description: String?,
        dueDate: String?,
        priority: String,
        category: String,
        assignedTo: Int?,
        recurrenceRule: String? = original.recurrenceRule?.takeIf { original.isRecurring == 1 },
        dueTime: String? = original.dueTime
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmedTitle = title.trim()
        val normalizedDesc = description?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedDue = dueDate?.trim()?.takeIf { it.isNotEmpty() }

        val patch: JsonObject = buildJsonObject {
            if (trimmedTitle != original.title) put("title", trimmedTitle)
            if (normalizedDesc != original.description) {
                if (normalizedDesc == null) put("description", JsonNull) else put("description", normalizedDesc)
            }
            if (normalizedDue != original.dueDate) {
                if (normalizedDue == null) put("due_date", JsonNull) else put("due_date", normalizedDue)
            }
            val normalizedTime = dueTime?.trim()?.takeIf { it.isNotEmpty() && normalizedDue != null }
            if (normalizedTime != original.dueTime?.take(5)) {
                if (normalizedTime == null) put("due_time", JsonNull) else put("due_time", normalizedTime)
            }
            if (priority != original.priority) put("priority", priority)
            if (category != original.category) put("category", category)
            val oldRule = original.recurrenceRule?.takeIf { original.isRecurring == 1 }
            if (recurrenceRule != oldRule) {
                put("is_recurring", recurrenceRule != null)
                if (recurrenceRule == null) put("recurrence_rule", JsonNull) else put("recurrence_rule", recurrenceRule)
            }
            if (assignedTo != original.assignedTo) {
                if (assignedTo == null) put("assigned_to", JsonNull) else put("assigned_to", assignedTo)
            }
        }

        if (patch.isEmpty()) {
            return@withContext Result.success(Unit)
        }

        try {
            val response = apiClient.requireApi().updateTask(original.id, patch)
            if (response.isCloudflareBlocked()) return@withContext Result.failure(AppError.CloudflareBlocked())
            if (!response.isSuccessful) return@withContext Result.failure(ErrorMapper.fromResponse(response))
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(ErrorMapper.fromThrowable(t))
        }
    }

    suspend fun updateTaskStatus(id: Int, status: String): Result<TaskStatusResultDto> = withContext(Dispatchers.IO) {
        if (id < 0) return@withContext Result.failure(AppError.Server(0, null, "Still syncing this task. Try again in a moment."))
        try {
            val response = apiClient.requireApi().updateTaskStatus(id, TaskStatusRequestDto(status))
            Result.success(response.data)
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline && q != null) { q!!.enqueueTaskStatus(id, status); Result.success(TaskStatusResultDto(id, status)) } else Result.failure(mapped)
        }
    }

    suspend fun deleteTask(id: Int): Result<Unit> = withContext(Dispatchers.IO) {
        if (id < 0) { q?.enqueueTaskDelete(id); return@withContext Result.success(Unit) }
        try {
            val response = apiClient.requireApi().deleteTask(id)
            if (response.isCloudflareBlocked()) return@withContext Result.failure(AppError.CloudflareBlocked())
            if (!response.isSuccessful) return@withContext Result.failure(ErrorMapper.fromResponse(response))
            Result.success(Unit)
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline && q != null) { q!!.enqueueTaskDelete(id); Result.success(Unit) } else Result.failure(mapped)
        }
    }

    suspend fun addSubtask(parentId: Int, title: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = apiClient.requireApi().createSubtask(UUID.randomUUID().toString(), TaskSubtaskCreateRequestDto(title.trim(), parentId))
            when {
                response.isCloudflareBlocked() -> Result.failure(AppError.CloudflareBlocked())
                !response.isSuccessful -> Result.failure(ErrorMapper.fromResponse(response))
                else -> Result.success(Unit)
            }
        } catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    suspend fun comments(id: Int) = withContext(Dispatchers.IO) {
        try { Result.success(apiClient.requireApi().getTaskComments(id).data) }
        catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    suspend fun addComment(id: Int, comment: String) = withContext(Dispatchers.IO) {
        try {
            val body = buildJsonObject { put("comment", comment.trim()) }
            Result.success(apiClient.requireApi().createTaskComment(id, UUID.randomUUID().toString(), body).data)
        } catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    suspend fun createRecurringTask(
        title: String, description: String?, dueDate: String?, priority: String, category: String?, assignedTo: Int?,
        recurrenceRule: String, fromCompletion: Boolean, dueTime: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val body = buildJsonObject {
                put("title", title.trim())
                if (!description.isNullOrBlank()) put("description", description.trim())
                if (!dueDate.isNullOrBlank()) put("due_date", dueDate.trim())
                if (!dueDate.isNullOrBlank() && !dueTime.isNullOrBlank()) put("due_time", dueTime.trim())
                put("priority", priority)
                if (!category.isNullOrBlank()) put("category", category)
                if (assignedTo != null) put("assigned_to", assignedTo)
                put("is_recurring", true)
                put("recurrence_rule", recurrenceRule)
                put("recurrence_from_completion", fromCompletion)
            }
            val response = apiClient.requireApi().createTaskAdvanced(UUID.randomUUID().toString(), body)
            if (response.isCloudflareBlocked()) Result.failure(AppError.CloudflareBlocked())
            else if (!response.isSuccessful) Result.failure(ErrorMapper.fromResponse(response))
            else Result.success(Unit)
        } catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    suspend fun updateTaskRecurrence(original: TaskDetailDto, recurrenceRule: String?): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            updateTaskDiff(original, original.title, original.description, original.dueDate, original.priority, original.category, original.assignedTo, recurrenceRule)
        } catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    companion object {
        private const val CACHE_OPTIONS_KEY = "task_options"
        private const val SYNC_TASKS = "tasks"
        private fun detailCacheKey(id: Int) = "task_detail_$id"
    }
}

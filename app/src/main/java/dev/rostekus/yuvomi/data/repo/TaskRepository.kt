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
import dev.rostekus.yuvomi.data.net.isCloudflareBlocked
import dev.rostekus.yuvomi.data.store.JsonCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TaskRepository(
    private val apiClient: ApiClient,
    private val jsonCache: JsonCache
) {
    fun getCachedTasks(assignedTo: Int?, statuses: List<String>?): CachedResult<List<TaskListItemDto>>? {
        val cached = jsonCache.read(tasksCacheKey(assignedTo, statuses), TaskListResponseDto.serializer())
            ?: return null
        return CachedResult(cached.data.data, isOffline = false, updatedAtEpochMs = cached.updatedAtEpochMs)
    }

    suspend fun refreshTasks(
        assignedTo: Int?,
        statuses: List<String>?
    ): Result<CachedResult<List<TaskListItemDto>>> = withContext(Dispatchers.IO) {
        val key = tasksCacheKey(assignedTo, statuses)
        try {
            val response = apiClient.requireApi().getTasks(assignedTo = assignedTo, statuses = statuses)
            val now = System.currentTimeMillis()
            jsonCache.write(key, TaskListResponseDto.serializer(), response, now)
            Result.success(CachedResult(response.data, isOffline = false, updatedAtEpochMs = now))
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline) {
                val cached = jsonCache.read(key, TaskListResponseDto.serializer())
                if (cached != null) {
                    return@withContext Result.success(
                        CachedResult(cached.data.data, isOffline = true, updatedAtEpochMs = cached.updatedAtEpochMs)
                    )
                }
            }
            Result.failure(mapped)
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
        assignedTo: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = apiClient.requireApi().createTask(
                TaskCreateRequestDto(
                    title = title.trim(),
                    description = description?.trim()?.takeIf { it.isNotEmpty() },
                    dueDate = dueDate?.trim()?.takeIf { it.isNotEmpty() },
                    priority = priority.takeIf { it.isNotBlank() },
                    category = category?.takeIf { it.isNotBlank() },
                    assignedTo = assignedTo
                )
            )
            if (response.isCloudflareBlocked()) return@withContext Result.failure(AppError.CloudflareBlocked())
            if (!response.isSuccessful) return@withContext Result.failure(ErrorMapper.fromResponse(response))
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(ErrorMapper.fromThrowable(t))
        }
    }

    suspend fun updateTaskDiff(
        original: TaskDetailDto,
        title: String,
        description: String?,
        dueDate: String?,
        priority: String,
        category: String,
        assignedTo: Int?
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
            if (priority != original.priority) put("priority", priority)
            if (category != original.category) put("category", category)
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
        try {
            val response = apiClient.requireApi().updateTaskStatus(id, TaskStatusRequestDto(status))
            Result.success(response.data)
        } catch (t: Throwable) {
            Result.failure(ErrorMapper.fromThrowable(t))
        }
    }

    suspend fun deleteTask(id: Int): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = apiClient.requireApi().deleteTask(id)
            if (response.isCloudflareBlocked()) return@withContext Result.failure(AppError.CloudflareBlocked())
            if (!response.isSuccessful) return@withContext Result.failure(ErrorMapper.fromResponse(response))
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(ErrorMapper.fromThrowable(t))
        }
    }

    companion object {
        private const val CACHE_OPTIONS_KEY = "task_options"
        private fun tasksCacheKey(assignedTo: Int?, statuses: List<String>?): String {
            val who = assignedTo?.toString() ?: "all"
            val st = statuses?.joinToString("_") ?: "all"
            return "tasks_${who}_$st"
        }

        private fun detailCacheKey(id: Int) = "task_detail_$id"
    }
}

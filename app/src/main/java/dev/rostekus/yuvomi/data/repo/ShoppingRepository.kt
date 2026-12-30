package dev.rostekus.yuvomi.data.repo

import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.net.AppError
import dev.rostekus.yuvomi.data.net.ErrorMapper
import dev.rostekus.yuvomi.data.net.ShoppingItemCreateRequestDto
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import dev.rostekus.yuvomi.data.net.ShoppingItemsResponseDto
import dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto
import dev.rostekus.yuvomi.data.net.ShoppingListsResponseDto
import dev.rostekus.yuvomi.data.net.ShoppingSuggestionDto
import dev.rostekus.yuvomi.data.net.ShoppingCategoryDto
import dev.rostekus.yuvomi.data.net.isCloudflareBlocked
import dev.rostekus.yuvomi.data.store.JsonCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

class ShoppingRepository(
    private val apiClient: ApiClient,
    private val jsonCache: JsonCache,
    private val offlineQueue: dev.rostekus.yuvomi.data.offline.OfflineQueue? = null
) {
    private val q get() = offlineQueue
    private fun pendingItems(listId: Int, items: List<ShoppingItemDto>) = q?.overlayItems(listId, items) ?: items
    private fun withPending(listId: Int, r: ShoppingItemsResponseDto) = if (q == null) r else r.copy(data = pendingItems(listId, r.data))

    fun getCachedLists(): CachedResult<List<ShoppingListSummaryDto>>? {
        val cached = jsonCache.read(CACHE_LISTS_KEY, ShoppingListsResponseDto.serializer()) ?: return null
        return CachedResult(cached.data.data, isOffline = false, updatedAtEpochMs = cached.updatedAtEpochMs)
    }

    suspend fun refreshLists(): Result<CachedResult<List<ShoppingListSummaryDto>>> = withContext(Dispatchers.IO) {
        try {
            val response = apiClient.requireApi().getShoppingLists()
            val now = System.currentTimeMillis()
            jsonCache.write(CACHE_LISTS_KEY, ShoppingListsResponseDto.serializer(), response, now)
            Result.success(CachedResult(response.data, isOffline = false, updatedAtEpochMs = now))
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline) {
                val cached = jsonCache.read(CACHE_LISTS_KEY, ShoppingListsResponseDto.serializer())
                if (cached != null) {
                    return@withContext Result.success(
                        CachedResult(cached.data.data, isOffline = true, updatedAtEpochMs = cached.updatedAtEpochMs)
                    )
                }
            }
            Result.failure(mapped)
        }
    }

    fun getCachedItems(listId: Int): CachedResult<ShoppingItemsResponseDto>? {
        val cached = jsonCache.read(itemsCacheKey(listId), ShoppingItemsResponseDto.serializer()) ?: return null
        return CachedResult(withPending(listId, cached.data), isOffline = false, updatedAtEpochMs = cached.updatedAtEpochMs)
    }

    suspend fun refreshItems(listId: Int): Result<CachedResult<ShoppingItemsResponseDto>> = withContext(Dispatchers.IO) {
        try {
            q?.takeIf { it.hasPending() }?.flush()
            val response = apiClient.requireApi().getShoppingItems(listId)
            val now = System.currentTimeMillis()
            jsonCache.write(itemsCacheKey(listId), ShoppingItemsResponseDto.serializer(), response, now)
            Result.success(CachedResult(withPending(listId, response), isOffline = false, updatedAtEpochMs = now))
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline) {
                val cached = jsonCache.read(itemsCacheKey(listId), ShoppingItemsResponseDto.serializer())
                if (cached != null) {
                    return@withContext Result.success(
                        CachedResult(withPending(listId, cached.data), isOffline = true, updatedAtEpochMs = cached.updatedAtEpochMs)
                    )
                }
            }
            Result.failure(mapped)
        }
    }

    suspend fun addItem(
        listId: Int,
        name: String,
        quantity: String?,
        category: String?
    ): Result<ShoppingItemDto> = withContext(Dispatchers.IO) {
        try {
            val key = UUID.randomUUID().toString()
            val response = apiClient.requireApi().createShoppingItem(
                listId = listId,
                idempotencyKey = key,
                request = ShoppingItemCreateRequestDto(
                    name = name.trim(),
                    quantity = quantity?.trim()?.takeIf { it.isNotEmpty() },
                    category = category?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
            Result.success(response.data)
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline && q != null) {
                val tempId = q!!.enqueueShopAdd(listId, name.trim(), quantity?.trim()?.takeIf { it.isNotEmpty() }, category?.trim()?.takeIf { it.isNotEmpty() })
                Result.success(ShoppingItemDto(id = tempId, listId = listId, name = name.trim()))
            } else Result.failure(mapped)
        }
    }

    suspend fun toggleChecked(itemId: Int, checked: Boolean): Result<ShoppingItemDto> = withContext(Dispatchers.IO) {
        if (itemId < 0) return@withContext Result.failure(AppError.Server(0, null, "Still syncing this item. Try again in a moment."))
        try {
            val body: JsonObject = buildJsonObject {
                put("is_checked", if (checked) 1 else 0)
            }
            val response = apiClient.requireApi().updateShoppingItem(itemId, body)
            Result.success(response.data)
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline && q != null) {
                q!!.enqueueShopToggle(itemId, checked)
                Result.success(ShoppingItemDto(id = itemId, listId = 0, name = "", isChecked = if (checked) 1 else 0))
            } else Result.failure(mapped)
        }
    }

    suspend fun editItem(itemId: Int, name: String, quantity: String?): Result<ShoppingItemDto> = withContext(Dispatchers.IO) {
        try {
            val trimmedQty = quantity?.trim()
            val body: JsonObject = buildJsonObject {
                put("name", name.trim())
                if (trimmedQty.isNullOrEmpty()) {
                    put("quantity", JsonNull)
                } else {
                    put("quantity", trimmedQty)
                }
            }
            val response = apiClient.requireApi().updateShoppingItem(itemId, body)
            Result.success(response.data)
        } catch (t: Throwable) {
            Result.failure(ErrorMapper.fromThrowable(t))
        }
    }

    suspend fun deleteItem(itemId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        if (itemId < 0) { q?.enqueueShopDelete(itemId); return@withContext Result.success(Unit) }
        try {
            val response = apiClient.requireApi().deleteShoppingItem(itemId)
            if (response.isCloudflareBlocked()) return@withContext Result.failure(AppError.CloudflareBlocked())
            if (!response.isSuccessful) return@withContext Result.failure(ErrorMapper.fromResponse(response))
            Result.success(Unit)
        } catch (t: Throwable) {
            val mapped = ErrorMapper.fromThrowable(t)
            if (mapped is AppError.Offline && q != null) { q!!.enqueueShopDelete(itemId); Result.success(Unit) } else Result.failure(mapped)
        }
    }

    suspend fun clearChecked(listId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = apiClient.requireApi().clearCheckedShoppingItems(listId)
            if (response.isCloudflareBlocked()) return@withContext Result.failure(AppError.CloudflareBlocked())
            if (!response.isSuccessful) return@withContext Result.failure(ErrorMapper.fromResponse(response))
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(ErrorMapper.fromThrowable(t))
        }
    }

    suspend fun suggestions(query: String): Result<List<ShoppingSuggestionDto>> = withContext(Dispatchers.IO) {
        try { Result.success(apiClient.requireApi().getShoppingSuggestions(query).data) }
        catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    suspend fun categories(): Result<List<ShoppingCategoryDto>> = withContext(Dispatchers.IO) {
        try { Result.success(apiClient.requireApi().getShoppingCategories().data) }
        catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    suspend fun createList(name: String): Result<Unit> = listMutation {
        apiClient.requireApi().createShoppingList(UUID.randomUUID().toString(), buildJsonObject { put("name", name.trim()) })
    }

    suspend fun renameList(id: Int, name: String): Result<Unit> = listMutation {
        apiClient.requireApi().renameShoppingList(id, buildJsonObject { put("name", name.trim()) })
    }

    suspend fun deleteList(id: Int): Result<Unit> = listMutation { apiClient.requireApi().deleteShoppingList(id) }

    private suspend fun listMutation(block: suspend () -> retrofit2.Response<okhttp3.ResponseBody>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = block()
            when {
                response.isCloudflareBlocked() -> Result.failure(AppError.CloudflareBlocked())
                response.isSuccessful -> Result.success(Unit)
                else -> Result.failure(ErrorMapper.fromResponse(response))
            }
        } catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    companion object {
        private const val CACHE_LISTS_KEY = "shopping_lists"
        private fun itemsCacheKey(listId: Int) = "shopping_items_$listId"
    }
}

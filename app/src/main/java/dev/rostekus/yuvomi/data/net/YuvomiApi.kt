package dev.rostekus.yuvomi.data.net

import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface YuvomiApi {
    @Headers("X-Skip-Auth: true")
    @GET("api/v1/version")
    suspend fun getVersion(): Response<ResponseBody>

    @Headers("X-Skip-Auth: true")
    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequestDto): Response<ResponseBody>

    @Headers("X-Skip-Auth: true")
    @POST("api/v1/auth/devices")
    suspend fun createDevice(
        @Header("X-CSRF-Token") csrfToken: String,
        @Body request: DeviceCreateRequestDto
    ): Response<ResponseBody>

    @Headers("X-Skip-Auth: true")
    @POST("api/v1/auth/logout")
    suspend fun logout(
        @Header("X-CSRF-Token") csrfToken: String
    ): Response<ResponseBody>

    @DELETE("api/v1/auth/devices/current")
    suspend fun revokeCurrentDevice(): Response<ResponseBody>

    // Shopping
    @GET("api/v1/shopping")
    suspend fun getShoppingLists(): ShoppingListsResponseDto

    @GET("api/v1/shopping/{listId}/items")
    suspend fun getShoppingItems(@Path("listId") listId: Int): ShoppingItemsResponseDto

    @POST("api/v1/shopping/{listId}/items")
    suspend fun createShoppingItem(
        @Path("listId") listId: Int,
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body request: ShoppingItemCreateRequestDto
    ): ShoppingItemResponseDto

    @PATCH("api/v1/shopping/items/{itemId}")
    suspend fun updateShoppingItem(
        @Path("itemId") itemId: Int,
        @Body request: JsonObject
    ): ShoppingItemResponseDto

    @DELETE("api/v1/shopping/items/{itemId}")
    suspend fun deleteShoppingItem(@Path("itemId") itemId: Int): Response<ResponseBody>

    @DELETE("api/v1/shopping/{listId}/items/checked")
    suspend fun clearCheckedShoppingItems(@Path("listId") listId: Int): Response<ResponseBody>

    // Tasks
    @GET("api/v1/tasks")
    suspend fun getTasks(
        @Query("assigned_to") assignedTo: Int? = null,
        @Query("status") statuses: List<String>? = null
    ): TaskListResponseDto

    @GET("api/v1/tasks/meta/options")
    suspend fun getTaskOptions(): TaskOptionsResponseDto

    @GET("api/v1/tasks/{id}")
    suspend fun getTaskDetail(@Path("id") id: Int): TaskDetailResponseDto

    @POST("api/v1/tasks")
    suspend fun createTask(@Body request: TaskCreateRequestDto): Response<ResponseBody>

    @PUT("api/v1/tasks/{id}")
    suspend fun updateTask(
        @Path("id") id: Int,
        @Body request: JsonObject
    ): Response<ResponseBody>

    @PATCH("api/v1/tasks/{id}/status")
    suspend fun updateTaskStatus(
        @Path("id") id: Int,
        @Body request: TaskStatusRequestDto
    ): TaskStatusResponseDto

    @DELETE("api/v1/tasks/{id}")
    suspend fun deleteTask(@Path("id") id: Int): Response<ResponseBody>
}

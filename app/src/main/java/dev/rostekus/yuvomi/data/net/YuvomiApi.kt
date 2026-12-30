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

    @POST("api/v1/shopping")
    suspend fun createShoppingList(@Header("Idempotency-Key") key: String, @Body body: JsonObject): Response<ResponseBody>

    @PUT("api/v1/shopping/{listId}")
    suspend fun renameShoppingList(@Path("listId") listId: Int, @Body body: JsonObject): Response<ResponseBody>

    @DELETE("api/v1/shopping/{listId}")
    suspend fun deleteShoppingList(@Path("listId") listId: Int): Response<ResponseBody>

    @GET("api/v1/shopping/suggestions")
    suspend fun getShoppingSuggestions(@Query("q") query: String): ShoppingSuggestionsResponseDto

    @GET("api/v1/shopping/categories")
    suspend fun getShoppingCategories(): ShoppingCategoriesResponseDto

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

    @POST("api/v1/tasks")
    suspend fun createTaskAdvanced(@Header("Idempotency-Key") key: String, @Body request: JsonObject): Response<ResponseBody>

    @POST("api/v1/tasks")
    suspend fun createSubtask(@Header("Idempotency-Key") key: String, @Body request: TaskSubtaskCreateRequestDto): Response<ResponseBody>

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

    @GET("api/v1/tasks/{id}/comments")
    suspend fun getTaskComments(@Path("id") id: Int): TaskCommentsResponseDto

    @POST("api/v1/tasks/{id}/comments")
    suspend fun createTaskComment(@Path("id") id: Int, @Header("Idempotency-Key") key: String, @Body body: JsonObject): TaskCommentResponseDto

    @PATCH("api/v1/tasks/{id}/comments/{commentId}")
    suspend fun updateTaskComment(@Path("id") id: Int, @Path("commentId") commentId: Int, @Body body: JsonObject): TaskCommentResponseDto

    @DELETE("api/v1/tasks/{id}/comments/{commentId}")
    suspend fun deleteTaskComment(@Path("id") id: Int, @Path("commentId") commentId: Int): Response<ResponseBody>

    // Dashboard
    @GET("api/v1/dashboard")
    suspend fun getDashboard(): DashboardResponseDto

    // Notes
    @GET("api/v1/notes")
    suspend fun getNotes(): NotesResponseDto

    @POST("api/v1/notes")
    suspend fun createNote(@Header("Idempotency-Key") key: String, @Body body: JsonObject): NoteResponseDto

    @PUT("api/v1/notes/{id}")
    suspend fun updateNote(@Path("id") id: Int, @Body body: JsonObject): NoteResponseDto

    @DELETE("api/v1/notes/{id}")
    suspend fun deleteNote(@Path("id") id: Int): Response<ResponseBody>

    @PATCH("api/v1/notes/{id}/pin")
    suspend fun toggleNotePin(@Path("id") id: Int, @Body body: JsonObject = JsonObject(emptyMap())): Response<ResponseBody>

    @PATCH("api/v1/notes/{id}/check")
    suspend fun checkNoteLine(@Path("id") id: Int, @Body body: JsonObject): NoteResponseDto

    @GET("api/v1/notes/categories")
    suspend fun getNoteCategories(): NoteCategoriesResponseDto

    // Calendar
    @GET("api/v1/calendar")
    suspend fun getCalendar(@Query("from") from: String, @Query("to") to: String): CalendarResponseDto

    @GET("api/v1/calendar/calendars")
    suspend fun getCalendars(): LocalCalendarsResponseDto

    @POST("api/v1/calendar")
    suspend fun createCalendarEvent(@Header("Idempotency-Key") key: String, @Body body: JsonObject): CalendarEventResponseDto

    @PUT("api/v1/calendar/{id}")
    suspend fun updateCalendarEvent(@Path("id") id: Int, @Body body: JsonObject): CalendarEventResponseDto

    @DELETE("api/v1/calendar/{id}")
    suspend fun deleteCalendarEvent(@Path("id") id: Int): Response<ResponseBody>

    @PUT("api/v1/calendar/{seriesId}/occurrences/{recurrenceId}")
    suspend fun updateCalendarOccurrence(@Path("seriesId") seriesId: Int, @Path("recurrenceId", encoded = true) recurrenceId: String, @Body body: JsonObject): CalendarEventResponseDto

    @PUT("api/v1/calendar/{seriesId}/occurrences/{recurrenceId}/following")
    suspend fun updateCalendarFollowing(@Path("seriesId") seriesId: Int, @Path("recurrenceId", encoded = true) recurrenceId: String, @Body body: JsonObject): CalendarEventResponseDto

    @DELETE("api/v1/calendar/{seriesId}/occurrences/{recurrenceId}")
    suspend fun deleteCalendarOccurrence(@Path("seriesId") seriesId: Int, @Path("recurrenceId", encoded = true) recurrenceId: String): Response<ResponseBody>

    @DELETE("api/v1/calendar/{seriesId}/occurrences/{recurrenceId}/following")
    suspend fun deleteCalendarFollowing(@Path("seriesId") seriesId: Int, @Path("recurrenceId", encoded = true) recurrenceId: String): Response<ResponseBody>

    // Meals / recipes
    @GET("api/v1/meals")
    suspend fun getMeals(@Query("week") week: String): MealsResponseDto

    @POST("api/v1/meals")
    suspend fun createMeal(@Header("Idempotency-Key") key: String, @Body body: JsonObject): MealResponseDto

    @PUT("api/v1/meals/{id}")
    suspend fun updateMeal(@Path("id") id: Int, @Query("scope") scope: String = "single", @Body body: JsonObject): MealResponseDto

    @DELETE("api/v1/meals/{id}")
    suspend fun deleteMeal(@Path("id") id: Int, @Query("scope") scope: String = "single"): Response<ResponseBody>

    @POST("api/v1/meals/{id}/to-shopping-list")
    suspend fun sendMealToShopping(@Path("id") id: Int, @Header("Idempotency-Key") key: String, @Body body: JsonObject): Response<ResponseBody>

    @POST("api/v1/meals/week-to-shopping-list")
    suspend fun sendWeekToShopping(@Header("Idempotency-Key") key: String, @Body body: JsonObject): Response<ResponseBody>

    @GET("api/v1/recipes")
    suspend fun getRecipes(): RecipesResponseDto

    @POST("api/v1/recipes")
    suspend fun createRecipe(@Header("Idempotency-Key") key: String, @Body body: JsonObject): RecipeResponseDto

    @PUT("api/v1/recipes/{id}")
    suspend fun updateRecipe(@Path("id") id: Int, @Body body: JsonObject): RecipeResponseDto

    @DELETE("api/v1/recipes/{id}")
    suspend fun deleteRecipe(@Path("id") id: Int): Response<ResponseBody>

    @POST("api/v1/recipes/from-url")
    suspend fun importRecipe(@Header("Idempotency-Key") key: String, @Body body: JsonObject): Response<ResponseBody>

    @POST("api/v1/recipes/{id}/to-shopping-list")
    suspend fun sendRecipeToShopping(@Path("id") id: Int, @Header("Idempotency-Key") key: String, @Body body: JsonObject): Response<ResponseBody>

    @GET("api/v1/recipes/{id}/image")
    suspend fun getRecipeImage(@Path("id") id: Int): Response<ResponseBody>

    @GET("api/v1/reminders/upcoming")
    suspend fun getUpcomingReminders(@Query("from") from: String, @Query("to") to: String): UpcomingRemindersResponseDto
}

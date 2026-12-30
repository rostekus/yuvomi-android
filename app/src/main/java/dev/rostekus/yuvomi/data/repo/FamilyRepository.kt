package dev.rostekus.yuvomi.data.repo

import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.net.DashboardResponseDto
import dev.rostekus.yuvomi.data.net.ErrorMapper
import dev.rostekus.yuvomi.data.net.MealsResponseDto
import dev.rostekus.yuvomi.data.net.RecipesResponseDto
import dev.rostekus.yuvomi.data.net.isCloudflareBlocked
import dev.rostekus.yuvomi.data.store.JsonCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.put
import java.util.UUID

/** Cached reads and authenticated writes for the family modules added to the app. */
class FamilyRepository(private val api: ApiClient, private val cache: JsonCache) {
    private suspend fun <T> read(key: String, serializer: KSerializer<T>, fetch: suspend () -> T): Result<CachedResult<T>> =
        withContext(Dispatchers.IO) {
            try {
                val value = fetch()
                val now = System.currentTimeMillis()
                cache.write(key, serializer, value, now)
                Result.success(CachedResult(value, false, now))
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val mapped = ErrorMapper.fromThrowable(t)
                val old = cache.read(key, serializer)
                if (old != null && mapped is dev.rostekus.yuvomi.data.net.AppError.Offline) {
                    Result.success(CachedResult(old.data, true, old.updatedAtEpochMs))
                } else Result.failure(mapped)
            }
        }

    private suspend fun <T> mutation(block: suspend () -> T): Result<T> = withContext(Dispatchers.IO) {
        try { Result.success(block()) } catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    private suspend fun checkedMutation(block: suspend () -> retrofit2.Response<okhttp3.ResponseBody>): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val response = block()
            when {
                response.isCloudflareBlocked() -> Result.failure(dev.rostekus.yuvomi.data.net.AppError.CloudflareBlocked())
                response.isSuccessful -> Result.success(Unit)
                else -> Result.failure(ErrorMapper.fromResponse(response))
            }
        } catch (t: Throwable) { Result.failure(ErrorMapper.fromThrowable(t)) }
    }

    suspend fun dashboard() = read("dashboard", DashboardResponseDto.serializer()) { api.requireApi().getDashboard() }
    fun cachedDashboard(): CachedResult<DashboardResponseDto>? = cache.read("dashboard", DashboardResponseDto.serializer())?.let { CachedResult(it.data, true, it.updatedAtEpochMs) }
    suspend fun notes() = read("notes", dev.rostekus.yuvomi.data.net.NotesResponseDto.serializer()) { api.requireApi().getNotes() }
    fun cachedNotes(): CachedResult<dev.rostekus.yuvomi.data.net.NotesResponseDto>? = cache.read("notes", dev.rostekus.yuvomi.data.net.NotesResponseDto.serializer())?.let {
        CachedResult(it.data, true, it.updatedAtEpochMs)
    }
    suspend fun calendars(from: String, to: String) = read("calendar_${from}_$to", dev.rostekus.yuvomi.data.net.CalendarResponseDto.serializer()) { api.requireApi().getCalendar(from, to) }
    fun cachedCalendars(from: String, to: String): CachedResult<dev.rostekus.yuvomi.data.net.CalendarResponseDto>? = cache.read("calendar_${from}_$to", dev.rostekus.yuvomi.data.net.CalendarResponseDto.serializer())?.let {
        CachedResult(it.data, true, it.updatedAtEpochMs)
    }
    suspend fun meals(week: String) = read("meals_$week", MealsResponseDto.serializer()) { api.requireApi().getMeals(week) }
    suspend fun shoppingLists() = mutation { api.requireApi().getShoppingLists().data }
    fun cachedMeals(week: String): CachedResult<MealsResponseDto>? = cache.read("meals_$week", MealsResponseDto.serializer())?.let { CachedResult(it.data, true, it.updatedAtEpochMs) }
    suspend fun recipes() = read("recipes", RecipesResponseDto.serializer()) { api.requireApi().getRecipes() }
    fun cachedRecipes(): CachedResult<RecipesResponseDto>? = cache.read("recipes", RecipesResponseDto.serializer())?.let { CachedResult(it.data, true, it.updatedAtEpochMs) }

    suspend fun createNote(body: kotlinx.serialization.json.JsonObject) = mutation { api.requireApi().createNote(UUID.randomUUID().toString(), body) }
    suspend fun updateNote(id: Int, body: kotlinx.serialization.json.JsonObject) = mutation { api.requireApi().updateNote(id, body) }
    suspend fun deleteNote(id: Int) = checkedMutation { api.requireApi().deleteNote(id) }
    suspend fun pinNote(id: Int) = checkedMutation { api.requireApi().toggleNotePin(id) }
    suspend fun checkNote(id: Int, body: kotlinx.serialization.json.JsonObject) = mutation { api.requireApi().checkNoteLine(id, body) }
    suspend fun categories() = mutation { api.requireApi().getNoteCategories().data }

    suspend fun createEvent(body: kotlinx.serialization.json.JsonObject) = mutation { api.requireApi().createCalendarEvent(UUID.randomUUID().toString(), body) }
    suspend fun updateEvent(id: Int, body: kotlinx.serialization.json.JsonObject) = mutation { api.requireApi().updateCalendarEvent(id, body) }
    suspend fun deleteEvent(id: Int) = checkedMutation { api.requireApi().deleteCalendarEvent(id) }
    suspend fun deleteOccurrence(id: Int, recurrenceId: String) = checkedMutation { api.requireApi().deleteCalendarOccurrence(id, recurrenceId) }
    suspend fun deleteFollowing(id: Int, recurrenceId: String) = checkedMutation { api.requireApi().deleteCalendarFollowing(id, recurrenceId) }
    suspend fun updateOccurrence(id: Int, recurrenceId: String, body: kotlinx.serialization.json.JsonObject) = mutation {
        api.requireApi().updateCalendarOccurrence(id, recurrenceId, body)
    }
    suspend fun updateFollowing(id: Int, recurrenceId: String, body: kotlinx.serialization.json.JsonObject) = mutation {
        api.requireApi().updateCalendarFollowing(id, recurrenceId, body)
    }

    suspend fun createMeal(body: kotlinx.serialization.json.JsonObject) = mutation { api.requireApi().createMeal(UUID.randomUUID().toString(), body) }
    suspend fun deleteMeal(id: Int) = checkedMutation { api.requireApi().deleteMeal(id) }
    suspend fun sendMealToShopping(mealId: Int, listId: Int) = checkedMutation {
        api.requireApi().sendMealToShopping(mealId, UUID.randomUUID().toString(), kotlinx.serialization.json.buildJsonObject { put("listId", listId) })
    }
    suspend fun sendWeekToShopping(week: String, listId: Int) = checkedMutation {
        api.requireApi().sendWeekToShopping(UUID.randomUUID().toString(), kotlinx.serialization.json.buildJsonObject {
            put("listId", listId); put("week", week)
        })
    }
    suspend fun createRecipe(body: kotlinx.serialization.json.JsonObject) = mutation { api.requireApi().createRecipe(UUID.randomUUID().toString(), body) }
    suspend fun updateRecipe(id: Int, recipe: dev.rostekus.yuvomi.data.net.RecipeDto) = mutation {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("title", recipe.title)
            recipe.notes?.let { put("notes", it) } ?: put("notes", kotlinx.serialization.json.JsonNull)
            recipe.recipeUrl?.let { put("recipe_url", it) } ?: put("recipe_url", kotlinx.serialization.json.JsonNull)
            recipe.preparation?.let { put("preparation", it) } ?: put("preparation", kotlinx.serialization.json.JsonNull)
            recipe.servings?.let { put("servings", it) } ?: put("servings", kotlinx.serialization.json.JsonNull)
            put("meal_types", kotlinx.serialization.json.JsonArray(recipe.mealTypes.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            put("ingredients", kotlinx.serialization.json.JsonArray(recipe.ingredients.map { ingredient ->
                kotlinx.serialization.json.buildJsonObject {
                    put("name", ingredient.name)
                    ingredient.quantity?.let { put("quantity", it) }
                    ingredient.category?.let { put("category", it) }
                }
            }))
        }
        api.requireApi().updateRecipe(id, body)
    }
    suspend fun deleteRecipe(id: Int) = checkedMutation { api.requireApi().deleteRecipe(id) }
    suspend fun sendRecipeToShopping(recipeId: Int, listId: Int) = checkedMutation {
        api.requireApi().sendRecipeToShopping(recipeId, UUID.randomUUID().toString(), kotlinx.serialization.json.buildJsonObject { put("listId", listId) })
    }

}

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
import dev.rostekus.yuvomi.data.db.AppDatabase
import dev.rostekus.yuvomi.data.db.isFresh
import dev.rostekus.yuvomi.data.db.markSynced
import dev.rostekus.yuvomi.data.db.toDto
import dev.rostekus.yuvomi.data.db.toRow
import dev.rostekus.yuvomi.data.net.CalendarEventDto
import dev.rostekus.yuvomi.data.net.NoteDto
import dev.rostekus.yuvomi.data.net.RecipeDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Cached reads and authenticated writes for the family modules added to the app. */
class FamilyRepository(private val api: ApiClient, private val cache: JsonCache, private val db: AppDatabase) {
    private val syncMutex = Mutex()

    // ---- local-first reads: screens observe the database, sync* refreshes it from the server ----------

    fun observeNotes(): Flow<List<NoteDto>> = db.notes().observeAll().map { rows -> rows.map { it.toDto() } }.flowOn(Dispatchers.Default)
    fun notesSyncedAt() = db.sync().observe("notes")
    suspend fun syncNotes(force: Boolean = false): Result<Unit> = syncList("notes", force) {
        db.notes().replaceAll(api.requireApi().getNotes().data.mapIndexed { i, n -> n.toRow(i) })
    }

    fun recipesSyncedAt() = db.sync().observe("recipes")
    fun observeRecipes(): Flow<List<RecipeDto>> = db.recipes().observeAll().map { rows -> rows.map { it.toDto() } }.flowOn(Dispatchers.Default)
    suspend fun syncRecipes(force: Boolean = false): Result<Unit> = syncList("recipes", force) {
        db.recipes().replaceAll(api.requireApi().getRecipes().data.mapIndexed { i, r -> r.toRow(i) })
    }

    /** Events overlapping [from, to] (yyyy-MM-dd), from the local database. */
    fun observeEvents(from: String, to: String): Flow<List<CalendarEventDto>> =
        db.events().observeRange(from, to).map { rows -> rows.map { it.toDto() } }.flowOn(Dispatchers.Default)
    fun eventsSyncedAt(from: String, to: String) = db.sync().observe("events_${from}_$to")
    suspend fun syncEvents(from: String, to: String, force: Boolean = false): Result<Unit> = syncList("events_${from}_$to", force) {
        val events = api.requireApi().getCalendar(from, to).data
        db.events().replaceRange(from, to, events.map { it.toRow() })
    }

    private suspend fun syncList(key: String, force: Boolean, fetchAndStore: suspend () -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            if (!force && isFresh(db.sync(), key)) return@withLock Result.success(Unit)
            try {
                fetchAndStore()
                markSynced(db.sync(), key)
                Result.success(Unit)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                Result.failure(ErrorMapper.fromThrowable(t))
            }
        }
    }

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

    /** Skips the request when the stored dashboard is under ~30 s old and nothing was edited since, unless [force]. */
    suspend fun dashboard(force: Boolean = true): Result<CachedResult<DashboardResponseDto>> {
        if (!force) cache.read("dashboard", DashboardResponseDto.serializer())?.let {
            val age = System.currentTimeMillis() - it.updatedAtEpochMs
            if (age in 0..dev.rostekus.yuvomi.data.db.FRESH_MS && it.updatedAtEpochMs > dev.rostekus.yuvomi.data.db.MutationClock.last)
                return Result.success(CachedResult(it.data, false, it.updatedAtEpochMs))
        }
        return read("dashboard", DashboardResponseDto.serializer()) { api.requireApi().getDashboard() }
    }
    fun cachedDashboard(): CachedResult<DashboardResponseDto>? = cache.read("dashboard", DashboardResponseDto.serializer())?.let { CachedResult(it.data, true, it.updatedAtEpochMs) }
    suspend fun meals(week: String) = read("meals_$week", MealsResponseDto.serializer()) { api.requireApi().getMeals(week) }
    suspend fun shoppingLists() = mutation { api.requireApi().getShoppingLists().data }
    fun cachedMeals(week: String): CachedResult<MealsResponseDto>? = cache.read("meals_$week", MealsResponseDto.serializer())?.let { CachedResult(it.data, true, it.updatedAtEpochMs) }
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

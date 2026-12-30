package dev.rostekus.yuvomi.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY position") fun observeAll(): Flow<List<TaskRow>>
    @Query("SELECT * FROM tasks ORDER BY position") suspend fun all(): List<TaskRow>
    @Query("SELECT * FROM tasks WHERE title LIKE '%' || :q || '%' ESCAPE '\\' OR description LIKE '%' || :q || '%' ESCAPE '\\' ORDER BY position LIMIT 50")
    suspend fun search(q: String): List<TaskRow>
    @Query("DELETE FROM tasks") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(rows: List<TaskRow>)
    @Transaction suspend fun replaceAll(rows: List<TaskRow>) { clear(); insert(rows) }
}

@Dao
interface ShoppingDao {
    @Query("SELECT * FROM shopping_lists ORDER BY position") fun observeLists(): Flow<List<ShoppingListRow>>
    @Query("SELECT * FROM shopping_lists ORDER BY position") suspend fun lists(): List<ShoppingListRow>
    @Query("SELECT * FROM shopping_items WHERE listId = :listId ORDER BY position") fun observeItems(listId: Int): Flow<List<ShoppingItemRow>>
    @Query("SELECT * FROM shopping_items WHERE listId = :listId ORDER BY position") suspend fun items(listId: Int): List<ShoppingItemRow>
    @Query("SELECT * FROM shopping_items WHERE name LIKE '%' || :q || '%' ESCAPE '\\' OR notes LIKE '%' || :q || '%' ESCAPE '\\' LIMIT 50")
    suspend fun searchItems(q: String): List<ShoppingItemRow>
    @Query("SELECT * FROM shopping_lists WHERE name LIKE '%' || :q || '%' ESCAPE '\\' LIMIT 20") suspend fun searchLists(q: String): List<ShoppingListRow>
    @Query("DELETE FROM shopping_lists") suspend fun clearLists()
    @Query("DELETE FROM shopping_items WHERE listId = :listId") suspend fun clearItems(listId: Int)
    @Query("DELETE FROM shopping_items WHERE listId NOT IN (SELECT id FROM shopping_lists)") suspend fun pruneOrphanItems()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertLists(rows: List<ShoppingListRow>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertItems(rows: List<ShoppingItemRow>)
    @Transaction suspend fun replaceLists(rows: List<ShoppingListRow>) { clearLists(); insertLists(rows); pruneOrphanItems() }
    @Transaction suspend fun replaceItems(listId: Int, rows: List<ShoppingItemRow>) { clearItems(listId); insertItems(rows) }
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY position") fun observeAll(): Flow<List<NoteRow>>
    @Query("SELECT * FROM notes WHERE title LIKE '%' || :q || '%' ESCAPE '\\' OR content LIKE '%' || :q || '%' ESCAPE '\\' ORDER BY position LIMIT 50")
    suspend fun search(q: String): List<NoteRow>
    @Query("DELETE FROM notes") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(rows: List<NoteRow>)
    @Transaction suspend fun replaceAll(rows: List<NoteRow>) { clear(); insert(rows) }
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events WHERE startDate <= :to AND endDate >= :from ORDER BY startDate, json")
    fun observeRange(from: String, to: String): Flow<List<EventRow>>
    @Query("SELECT * FROM events WHERE title LIKE '%' || :q || '%' ESCAPE '\\' OR location LIKE '%' || :q || '%' ESCAPE '\\' OR description LIKE '%' || :q || '%' ESCAPE '\\' ORDER BY startDate LIMIT 50")
    suspend fun search(q: String): List<EventRow>
    @Query("DELETE FROM events WHERE startDate BETWEEN :from AND :to") suspend fun clearRange(from: String, to: String)
    @Query("DELETE FROM events") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(rows: List<EventRow>)
    @Transaction suspend fun replaceRange(from: String, to: String, rows: List<EventRow>) { clearRange(from, to); insert(rows) }
}

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipes ORDER BY position") fun observeAll(): Flow<List<RecipeRow>>
    @Query("SELECT * FROM recipes WHERE title LIKE '%' || :q || '%' ESCAPE '\\' OR ingredients LIKE '%' || :q || '%' ESCAPE '\\' ORDER BY position LIMIT 50")
    suspend fun search(q: String): List<RecipeRow>
    @Query("DELETE FROM recipes") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(rows: List<RecipeRow>)
    @Transaction suspend fun replaceAll(rows: List<RecipeRow>) { clear(); insert(rows) }
}

@Dao
interface SyncDao {
    @Query("SELECT syncedAt FROM sync_state WHERE `key` = :key") suspend fun get(key: String): Long?
    @Query("SELECT syncedAt FROM sync_state WHERE `key` = :key") fun observe(key: String): Flow<Long?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(row: SyncRow)
    @Query("DELETE FROM sync_state") suspend fun clear()
}

@Database(
    entities = [TaskRow::class, ShoppingListRow::class, ShoppingItemRow::class, NoteRow::class, EventRow::class, RecipeRow::class, SyncRow::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun shopping(): ShoppingDao
    abstract fun notes(): NoteDao
    abstract fun events(): EventDao
    abstract fun recipes(): RecipeDao
    abstract fun sync(): SyncDao
}

/** LIKE wildcards in user input must match literally (the DAOs use ESCAPE '\'). */
fun likeEscape(q: String): String = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

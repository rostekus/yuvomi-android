package dev.rostekus.yuvomi.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Every row stores the full server object as JSON (`json`) plus the few columns needed to filter,
 * sort and search locally. That keeps the schema stable when the API adds fields.
 * `position` keeps the order the server returned.
 */

@Entity(tableName = "tasks", indices = [Index("status")])
data class TaskRow(
    @PrimaryKey val id: Int,
    val title: String,
    val description: String?,
    val status: String,
    val assignedTo: Int?,
    val dueDate: String?,
    val position: Int,
    val json: String
)

@Entity(tableName = "shopping_lists")
data class ShoppingListRow(
    @PrimaryKey val id: Int,
    val name: String,
    val position: Int,
    val json: String
)

@Entity(tableName = "shopping_items", indices = [Index("listId")])
data class ShoppingItemRow(
    @PrimaryKey val id: Int,
    val listId: Int,
    val name: String,
    val notes: String?,
    val position: Int,
    val json: String
)

@Entity(tableName = "notes")
data class NoteRow(
    @PrimaryKey val id: Int,
    val title: String?,
    val content: String,
    val position: Int,
    val json: String
)

@Entity(tableName = "events", indices = [Index("startDate")])
data class EventRow(
    @PrimaryKey val key: String,           // "<id>_<recurrenceId>"
    val title: String,
    val location: String?,
    val description: String?,
    val startDate: String,                 // yyyy-MM-dd
    val endDate: String,                   // yyyy-MM-dd
    val json: String
)

@Entity(tableName = "recipes")
data class RecipeRow(
    @PrimaryKey val id: Int,
    val title: String,
    val ingredients: String,               // names joined, for search
    val position: Int,
    val json: String
)

/** When each dataset was last refreshed from the server (epoch ms). */
@Entity(tableName = "sync_state")
data class SyncRow(@PrimaryKey val key: String, val syncedAt: Long)

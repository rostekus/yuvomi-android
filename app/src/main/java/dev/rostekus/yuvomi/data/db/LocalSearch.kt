package dev.rostekus.yuvomi.data.db

import dev.rostekus.yuvomi.data.net.CalendarEventDto
import dev.rostekus.yuvomi.data.net.NoteDto
import dev.rostekus.yuvomi.data.net.RecipeDto
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto
import dev.rostekus.yuvomi.data.net.TaskListItemDto

data class SearchResults(
    val tasks: List<TaskListItemDto> = emptyList(),
    val lists: List<ShoppingListSummaryDto> = emptyList(),
    val items: List<Pair<ShoppingListSummaryDto?, ShoppingItemDto>> = emptyList(),
    val events: List<CalendarEventDto> = emptyList(),
    val notes: List<NoteDto> = emptyList(),
    val recipes: List<RecipeDto> = emptyList()
) {
    val isEmpty get() = tasks.isEmpty() && lists.isEmpty() && items.isEmpty() && events.isEmpty() && notes.isEmpty() && recipes.isEmpty()
}

/** Searches everything stored on the phone. Instant and works offline. */
class LocalSearch(private val db: AppDatabase) {
    suspend fun search(query: String): SearchResults {
        val q = likeEscape(query.trim())
        if (q.isEmpty()) return SearchResults()
        val lists = db.shopping().lists().associate { it.id to it.toDto() }
        return SearchResults(
            tasks = db.tasks().search(q).map { it.toDto() },
            lists = db.shopping().searchLists(q).map { it.toDto() },
            items = db.shopping().searchItems(q).map { lists[it.listId] to it.toDto() },
            events = db.events().search(q).map { it.toDto() }.distinctBy { it.id to it.startDateTime },
            notes = db.notes().search(q).map { it.toDto() },
            recipes = db.recipes().search(q).map { it.toDto() }
        )
    }
}

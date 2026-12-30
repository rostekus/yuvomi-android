package dev.rostekus.yuvomi.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.data.net.CalendarEventDto
import dev.rostekus.yuvomi.data.net.NoteDto
import dev.rostekus.yuvomi.data.net.RecipeDto
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto
import dev.rostekus.yuvomi.data.net.TaskListItemDto
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.data.repo.ShoppingRepository
import dev.rostekus.yuvomi.data.repo.TaskRepository
import dev.rostekus.yuvomi.ui.theme.accents
import java.time.LocalDate

private data class Corpus(
    val tasks: List<TaskListItemDto> = emptyList(),
    val lists: List<ShoppingListSummaryDto> = emptyList(),
    val items: List<Pair<ShoppingListSummaryDto, ShoppingItemDto>> = emptyList(),
    val notes: List<NoteDto> = emptyList(),
    val recipes: List<RecipeDto> = emptyList(),
    val events: List<CalendarEventDto> = emptyList()
)

private data class Hit(val icon: ImageVector, val tint: androidx.compose.ui.graphics.Color, val title: String, val subtitle: String, val onClick: () -> Unit)

@Composable
fun SearchScreen(
    taskRepository: TaskRepository,
    shoppingRepository: ShoppingRepository,
    familyRepository: FamilyRepository,
    onTask: (Int) -> Unit,
    onShoppingList: (ShoppingListSummaryDto) -> Unit,
    onNotes: () -> Unit,
    onRecipes: () -> Unit,
    onCalendar: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var corpus by remember { mutableStateOf(Corpus()) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        // Everything is searched on the phone; use the cache first so results are instant.
        runCatching { focus.requestFocus() }
        val tasks = taskRepository.refreshTasks(null, null).getOrNull()?.data
            ?: taskRepository.getCachedTasks(null, null)?.data.orEmpty()
        val lists = shoppingRepository.refreshLists().getOrNull()?.data.orEmpty()
        val items = lists.flatMap { l -> shoppingRepository.refreshItems(l.id).getOrNull()?.data?.data.orEmpty().map { l to it } }
        val notes = familyRepository.notes().getOrNull()?.data?.data.orEmpty()
        val recipes = familyRepository.recipes().getOrNull()?.data?.data.orEmpty()
        val from = LocalDate.now().minusDays(30); val to = LocalDate.now().plusDays(180)
        val events = familyRepository.calendars(from.toString(), to.toString()).getOrNull()?.data?.data.orEmpty()
        corpus = Corpus(tasks, lists, items, notes, recipes, events)
        loading = false
    }

    val q = query.trim()
    val acc = MaterialTheme.accents
    val hits: List<Hit> = if (q.length < 2) emptyList() else buildList {
        fun String?.has() = this?.contains(q, ignoreCase = true) == true
        corpus.tasks.filter { it.title.has() || it.description.has() }.forEach { t ->
            add(Hit(Icons.Default.CheckCircle, acc.tasks, t.title, "Task · ${t.status}" + (t.dueDate?.let { " · due $it" } ?: "")) { onTask(t.id) })
        }
        corpus.items.filter { (_, i) -> i.name.has() || i.notes.has() }.forEach { (l, i) ->
            add(Hit(Icons.Default.ShoppingCart, acc.shopping, i.name, "Shopping · ${l.name}" + (if (i.isChecked == 1) " · checked" else "")) { onShoppingList(l) })
        }
        corpus.lists.filter { it.name.has() }.forEach { l -> add(Hit(Icons.Default.ShoppingCart, acc.shopping, l.name, "Shopping list") { onShoppingList(l) }) }
        corpus.events.filter { it.title.has() || it.location.has() || it.description.has() }.forEach { e ->
            add(Hit(Icons.Default.CalendarMonth, acc.calendar, e.title, "Event · ${e.startDateTime.take(10)}") { onCalendar() })
        }
        corpus.notes.filter { it.title.has() || it.content.has() }.forEach { n ->
            add(Hit(Icons.Default.NoteAlt, acc.notes, n.title?.takeIf(String::isNotBlank) ?: n.content.lineSequence().first().take(60), "Note") { onNotes() })
        }
        corpus.recipes.filter { it.title.has() || it.ingredients.any { ing -> ing.name.has() } }.forEach { r ->
            add(Hit(Icons.Default.MenuBook, acc.meals, r.title, "Recipe") { onRecipes() })
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Search") }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Tasks, lists, events, notes, recipes…") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus)
            )
            when {
                loading && hits.isEmpty() -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) { CircularProgressIndicator() }
                q.length < 2 -> Text("Type at least 2 letters.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                hits.isEmpty() -> Text("No results for “$q”.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(hits) { hit ->
                        Card(Modifier.fillMaxWidth().clickable(onClick = hit.onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            ListItem(
                                headlineContent = { Text(hit.title) }, supportingContent = { Text(hit.subtitle) },
                                leadingContent = { Icon(hit.icon, null, tint = hit.tint) },
                                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }
}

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
import dev.rostekus.yuvomi.data.db.LocalSearch
import dev.rostekus.yuvomi.data.db.SearchResults
import dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.data.repo.ShoppingRepository
import dev.rostekus.yuvomi.data.repo.TaskRepository
import dev.rostekus.yuvomi.ui.theme.accents
import java.time.LocalDate

private data class Hit(val icon: ImageVector, val tint: androidx.compose.ui.graphics.Color, val title: String, val subtitle: String, val onClick: () -> Unit)

@Composable
fun SearchScreen(
    localSearch: LocalSearch,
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
    var results by remember { mutableStateOf(SearchResults()) }
    var searched by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    // Search runs on the phone's database, so it is instant and works offline.
    // Meanwhile quietly top up anything that is more than ~30 seconds old.
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        taskRepository.syncTasks(); shoppingRepository.syncLists(); familyRepository.syncNotes(); familyRepository.syncRecipes()
        val today = LocalDate.now()
        familyRepository.syncEvents(today.withDayOfMonth(1).toString(), today.withDayOfMonth(today.lengthOfMonth()).toString())
    }
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { results = SearchResults(); searched = false; return@LaunchedEffect }
        kotlinx.coroutines.delay(120)
        results = localSearch.search(q); searched = true
    }

    val q = query.trim()
    val acc = MaterialTheme.accents
    val hits: List<Hit> = buildList {
        results.tasks.forEach { t ->
            add(Hit(Icons.Default.CheckCircle, acc.tasks, t.title, "Task · ${t.status}" + (t.dueDate?.let { " · due $it" } ?: "")) { onTask(t.id) })
        }
        results.items.forEach { (l, i) ->
            add(Hit(Icons.Default.ShoppingCart, acc.shopping, i.name, "Shopping" + (l?.let { " · ${it.name}" } ?: "") + (if (i.isChecked == 1) " · checked" else "")) { l?.let(onShoppingList) })
        }
        results.lists.forEach { l -> add(Hit(Icons.Default.ShoppingCart, acc.shopping, l.name, "Shopping list") { onShoppingList(l) }) }
        results.events.forEach { e -> add(Hit(Icons.Default.CalendarMonth, acc.calendar, e.title, "Event · ${e.startDateTime.take(10)}") { onCalendar() }) }
        results.notes.forEach { n -> add(Hit(Icons.Default.NoteAlt, acc.notes, n.title?.takeIf(String::isNotBlank) ?: n.content.lineSequence().first().take(60), "Note") { onNotes() }) }
        results.recipes.forEach { r -> add(Hit(Icons.Default.MenuBook, acc.meals, r.title, "Recipe") { onRecipes() }) }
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
                q.length < 2 -> Text("Type at least 2 letters.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                searched && hits.isEmpty() -> Text("No results for “$q”.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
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

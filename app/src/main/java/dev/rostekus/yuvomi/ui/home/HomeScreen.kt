package dev.rostekus.yuvomi.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.ui.common.FamilyCard
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.ShoppingCart
import dev.rostekus.yuvomi.ui.theme.accents
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(repository: FamilyRepository, onSearch: () -> Unit = {}, onCalendar: () -> Unit, onTasks: () -> Unit, onMeals: () -> Unit, onShopping: () -> Unit, onNotes: () -> Unit) {
    val scope = rememberCoroutineScope()
    var dashboard by remember { mutableStateOf<dev.rostekus.yuvomi.data.net.DashboardResponseDto?>(null) }
    var offline by remember { mutableStateOf(false) }
    var updated by remember { mutableStateOf<Long?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    fun refresh(force: Boolean = true) { scope.launch {
        refreshing = true
        repository.dashboard(force).onSuccess { dashboard = it.data; offline = it.isOffline; updated = it.updatedAtEpochMs }
        refreshing = false
    } }
    LaunchedEffect(Unit) {
        repository.cachedDashboard()?.let { dashboard = it.data; offline = true; updated = it.updatedAtEpochMs }
        refresh(force = false)
    }

    Scaffold(topBar = { TopAppBar(title = { Text(when (java.time.LocalTime.now().hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" }, style = MaterialTheme.typography.headlineSmall) }, actions = { androidx.compose.material3.IconButton(onClick = onSearch) { androidx.compose.material3.Icon(Icons.Default.Search, "Search") } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (offline) OfflineBanner(updated)
            PullToRefreshBox(isRefreshing = refreshing, onRefresh = { refresh(force = true) }, modifier = Modifier.fillMaxSize()) {
                val data = dashboard
                if (data == null && refreshing) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
                } else if (data == null) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) { Text("Your home overview will appear here.") }
                } else {
                    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        item {
                            val heroBrush = androidx.compose.ui.graphics.Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
                            Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(heroBrush)) {
                                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(LocalDate.now().dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, androidx.compose.ui.platform.LocalLocale.current.platformLocale).uppercase(), style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f))
                                    Text(LocalDate.now().month.getDisplayName(java.time.format.TextStyle.FULL, androidx.compose.ui.platform.LocalLocale.current.platformLocale) + " ${LocalDate.now().dayOfMonth}", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                                    Text("${data.upcomingEvents.size} events  ·  ${data.openTaskCount} open tasks  ·  ${data.shoppingOpenCount} to buy", color = Color.White.copy(alpha = 0.9f))
                                }
                            }
                        }
                        item { FamilyCard("Today", MaterialTheme.accents.calendar, Icons.Default.CalendarMonth) {
                            if (data.upcomingEvents.isEmpty()) Text("Nothing coming up today", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            data.upcomingEvents.take(4).forEach { Text("•  ${it.title}  ${it.startDateTime.substringAfter('T', "").take(5)}") }
                            androidx.compose.material3.TextButton(onClick = onCalendar) { Text("Open calendar  ›") }
                        } }
                        item { FamilyCard("Tasks", MaterialTheme.accents.tasks, Icons.Default.CheckCircle) {
                            Text("${data.openTaskCount} open  ·  ${data.overdueTaskCount} overdue")
                            data.urgentTasks.take(3).forEach { Text("•  ${it.title}") }
                            androidx.compose.material3.TextButton(onClick = onTasks) { Text("View tasks") }
                        } }
                        item { FamilyCard("Meals today", MaterialTheme.accents.meals, Icons.Default.Restaurant) {
                            if (data.todayMeals.isEmpty()) Text("No meals planned", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            data.todayMeals.forEach { Text("${it.mealType.replaceFirstChar { c -> c.uppercase() }}  ·  ${it.title}") }
                            androidx.compose.material3.TextButton(onClick = onMeals) { Text("Meal plan") }
                        } }
                        item { FamilyCard("Shopping", MaterialTheme.accents.shopping, Icons.Default.ShoppingCart) {
                            Text("${data.shoppingOpenCount} items to pick up")
                            androidx.compose.material3.TextButton(onClick = onShopping) { Text("Open shopping") }
                        } }
                        if (data.pinnedNotes.isNotEmpty()) item { FamilyCard("Pinned notes", MaterialTheme.accents.notes, Icons.Default.PushPin) {
                            data.pinnedNotes.take(3).forEach { note -> Text("${note.title?.takeIf(String::isNotBlank) ?: note.content.lineSequence().firstOrNull().orEmpty()}") }
                            androidx.compose.material3.TextButton(onClick = onNotes) { Text("View notes") }
                        } }
                    }
                }
            }
        }
    }
}

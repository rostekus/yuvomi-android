package dev.rostekus.yuvomi.ui.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.rostekus.yuvomi.data.net.TaskListItemDto
import dev.rostekus.yuvomi.data.net.TaskOptionsResponseDto
import dev.rostekus.yuvomi.data.repo.TaskRepository
import dev.rostekus.yuvomi.data.store.SettingsStore
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import dev.rostekus.yuvomi.ui.common.SwipeAction
import dev.rostekus.yuvomi.ui.common.SwipeRow
import dev.rostekus.yuvomi.ui.theme.accents
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Replay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    taskRepository: TaskRepository,
    settingsStore: SettingsStore,
    onSelectTask: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val settings by settingsStore.state.collectAsState()

    var mineOnly by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(false) }

    var options by remember { mutableStateOf<TaskOptionsResponseDto?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isOffline by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<TaskListItemDto?>(null) }
    val launchAction by dev.rostekus.yuvomi.LaunchAction.pending.collectAsState()
    LaunchedEffect(launchAction) {
        if (launchAction == dev.rostekus.yuvomi.LaunchAction.NEW_TASK) {
            showCreateDialog = true
            dev.rostekus.yuvomi.LaunchAction.pending.value = null
        }
    }

    val assignedToFilter = if (mineOnly) settings.userId else null
    val statusFilter = if (showDone) listOf("done") else listOf("open", "in_progress")

    // The list always comes from the local database; syncing only refreshes that database.
    val tasks by remember(assignedToFilter, statusFilter) { taskRepository.observeTasks(assignedToFilter, statusFilter) }
        .collectAsState(initial = emptyList())
    val updatedAt by remember { taskRepository.tasksSyncedAt() }.collectAsState(initial = null)

    fun refresh(force: Boolean = true) {
        scope.launch {
            isRefreshing = true
            if (force) taskRepository.refreshOptions().onSuccess { options = it.data }
            taskRepository.syncTasks(force)
                .onSuccess { isOffline = false }
                .onFailure { err ->
                    if (err is dev.rostekus.yuvomi.data.net.AppError.Offline) isOffline = true
                    else snackbarHostState.showSnackbar(err.message ?: "Failed to load tasks")
                }
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) { taskRepository.getCachedOptions()?.let { options = it.data } }

    // Opening the screen only hits the server if the local copy is older than ~30 seconds.
    LifecycleResumeEffect(Unit) {
        refresh(force = false)
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Tasks") }) },
        floatingActionButton = {
            if (true) {
                FloatingActionButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Create task")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isOffline) {
                OfflineBanner(updatedAt)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !mineOnly,
                    onClick = { mineOnly = false },
                    label = { Text("All") }
                )
                FilterChip(
                    selected = mineOnly,
                    onClick = { mineOnly = true },
                    label = { Text("Mine") }
                )
                FilterChip(
                    selected = !showDone,
                    onClick = { showDone = false },
                    label = { Text("Open") }
                )
                FilterChip(
                    selected = showDone,
                    onClick = { showDone = true },
                    label = { Text("Done") }
                )
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { refresh(force = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                if (tasks.isEmpty() && !isRefreshing) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (showDone) "No completed tasks." else "No open tasks.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(tasks, key = { it.id }) { task ->
                            val isDone = task.status == "done"
                            SwipeRow(
                                startAction = SwipeAction(
                                    if (isDone) Icons.Default.Replay else Icons.Default.Check,
                                    if (isDone) "Reopen" else "Complete", MaterialTheme.accents.tasks
                                ) {
                                    scope.launch {
                                        taskRepository.updateTaskStatus(task.id, if (isDone) "open" else "done")
                                            .onSuccess { refresh() }
                                            .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Failed to update task") }
                                    }
                                },
                                endAction = SwipeAction(Icons.Default.Delete, "Delete", MaterialTheme.colorScheme.error) { pendingDelete = task }
                            ) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTask(task.id) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isDone,
                                        onCheckedChange = { checked ->
                                            val newStatus = if (checked) "done" else "open"
                                            scope.launch {
                                                taskRepository.updateTaskStatus(task.id, newStatus)
                                                    .onSuccess { refresh() }
                                                    .onFailure { err ->
                                                        snackbarHostState.showSnackbar(
                                                            err.message ?: "Failed to update task"
                                                        )
                                                    }
                                            }
                                        }
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                                        )
                                        val meta = buildList {
                                            task.dueDate?.let { add("Due $it") }
                                            if (task.priority != "none") add(task.priority.replaceFirstChar { c -> c.uppercase() })
                                            task.assignedName?.let { add(it) }
                                            if (task.subtaskTotal > 0) add("${task.subtaskDone}/${task.subtaskTotal} steps")
                                        }.joinToString(" • ")
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { task ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete task?") },
            text = { Text(task.title) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = {
                pendingDelete = null
                scope.launch {
                    taskRepository.deleteTask(task.id).onSuccess { refresh() }
                        .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Failed to delete task") }
                }
            }) { Text("Delete") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }

    if (showCreateDialog) {
        TaskFormDialog(
            dialogTitle = "New task",
            confirmLabel = "Create",
            options = options,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, desc, due, dueTime, priority, category, assignedTo, recurrenceRule ->
                showCreateDialog = false
                scope.launch {
                    (if (recurrenceRule != null) taskRepository.createRecurringTask(
                        title, desc, due, priority, category, assignedTo, recurrenceRule, fromCompletion = false, dueTime = dueTime
                    ) else taskRepository.createTask(
                        title = title,
                        description = desc,
                        dueDate = due,
                        priority = priority,
                        category = category,
                        assignedTo = assignedTo,
                        dueTime = dueTime
                    )).onSuccess {
                        refresh()
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Failed to create task")
                    }
                }
            }
        )
    }
}

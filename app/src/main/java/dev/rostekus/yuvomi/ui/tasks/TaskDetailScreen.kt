package dev.rostekus.yuvomi.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.data.net.TaskDetailDto
import dev.rostekus.yuvomi.data.net.TaskOptionsResponseDto
import dev.rostekus.yuvomi.data.repo.TaskRepository
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    taskId: Int,
    taskRepository: TaskRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var task by remember { mutableStateOf<TaskDetailDto?>(null) }
    var options by remember { mutableStateOf<TaskOptionsResponseDto?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isOffline by remember { mutableStateOf(false) }
    var updatedAt by remember { mutableStateOf<Long?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            isLoading = true
            taskRepository.refreshOptions().onSuccess { options = it.data }
            taskRepository.refreshTaskDetail(taskId)
                .onSuccess { res ->
                    task = res.data
                    isOffline = res.isOffline
                    updatedAt = res.updatedAtEpochMs
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Failed to load task")
                }
            isLoading = false
        }
    }

    LaunchedEffect(taskId) {
        taskRepository.getCachedOptions()?.let { options = it.data }
        taskRepository.getCachedTaskDetail(taskId)?.let { cached ->
            task = cached.data
            updatedAt = cached.updatedAtEpochMs
            isLoading = false
        }
        refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Task") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (task != null && !isOffline) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit task")
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete task")
                        }
                    }
                }
            )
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
            val current = task
            if (current == null && isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (current == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Task not found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val isDone = current.status == "done"
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.headlineSmall
                    )

                    val metaLines = buildList {
                        add("Status: ${current.status}")
                        add("Priority: ${current.priority}")
                        add("Category: ${current.category}")
                        current.dueDate?.let { add("Due: $it${current.dueTime?.let { t -> " $t" } ?: ""}") }
                        current.assignedName?.let { add("Assigned to: $it") }
                        if (current.locked == 1) add("Locked")
                    }
                    metaLines.forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!current.description.isNullOrBlank()) {
                        Text(
                            text = current.description,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    if (current.tags.isNotEmpty()) {
                        Text(
                            text = "Tags: ${current.tags.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (current.subtasks.isNotEmpty()) {
                        Text(
                            text = "Subtasks (${current.subtasks.count { it.status == "done" }}/${current.subtasks.size})",
                            style = MaterialTheme.typography.titleSmall
                        )
                        current.subtasks.forEach { sub ->
                            val prefix = if (sub.status == "done") "[x]" else "[ ]"
                            Text(
                                text = "$prefix ${sub.title}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            enabled = !isOffline,
                            onClick = {
                                val nextStatus = if (isDone) "open" else "done"
                                scope.launch {
                                    taskRepository.updateTaskStatus(current.id, nextStatus)
                                        .onSuccess { refresh() }
                                        .onFailure { err ->
                                            snackbarHostState.showSnackbar(
                                                err.message ?: "Failed to update status"
                                            )
                                        }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isDone) "Reopen" else "Complete")
                        }
                        OutlinedButton(
                            enabled = !isOffline,
                            onClick = { showEditDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Edit")
                        }
                    }
                }
            }
        }
    }

    val currentTask = task
    if (showEditDialog && currentTask != null) {
        TaskFormDialog(
            dialogTitle = "Edit task",
            confirmLabel = "Save",
            options = options,
            initialTitle = currentTask.title,
            initialDescription = currentTask.description.orEmpty(),
            initialDueDate = currentTask.dueDate.orEmpty(),
            initialPriority = currentTask.priority,
            initialCategory = currentTask.category,
            initialAssignedTo = currentTask.assignedTo,
            onDismiss = { showEditDialog = false },
            onConfirm = { title, desc, due, priority, category, assignedTo ->
                showEditDialog = false
                scope.launch {
                    taskRepository.updateTaskDiff(
                        original = currentTask,
                        title = title,
                        description = desc,
                        dueDate = due,
                        priority = priority,
                        category = category,
                        assignedTo = assignedTo
                    ).onSuccess {
                        refresh()
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Failed to update task")
                    }
                }
            }
        )
    }

    if (showDeleteConfirm && currentTask != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete task?") },
            text = { Text("This will permanently delete \"${currentTask.title}\".") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    scope.launch {
                        taskRepository.deleteTask(currentTask.id)
                            .onSuccess { onBack() }
                            .onFailure { err ->
                                snackbarHostState.showSnackbar(err.message ?: "Failed to delete task")
                            }
                    }
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

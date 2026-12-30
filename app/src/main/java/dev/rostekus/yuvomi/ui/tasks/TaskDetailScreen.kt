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
import androidx.compose.material3.OutlinedTextField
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
    var comments by remember { mutableStateOf<List<dev.rostekus.yuvomi.data.net.TaskCommentDto>>(emptyList()) }
    var commentDraft by remember { mutableStateOf("") }
    var subtaskDraft by remember { mutableStateOf("") }

    fun refresh() {
        scope.launch {
            isLoading = true
            taskRepository.refreshOptions().onSuccess { options = it.data }
            taskRepository.comments(taskId).onSuccess { comments = it }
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.Checkbox(
                                    checked = sub.status == "done",
                                    enabled = !isOffline,
                                    onCheckedChange = { checked ->
                                        scope.launch {
                                            taskRepository.updateTaskStatus(sub.id, if (checked) "done" else "open")
                                                .onSuccess { refresh() }
                                                .onFailure { snackbarHostState.showSnackbar(it.message ?: "Unable to update step") }
                                        }
                                    }
                                )
                                Text(sub.title)
                            }
                        }
                    }

                    if (!isOffline) Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(subtaskDraft, { subtaskDraft = it }, label = { Text("Add a step") }, modifier = Modifier.weight(1f), singleLine = true)
                        TextButton(enabled = subtaskDraft.isNotBlank(), onClick = {
                            val draft = subtaskDraft
                            subtaskDraft = ""
                            scope.launch { taskRepository.addSubtask(current.id, draft).onSuccess { refresh() }.onFailure { snackbarHostState.showSnackbar(it.message ?: "Unable to add step") } }
                        }) { Text("Add") }
                    }

                    Text("Comments", style = MaterialTheme.typography.titleMedium)
                    comments.forEach { comment ->
                        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(comment.authorName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(comment.comment)
                            }
                        }
                    }
                    if (!isOffline) Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(commentDraft, { commentDraft = it }, label = { Text("Write a comment") }, modifier = Modifier.weight(1f))
                        TextButton(enabled = commentDraft.isNotBlank(), onClick = {
                            val draft = commentDraft
                            commentDraft = ""
                            scope.launch { taskRepository.addComment(current.id, draft).onSuccess { refresh() }.onFailure { snackbarHostState.showSnackbar(it.message ?: "Unable to comment") } }
                        }) { Text("Send") }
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
            initialDueTime = currentTask.dueTime.orEmpty(),
            initialPriority = currentTask.priority,
            initialCategory = currentTask.category,
            initialAssignedTo = currentTask.assignedTo,
            initialRecurrenceRule = currentTask.recurrenceRule,
            onDismiss = { showEditDialog = false },
            onConfirm = { title, desc, due, dueTime, priority, category, assignedTo, recurrenceRule ->
                showEditDialog = false
                scope.launch {
                    // One request for every changed field (earlier, changing the repeat rule dropped the other edits).
                    (taskRepository.updateTaskDiff(
                        original = currentTask,
                        title = title,
                        description = desc,
                        dueDate = due,
                        dueTime = dueTime,
                        priority = priority,
                        category = category,
                        assignedTo = assignedTo,
                        recurrenceRule = recurrenceRule
                    )).onSuccess {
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

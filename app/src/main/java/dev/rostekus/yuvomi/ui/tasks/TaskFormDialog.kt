package dev.rostekus.yuvomi.ui.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.data.net.TaskOptionsResponseDto

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskFormDialog(
    dialogTitle: String,
    confirmLabel: String,
    options: TaskOptionsResponseDto?,
    initialTitle: String = "",
    initialDescription: String = "",
    initialDueDate: String = "",
    initialPriority: String = "none",
    initialCategory: String = "misc",
    initialAssignedTo: Int? = null,
    initialRecurrenceRule: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String?,
        dueDate: String?,
        priority: String,
        category: String,
        assignedTo: Int?,
        recurrenceRule: String?
    ) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    var dueDate by remember { mutableStateOf(initialDueDate) }
    var priority by remember { mutableStateOf(initialPriority) }
    var category by remember { mutableStateOf(initialCategory) }
    var assignedTo by remember { mutableStateOf(initialAssignedTo) }
    var recurrenceRule by remember { mutableStateOf(initialRecurrenceRule.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    var priorityExpanded by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var assigneeExpanded by remember { mutableStateOf(false) }

    val priorities = options?.priorities?.takeIf { it.isNotEmpty() }
        ?: listOf("none", "low", "medium", "high", "urgent")
    val categories = options?.categories.orEmpty()
    val users = options?.users.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    label = { Text("Due date (YYYY-MM-DD)") },
                    placeholder = { Text("2026-12-31") },
                    readOnly = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().clickable { showDatePicker = true }
                )
                OutlinedTextField(
                    value = recurrenceRule,
                    onValueChange = { recurrenceRule = it },
                    label = { Text("Repeat · RRULE (e.g. FREQ=WEEKLY)") },
                    supportingText = { Text("FREQ=DAILY, WEEKLY, MONTHLY or YEARLY") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = priority.replaceFirstChar { it.uppercase() },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Priority") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = priorityExpanded) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(modifier = Modifier.matchParentSize().clickable { priorityExpanded = true })
                    DropdownMenu(
                        expanded = priorityExpanded,
                        onDismissRequest = { priorityExpanded = false }
                    ) {
                        priorities.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.replaceFirstChar { it.uppercase() }) },
                                onClick = {
                                    priority = p
                                    priorityExpanded = false
                                }
                            )
                        }
                    }
                }

                if (categories.isNotEmpty()) {
                    val selectedCatLabel = categories.firstOrNull { it.key == category }
                        ?.let { it.name ?: it.key } ?: category
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedCatLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { categoryExpanded = true })
                        DropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false }
                        ) {
                            categories.sortedBy { it.sortOrder }.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.name ?: cat.key) },
                                    onClick = {
                                        category = cat.key
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    val assigneeLabel = users.firstOrNull { it.id == assignedTo }?.displayName ?: "Unassigned"
                    OutlinedTextField(
                        value = assigneeLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Assignee") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = assigneeExpanded) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Box(modifier = Modifier.matchParentSize().clickable { assigneeExpanded = true })
                    DropdownMenu(
                        expanded = assigneeExpanded,
                        onDismissRequest = { assigneeExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Unassigned") },
                            onClick = {
                                assignedTo = null
                                assigneeExpanded = false
                            }
                        )
                        users.forEach { user ->
                            DropdownMenuItem(
                                text = { Text(user.displayName) },
                                onClick = {
                                    assignedTo = user.id
                                    assigneeExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    onConfirm(
                        title,
                        description.ifBlank { null },
                        dueDate.ifBlank { null },
                        priority,
                        category,
                        assignedTo,
                        recurrenceRule.ifBlank { null }
                    )
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
    if (showDatePicker) DatePickerDialog(
        onDismissRequest = { showDatePicker = false },
        confirmButton = { TextButton(onClick = {
            datePickerState.selectedDateMillis?.let { millis ->
                dueDate = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
            }
            showDatePicker = false
        }) { Text("Set date") } },
        dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
    ) { DatePicker(state = datePickerState) }
}

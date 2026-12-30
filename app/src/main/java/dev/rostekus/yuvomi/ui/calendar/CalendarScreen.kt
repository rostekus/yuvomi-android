package dev.rostekus.yuvomi.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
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
import dev.rostekus.yuvomi.data.net.CalendarEventDto
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.ui.common.FamilyEmpty
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(repository: FamilyRepository) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var events by remember { mutableStateOf<List<CalendarEventDto>>(emptyList()) }
    var offline by remember { mutableStateOf(false) }
    var updated by remember { mutableStateOf<Long?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var allDay by remember { mutableStateOf(true) }
    var pickerOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<CalendarEventDto?>(null) }
    var pendingEdit by remember { mutableStateOf<CalendarEventDto?>(null) }
    val datePicker = rememberDatePickerState()
    fun refresh() { scope.launch {
        repository.calendars(month.atDay(1).toString(), month.atEndOfMonth().toString())
            .onSuccess { events = it.data.data; offline = it.isOffline; updated = it.updatedAtEpochMs }
            .onFailure { snackbar.showSnackbar(it.message ?: "Unable to load calendar") }
    } }
    LaunchedEffect(month) {
        repository.cachedCalendars(month.atDay(1).toString(), month.atEndOfMonth().toString())?.let {
            events = it.data.data; offline = true; updated = it.updatedAtEpochMs
        }
        refresh()
    }

    Scaffold(topBar = { TopAppBar(
        title = { Text("Calendar") },
        actions = { Row {
            TextButton(onClick = { month = month.minusMonths(1) }) { Text("‹") }
            TextButton(onClick = { month = YearMonth.now() }) { Text(month.month.name.take(3)) }
            TextButton(onClick = { month = month.plusMonths(1) }) { Text("›") }
        } }
    ) }, snackbarHost = { SnackbarHost(snackbar) }, floatingActionButton = {
        if (!offline) FloatingActionButton(onClick = { title = ""; date = LocalDate.now().toString(); showCreate = true }) { Icon(Icons.Default.Add, "New event") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (offline) OfflineBanner(updated)
            Text("${month.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${month.year}", modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp), color = Color(0xFF00668F))
            if (events.isEmpty()) FamilyEmpty("No events this month")
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(events, key = { "${it.id}_${it.recurrenceId}" }) { event ->
                    Card {
                        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(if (event.allDay) "ALL\nDAY" else event.startDateTime.substringAfter('T', "").take(5), color = Color(0xFF00668F))
                            Column(Modifier.weight(1f)) {
                                Text(event.title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                                Text(event.startDateTime.take(10) + (event.location?.let { " · $it" } ?: ""), color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                                if (event.recurringInstance == 1) Text("Recurring", color = Color(0xFF00668F))
                            }
                            if (!offline && event.externalSource == null) {
                                TextButton(onClick = { pendingEdit = event }) { Text("Edit") }
                                TextButton(onClick = { pendingDelete = event }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCreate) AlertDialog(
        onDismissRequest = { showCreate = false },
        title = { Text("New event") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
            OutlinedTextField(date, {}, label = { Text("Date") }, readOnly = true, singleLine = true,
                modifier = Modifier.fillMaxWidth().clickable { pickerOpen = true })
            TextButton(onClick = { allDay = !allDay }) { Text(if (allDay) "All day · tap for a timed event" else "Timed event · tap for all day") }
        } },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = {
            showCreate = false
            val start = if (allDay) date else "${date}T09:00"
            val end = if (allDay) null else "${date}T10:00"
            val body = buildJsonObject { put("title", title); put("start_datetime", start); put("all_day", allDay); if (end != null) put("end_datetime", end) }
            scope.launch { repository.createEvent(body).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to create event") } }
        }) { Text("Create") } },
        dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
    )
    if (pickerOpen) DatePickerDialog(
        onDismissRequest = { pickerOpen = false },
        confirmButton = { TextButton(onClick = {
            datePicker.selectedDateMillis?.let { date = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() }
            pickerOpen = false
        }) { Text("Set date") } },
        dismissButton = { TextButton(onClick = { pickerOpen = false }) { Text("Cancel") } }
    ) { DatePicker(state = datePicker) }
    pendingDelete?.let { event ->
        var scopeChoice by remember(event.id) { mutableStateOf("single") }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove event?") },
            text = {
                Column {
                    Text("${event.title} · ${event.startDateTime.take(10)}")
                    if (event.recurringInstance == 1) listOf("single" to "This event", "following" to "This and following", "series" to "Entire series").forEach { (key, label) ->
                        TextButton(onClick = { scopeChoice = key }) { Text((if (scopeChoice == key) "● " else "○ ") + label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                pendingDelete = null
                scope.launch {
                    val result = when {
                        event.recurringInstance != 1 || scopeChoice == "series" -> repository.deleteEvent(event.id)
                        scopeChoice == "following" -> event.recurrenceId?.let { repository.deleteFollowing(event.id, it) } ?: repository.deleteEvent(event.id)
                        else -> event.recurrenceId?.let { repository.deleteOccurrence(event.id, it) } ?: repository.deleteEvent(event.id)
                    }
                    result.onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to delete event") }
                }
            }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
    pendingEdit?.let { event ->
        var editTitle by remember(event.id) { mutableStateOf(event.title) }
        var editDate by remember(event.id) { mutableStateOf(event.startDateTime.take(10)) }
        var editScope by remember(event.id) { mutableStateOf("single") }
        AlertDialog(
            onDismissRequest = { pendingEdit = null }, title = { Text("Edit event") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(editTitle, { editTitle = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(editDate, { editDate = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                if (event.recurringInstance == 1) listOf("single" to "This event", "following" to "This and following", "series" to "Entire series").forEach { (key, label) ->
                    TextButton(onClick = { editScope = key }) { Text((if (editScope == key) "● " else "○ ") + label) }
                }
            } },
            confirmButton = {
                TextButton(enabled = editTitle.isNotBlank(), onClick = {
                    pendingEdit = null
                    val body = buildJsonObject { put("title", editTitle); put("start_datetime", if (event.allDay) editDate else "$editDate${event.startDateTime.substringAfter('T').let { "T$it" }}") }
                    scope.launch {
                        val result = when {
                            event.recurringInstance != 1 || editScope == "series" -> repository.updateEvent(event.id, body)
                            editScope == "following" -> event.recurrenceId?.let { repository.updateFollowing(event.id, it, body) }
                                ?: repository.updateEvent(event.id, body)
                            else -> event.recurrenceId?.let { repository.updateOccurrence(event.id, it, body) }
                                ?: repository.updateEvent(event.id, body)
                        }
                        result.onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to update event") }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { pendingEdit = null }) { Text("Cancel") } }
        )
    }
}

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import java.time.DayOfWeek
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import dev.rostekus.yuvomi.ui.theme.accents
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
    val rangeFrom = month.atDay(1).toString()
    val rangeTo = month.atEndOfMonth().toString()
    // Events come from the local database; a month you have seen once is available offline.
    val events by remember(month) { repository.observeEvents(rangeFrom, rangeTo) }.collectAsState(initial = emptyList())
    val updated by remember(month) { repository.eventsSyncedAt(rangeFrom, rangeTo) }.collectAsState(initial = null)
    var offline by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var allDay by remember { mutableStateOf(true) }
    var pickerOpen by remember { mutableStateOf(false) }
    var editPickerOpen by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf(LocalDate.now()) }
    var pendingDelete by remember { mutableStateOf<CalendarEventDto?>(null) }
    var pendingEdit by remember { mutableStateOf<CalendarEventDto?>(null) }
    fun refresh(force: Boolean = true) { scope.launch {
        repository.syncEvents(rangeFrom, rangeTo, force)
            .onSuccess { offline = false }
            .onFailure { if (it is dev.rostekus.yuvomi.data.net.AppError.Offline) offline = true else snackbar.showSnackbar(it.message ?: "Unable to load calendar") }
        // Quietly fetch the neighbouring months so paging through the calendar is instant (and works offline).
        if (!offline) listOf(month.minusMonths(1), month.plusMonths(1)).forEach { m ->
            repository.syncEvents(m.atDay(1).toString(), m.atEndOfMonth().toString(), force = false)
        }
    } }
    LaunchedEffect(month) { refresh(force = false) }

    Scaffold(topBar = { TopAppBar(
        title = { Text("Calendar") },
        actions = { Row {
            TextButton(onClick = { month = month.minusMonths(1); selectedDay = month.atDay(1) }) { Text("‹") }
            TextButton(onClick = { month = YearMonth.now(); selectedDay = LocalDate.now() }) { Text("Today") }
            TextButton(onClick = { month = month.plusMonths(1); selectedDay = month.atDay(1) }) { Text("›") }
        } }
    ) }, snackbarHost = { SnackbarHost(snackbar) }, floatingActionButton = {
        if (!offline) FloatingActionButton(onClick = { title = ""; date = selectedDay.toString(); showCreate = true }) { Icon(Icons.Default.Add, "New event") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (offline) OfflineBanner(updated)
            Text("${month.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${month.year}", modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = MaterialTheme.typography.titleLarge)
            MonthGrid(month, selectedDay, events, onSelect = { selectedDay = it })
            val dayEvents = events.filter { eventCoversDay(it, selectedDay) }
            Text(selectedDay.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = androidx.compose.material3.MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            if (dayEvents.isEmpty()) FamilyEmpty("No events this day")
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(dayEvents, key = { "${it.id}_${it.recurrenceId}" }) { event ->
                    val stripe = (event.color ?: event.calendarColor)?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: MaterialTheme.accents.calendar
                    Card(colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), elevation = androidx.compose.material3.CardDefaults.cardElevation(1.dp)) {
                        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.width(6.dp).fillMaxHeight().background(stripe))
                            Text(if (event.allDay) "ALL\nDAY" else event.startDateTime.substringAfter('T', "").take(5), color = stripe, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 16.dp))
                            Column(Modifier.weight(1f).padding(vertical = 14.dp)) {
                                Text(event.title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                                Text(event.startDateTime.take(10) + (event.location?.let { " · $it" } ?: ""), color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                                if (event.recurringInstance == 1) Text("Recurring", color = MaterialTheme.accents.calendar, style = MaterialTheme.typography.labelMedium)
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
            OutlinedButton(onClick = { pickerOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Date: $date") }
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
    if (pickerOpen) YuvomiDatePicker(date, onPick = { date = it; pickerOpen = false }, onDismiss = { pickerOpen = false })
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
                OutlinedButton(onClick = { editPickerOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Date: $editDate") }
                if (editPickerOpen) YuvomiDatePicker(editDate, onPick = { editDate = it; editPickerOpen = false }, onDismiss = { editPickerOpen = false })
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

private fun eventCoversDay(e: CalendarEventDto, day: LocalDate): Boolean {
    val start = runCatching { LocalDate.parse(e.startDateTime.take(10)) }.getOrNull() ?: return false
    val end = e.endDateTime?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start
    // all-day end dates may be exclusive; a timed event ending at midnight is not on the next day
    val last = if (end.isAfter(start) && (e.allDay || e.endDateTime?.substringAfter('T', "")?.startsWith("00:00") == true)) end.minusDays(1) else end
    return !day.isBefore(start) && !day.isAfter(maxOf(start, last))
}

@Composable
private fun MonthGrid(month: YearMonth, selected: LocalDate, events: List<CalendarEventDto>, onSelect: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val offset = month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
    val days = month.lengthOfMonth()
    val weeks = (offset + days + 6) / 7
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            }
        }
        for (w in 0 until weeks) Row(Modifier.fillMaxWidth()) {
            for (d in 0 until 7) {
                val n = w * 7 + d - offset + 1
                Box(Modifier.weight(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                    if (n in 1..days) {
                        val day = month.atDay(n)
                        val isSel = day == selected
                        val has = events.any { eventCoversDay(it, day) }
                        Column(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .clickable { onSelect(day) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                        ) {
                            Text("$n",
                                color = when { isSel -> MaterialTheme.colorScheme.onPrimary; day == today -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.onSurface },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (day == today) androidx.compose.ui.text.font.FontWeight.Bold else null)
                            Box(Modifier.size(5.dp).clip(CircleShape).background(if (has) (if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary) else Color.Transparent))
                        }
                    } else Box(Modifier.size(44.dp))
                }
            }
        }
    }
}

@Composable
private fun YuvomiDatePicker(initial: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val millis = runCatching { LocalDate.parse(initial.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    val state = rememberDatePickerState(initialSelectedDateMillis = millis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = {
            state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()) } ?: onDismiss()
        }) { Text("Set date") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) { DatePicker(state = state) }
}

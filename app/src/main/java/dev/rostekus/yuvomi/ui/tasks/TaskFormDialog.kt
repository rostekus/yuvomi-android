package dev.rostekus.yuvomi.ui.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import dev.rostekus.yuvomi.data.net.TaskOptionsResponseDto
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// ---- Repeat rule model ------------------------------------------------------------------------

private val FREQS = listOf("DAILY" to "day", "WEEKLY" to "week", "MONTHLY" to "month", "YEARLY" to "year")
private val DAY_CODES = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")

/** Editable form of an RRULE. [custom] keeps rules the picker cannot express so they are never lost. */
private data class Repeat(val freq: String? = null, val interval: Int = 1, val days: Set<String> = emptySet(), val custom: String? = null) {
    fun toRule(): String? = when {
        custom != null -> custom
        freq == null -> null
        else -> buildString {
            append("FREQ=$freq")
            if (interval > 1) append(";INTERVAL=$interval")
            if (freq == "WEEKLY" && days.isNotEmpty()) append(";BYDAY=" + DAY_CODES.filter { it in days }.joinToString(","))
        }
    }

    fun describe(): String {
        if (custom != null) return "Custom rule"
        val unit = FREQS.firstOrNull { it.first == freq }?.second ?: return "Does not repeat"
        val base = if (interval == 1) "Every $unit" else "Every $interval ${unit}s"
        return if (freq == "WEEKLY" && days.isNotEmpty())
            base + " on " + DAY_CODES.filter { it in days }.joinToString(", ") { DayOfWeek.of(DAY_CODES.indexOf(it) + 1).getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
        else base
    }

    companion object {
        fun parse(rule: String?): Repeat {
            val raw = rule?.trim()?.removePrefix("RRULE:")?.takeIf { it.isNotEmpty() } ?: return Repeat()
            val parts = raw.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].uppercase() to it[1] } }.toMap()
            val simple = parts.keys.all { it in setOf("FREQ", "INTERVAL", "BYDAY") } && parts["FREQ"] in FREQS.map { it.first }
            val days = parts["BYDAY"]?.split(',')?.map { it.trim().uppercase() }.orEmpty()
            if (!simple || days.any { it !in DAY_CODES } || (days.isNotEmpty() && parts["FREQ"] != "WEEKLY")) return Repeat(custom = raw)
            return Repeat(parts["FREQ"], parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1, days.toSet())
        }
    }
}

// ---- Form -----------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskFormDialog(
    dialogTitle: String,
    confirmLabel: String,
    options: TaskOptionsResponseDto?,
    initialTitle: String = "",
    initialDescription: String = "",
    initialDueDate: String = "",
    initialDueTime: String = "",
    initialPriority: String = "none",
    initialCategory: String = "misc",
    initialAssignedTo: Int? = null,
    initialRecurrenceRule: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String?,
        dueDate: String?,
        dueTime: String?,
        priority: String,
        category: String,
        assignedTo: Int?,
        recurrenceRule: String?
    ) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }
    var dueDate by remember { mutableStateOf(initialDueDate.take(10)) }
    var dueTime by remember { mutableStateOf(initialDueTime.take(5)) }
    var priority by remember { mutableStateOf(initialPriority) }
    var category by remember { mutableStateOf(initialCategory) }
    var assignedTo by remember { mutableStateOf(initialAssignedTo) }
    var repeat by remember { mutableStateOf(Repeat.parse(initialRecurrenceRule)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showRepeatPicker by remember { mutableStateOf(false) }

    val priorities = options?.priorities?.takeIf { it.isNotEmpty() } ?: listOf("none", "low", "medium", "high", "urgent")
    val categories = options?.categories.orEmpty().sortedBy { it.sortOrder }
    val users = options?.users.orEmpty()
    val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
    val today = LocalDate.now()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    TopAppBar(
                        title = { Text(dialogTitle) },
                        navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") } },
                        actions = {
                            TextButton(enabled = title.isNotBlank(), onClick = {
                                onConfirm(
                                    title.trim(), description.ifBlank { null },
                                    dueDate.ifBlank { null },
                                    // a time without a date has no meaning
                                    dueTime.takeIf { dueDate.isNotBlank() }?.ifBlank { null },
                                    priority, category, assignedTo, repeat.toRule()
                                )
                            }) { Text(confirmLabel) }
                        }
                    )
                }
            ) { padding ->
                Column(
                    Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it }, label = { Text("What needs doing?") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        textStyle = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = description, onValueChange = { description = it }, label = { Text("Notes (optional)") },
                        minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                    )

                    Section("When") {
                        OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Event, null); Text(
                                if (dueDate.isBlank()) "  Set due date" else "  " + runCatching { LocalDate.parse(dueDate).format(dateFmt) }.getOrDefault(dueDate)
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(onClick = { dueDate = today.toString() }, label = { Text("Today") })
                            AssistChip(onClick = { dueDate = today.plusDays(1).toString() }, label = { Text("Tomorrow") })
                            AssistChip(onClick = { dueDate = today.plusDays(7).toString() }, label = { Text("Next week") })
                            if (dueDate.isNotBlank()) AssistChip(onClick = { dueDate = ""; dueTime = "" }, label = { Text("No date") })
                        }
                        if (dueDate.isNotBlank()) {
                            OutlinedButton(onClick = { showTimePicker = true }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Schedule, null); Text(if (dueTime.isBlank()) "  Add time" else "  $dueTime")
                            }
                            if (dueTime.isNotBlank()) TextButton(onClick = { dueTime = "" }) { Text("Remove time") }
                        }
                    }

                    Section("Repeat") {
                        OutlinedButton(onClick = { showRepeatPicker = true }, modifier = Modifier.fillMaxWidth()) { Text(repeat.describe()) }
                    }

                    Section("Priority") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            priorities.forEach { p -> FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.replaceFirstChar { it.uppercase() }) }) }
                        }
                    }

                    if (categories.isNotEmpty()) Section("Category") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            categories.forEach { c -> FilterChip(selected = category == c.key, onClick = { category = c.key }, label = { Text(c.name ?: c.key.replaceFirstChar { it.uppercase() }) }) }
                        }
                    }

                    Section("Assigned to") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = assignedTo == null, onClick = { assignedTo = null }, label = { Text("Anyone") })
                            users.forEach { u -> FilterChip(selected = assignedTo == u.id, onClick = { assignedTo = u.id }, label = { Text(u.displayName) }) }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = runCatching {
            LocalDate.parse(dueDate).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = { TextButton(onClick = {
                state.selectedDateMillis?.let { dueDate = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() }
                showDatePicker = false
            }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    if (showTimePicker) {
        val initial = runCatching { LocalTime.parse(dueTime) }.getOrDefault(LocalTime.of(9, 0))
        val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current))
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Due time") },
            text = { TimePicker(state = state) },
            confirmButton = { TextButton(onClick = {
                dueTime = "%02d:%02d".format(state.hour, state.minute); showTimePicker = false
            }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } }
        )
    }

    if (showRepeatPicker) RepeatDialog(repeat, onDismiss = { showRepeatPicker = false }, onPick = { repeat = it; showRepeatPicker = false })
}

@Composable
private fun Section(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatDialog(current: Repeat, onDismiss: () -> Unit, onPick: (Repeat) -> Unit) {
    var freq by remember { mutableStateOf(current.freq) }
    var interval by remember { mutableStateOf(current.interval.toString()) }
    var days by remember { mutableStateOf(current.days) }
    var keepCustom by remember { mutableStateOf(current.custom != null) }
    val n = interval.toIntOrNull()?.coerceIn(1, 99) ?: 1
    val locale = androidx.compose.ui.platform.LocalLocale.current.platformLocale

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repeat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (keepCustom) {
                    Text("This task uses a custom rule (${current.custom}) that can't be shown here. Keep it, or pick a new schedule.", style = MaterialTheme.typography.bodySmall)
                    FilterChip(selected = true, onClick = {}, label = { Text("Keep custom rule") })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !keepCustom && freq == null, onClick = { keepCustom = false; freq = null }, label = { Text("Never") })
                    FREQS.forEach { (code, unit) ->
                        FilterChip(selected = !keepCustom && freq == code, onClick = { keepCustom = false; freq = code }, label = { Text(when (code) { "DAILY" -> "Daily"; "WEEKLY" -> "Weekly"; "MONTHLY" -> "Monthly"; else -> "Yearly" }) })
                    }
                }
                if (!keepCustom && freq != null) {
                    val unit = FREQS.first { it.first == freq }.second
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Every")
                        OutlinedTextField(
                            value = interval, onValueChange = { v -> interval = v.filter(Char::isDigit).take(2) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                            modifier = Modifier.padding(0.dp).weight(0.35f)
                        )
                        Text(if (n == 1) unit else "${unit}s", modifier = Modifier.weight(0.4f))
                    }
                    if (freq == "WEEKLY") FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DAY_CODES.forEachIndexed { i, code ->
                            FilterChip(
                                selected = code in days,
                                onClick = { days = if (code in days) days - code else days + code },
                                label = { Text(DayOfWeek.of(i + 1).getDisplayName(TextStyle.SHORT, locale)) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            onPick(if (keepCustom) current else Repeat(freq, n, if (freq == "WEEKLY") days else emptySet()))
        }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

package dev.rostekus.yuvomi.ui.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import dev.rostekus.yuvomi.data.net.NoteDto
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.ui.common.FamilyEmpty
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonPrimitive

@Composable
fun NotesScreen(repository: FamilyRepository) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val notes by remember { repository.observeNotes() }.collectAsState(initial = emptyList())
    var offline by remember { mutableStateOf(false) }
    val updated by remember { repository.notesSyncedAt() }.collectAsState(initial = null)
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<NoteDto?>(null) }
    var categories by remember { mutableStateOf<List<dev.rostekus.yuvomi.data.net.NoteCategoryDto>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf<Int?>(null) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    fun refresh(force: Boolean = true) { scope.launch {
        repository.syncNotes(force).onSuccess { offline = false }
            .onFailure { if (it is dev.rostekus.yuvomi.data.net.AppError.Offline) offline = true else snackbar.showSnackbar(it.message ?: "Unable to load notes") }
    } }
    fun visibleNotes() = if (selectedCategory == null) notes else notes.filter { note -> note.categories.any { it.id == selectedCategory } }
    LaunchedEffect(Unit) { repository.categories().onSuccess { categories = it }; refresh(force = false) }

    Scaffold(topBar = { TopAppBar(title = { Text("Notes") }) }, snackbarHost = { SnackbarHost(snackbar) }, floatingActionButton = {
        if (!offline) FloatingActionButton(onClick = { editing = null; title = ""; content = ""; showEditor = true }) { Icon(Icons.Default.Add, "New note") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (offline) OfflineBanner(updated)
            if (categories.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { TextButton(onClick = { selectedCategory = null }) { Text("All") } }
                items(categories, key = { it.id }) { category ->
                    TextButton(onClick = { selectedCategory = category.id }) { Text(category.name) }
                }
            }
            if (visibleNotes().isEmpty()) FamilyEmpty("No notes yet. Save a thought for later.")
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(visibleNotes(), key = { it.id }) { note ->
                    val background = runCatching { Color(android.graphics.Color.parseColor(note.color)) }.getOrDefault(MaterialTheme.colorScheme.surface)
                    Card(onClick = { editing = note; title = note.title.orEmpty(); content = note.content; showEditor = true }, colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = background)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row {
                                Text(note.title?.takeIf(String::isNotBlank) ?: "Note", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                if (note.pinned == 1) Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = androidx.compose.material3.MaterialTheme.colorScheme.primary)
                            }
                            note.content.lineSequence().take(10).forEachIndexed { index, line ->
                                val match = Regex("^([ \\t]*[-*+]\\s+\\[)([ xX])(\\]\\s+.*)$").matchEntire(line)
                                if (match == null) {
                                    Text(line)
                                } else {
                                    Row {
                                        TextButton(enabled = !offline, onClick = {
                                            val checked = !match.groupValues[2].equals("x", ignoreCase = true)
                                            scope.launch {
                                                repository.checkNote(note.id, buildJsonObject {
                                                    put("line", index)
                                                    put("checked", checked)
                                                    put("expect", JsonPrimitive(line))
                                                }).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to check item") }
                                            }
                                        }) { Text(if (match.groupValues[2].isBlank()) "□" else "☑") }
                                        Text(match.groupValues[3].removePrefix(" "))
                                    }
                                }
                            }
                            if (!offline) Row {
                                TextButton(onClick = { scope.launch {
                                    repository.pinNote(note.id).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to pin note") }
                                } }) { Text(if (note.pinned == 1) "Unpin" else "Pin") }
                                TextButton(onClick = { scope.launch {
                                    repository.deleteNote(note.id).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to delete note") }
                                } }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showEditor) AlertDialog(
        onDismissRequest = { showEditor = false },
        title = { Text(if (editing == null) "New note" else "Edit note") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
            OutlinedTextField(content, { content = it }, label = { Text("Note · checklist lines supported") }, minLines = 4)
        } },
        confirmButton = { TextButton(enabled = content.isNotBlank(), onClick = {
            val target = editing; showEditor = false
            val body = buildJsonObject { put("title", title); put("content", content); selectedCategory?.let { put("category_ids", kotlinx.serialization.json.buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(it)) }) } }
            scope.launch {
                (if (target == null) repository.createNote(body) else repository.updateNote(target.id, body))
                    .onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to save note") }
            }
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { showEditor = false }) { Text("Cancel") } }
    )
}

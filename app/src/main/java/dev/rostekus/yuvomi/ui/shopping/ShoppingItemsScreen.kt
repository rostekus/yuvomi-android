package dev.rostekus.yuvomi.ui.shopping

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import dev.rostekus.yuvomi.ui.common.SwipeAction
import dev.rostekus.yuvomi.ui.common.SwipeRow
import dev.rostekus.yuvomi.ui.theme.accents
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Replay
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import dev.rostekus.yuvomi.data.net.ShoppingCategoryDto
import dev.rostekus.yuvomi.data.net.ShoppingItemDto
import dev.rostekus.yuvomi.data.repo.ShoppingRepository
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingItemsScreen(
    listId: Int,
    listName: String,
    acceptsNewItems: Int,
    shoppingRepository: ShoppingRepository,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var items by remember { mutableStateOf<List<ShoppingItemDto>>(emptyList()) }
    var categories by remember { mutableStateOf<List<ShoppingCategoryDto>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isOffline by remember { mutableStateOf(false) }
    var updatedAt by remember { mutableStateOf<Long?>(null) }

    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ShoppingItemDto?>(null) }
    var pendingSuggestions by remember { mutableStateOf<List<dev.rostekus.yuvomi.data.net.ShoppingSuggestionDto>>(emptyList()) }

    fun refresh() {
        scope.launch {
            isRefreshing = true
            shoppingRepository.refreshItems(listId)
                .onSuccess { res ->
                    items = res.data.data
                    categories = res.data.categories
                    isOffline = res.isOffline
                    updatedAt = res.updatedAtEpochMs
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Failed to load items")
                }
            isRefreshing = false
        }
    }

    LaunchedEffect(listId) {
        shoppingRepository.getCachedItems(listId)?.let { cached ->
            items = cached.data.data
            categories = cached.data.categories
            updatedAt = cached.updatedAtEpochMs
        }
    }

    LifecycleResumeEffect(listId) {
        refresh()
        onPauseOrDispose { }
    }

    val groupedItems = remember(items, categories) {
        val byCat = items.groupBy { it.category }
        val orderedNames = categories.sortedBy { it.sortOrder }.map { it.name }
        val result = mutableListOf<Pair<String, List<ShoppingItemDto>>>()
        for (catName in orderedNames) {
            val catItems = byCat[catName]
            if (!catItems.isNullOrEmpty()) {
                result.add(catName to catItems)
            }
        }
        val knownSet = orderedNames.toSet()
        for ((catName, catItems) in byCat) {
            if (catName !in knownSet && catItems.isNotEmpty()) {
                result.add((catName.ifBlank { "Other" }) to catItems)
            }
        }
        result
    }

    val hasChecked = items.any { it.isChecked == 1 }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(listName) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (hasChecked && !isOffline) {
                        IconButton(onClick = {
                            scope.launch {
                                shoppingRepository.clearChecked(listId)
                                    .onSuccess { refresh() }
                                    .onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "Failed to clear checked")
                                    }
                            }
                        }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear checked")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (acceptsNewItems == 1) {
                FloatingActionButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add item")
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
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { refresh() },
                modifier = Modifier.fillMaxSize()
            ) {
                if (items.isEmpty() && !isRefreshing) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "This list is empty.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 88.dp, top = 8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        groupedItems.forEach { (categoryName, categoryItems) ->
                            item(key = "header_$categoryName") {
                                Text(
                                    text = categoryName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(categoryItems, key = { it.id }) { item ->
                                val checked = item.isChecked == 1
                                SwipeRow(
                                    shape = androidx.compose.ui.graphics.RectangleShape,
                                    startAction = SwipeAction(
                                        if (checked) androidx.compose.material.icons.Icons.Default.Replay else androidx.compose.material.icons.Icons.Default.Check,
                                        if (checked) "Uncheck" else "Check off", MaterialTheme.accents.tasks
                                    ) {
                                        scope.launch {
                                            shoppingRepository.toggleChecked(item.id, !checked).onSuccess { refresh() }
                                                .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Update failed") }
                                        }
                                    },
                                    endAction = SwipeAction(androidx.compose.material.icons.Icons.Default.Delete, "Delete", MaterialTheme.colorScheme.error) {
                                        scope.launch {
                                            shoppingRepository.deleteItem(item.id).onSuccess { refresh() }
                                                .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Delete failed") }
                                        }
                                    }
                                ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.background)
                                        .clickable(enabled = !isOffline) { editingItem = item }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { newChecked ->
                                            scope.launch {
                                                shoppingRepository.toggleChecked(item.id, newChecked)
                                                    .onSuccess { refresh() }
                                                    .onFailure { err ->
                                                        snackbarHostState.showSnackbar(err.message ?: "Update failed")
                                                    }
                                            }
                                        }
                                    )
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 8.dp)
                                    ) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                                            color = if (checked) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        if (!item.quantity.isNullOrBlank()) {
                                            Text(
                                                text = item.quantity,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (true) {
                                        IconButton(onClick = {
                                            scope.launch {
                                                shoppingRepository.deleteItem(item.id)
                                                    .onSuccess { refresh() }
                                                    .onFailure { err ->
                                                        snackbarHostState.showSnackbar(err.message ?: "Delete failed")
                                                    }
                                            }
                                        }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete item",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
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

    if (showAddDialog) {
        AddShoppingItemDialog(
            categories = categories,
            onDismiss = { showAddDialog = false },
            onAdd = { name, qty, cat ->
                showAddDialog = false
                scope.launch {
                    shoppingRepository.addItem(listId, name, qty, cat)
                        .onSuccess { refresh() }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: "Failed to add item")
                    }
                }
            },
            onSearch = { query -> scope.launch {
                kotlinx.coroutines.delay(220)
                shoppingRepository.suggestions(query).onSuccess { pendingSuggestions = it }
            } },
            suggestions = pendingSuggestions,
            onChooseSuggestion = { suggestion ->
                scope.launch {
                    shoppingRepository.addItem(listId, suggestion.name, suggestion.quantity, suggestion.category)
                        .onSuccess { showAddDialog = false; refresh() }
                        .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Failed to add item") }
                }
            }
        )
    }

    editingItem?.let { current ->
        EditShoppingItemDialog(
            item = current,
            onDismiss = { editingItem = null },
            onSave = { newName, newQty ->
                editingItem = null
                scope.launch {
                    shoppingRepository.editItem(current.id, newName, newQty)
                        .onSuccess { refresh() }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: "Failed to update item")
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddShoppingItemDialog(
    categories: List<ShoppingCategoryDto>,
    onDismiss: () -> Unit,
    onAdd: (name: String, quantity: String?, category: String?) -> Unit,
    onSearch: (String) -> Unit,
    suggestions: List<dev.rostekus.yuvomi.data.net.ShoppingSuggestionDto>,
    onChooseSuggestion: (dev.rostekus.yuvomi.data.net.ShoppingSuggestionDto) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("") }
    var catExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; onSearch(it) },
                    label = { Text("Item name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                suggestions.filter { it.name.startsWith(name, ignoreCase = true) && it.name != name }
                    .take(5).forEach { suggestion ->
                        TextButton(onClick = { onChooseSuggestion(suggestion) }) { Text(suggestion.name) }
                    }
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Quantity (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (categories.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedCategory.ifBlank { "Default category" },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { catExpanded = true }
                        )
                        DropdownMenu(
                            expanded = catExpanded,
                            onDismissRequest = { catExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Default category") },
                                onClick = {
                                    selectedCategory = ""
                                    catExpanded = false
                                }
                            )
                            categories.sortedBy { it.sortOrder }.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.name) },
                                    onClick = {
                                        selectedCategory = cat.name
                                        catExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onAdd(name, quantity.ifBlank { null }, selectedCategory.ifBlank { null }) }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EditShoppingItemDialog(
    item: ShoppingItemDto,
    onDismiss: () -> Unit,
    onSave: (name: String, quantity: String?) -> Unit
) {
    var name by remember { mutableStateOf(item.name) }
    var quantity by remember { mutableStateOf(item.quantity.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Item name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Quantity (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name, quantity.ifBlank { null }) }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

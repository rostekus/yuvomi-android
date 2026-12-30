package dev.rostekus.yuvomi.ui.meals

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
import dev.rostekus.yuvomi.data.net.MealDto
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.ui.common.FamilyEmpty
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

@Composable
fun MealsScreen(repository: FamilyRepository, onRecipes: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var week by remember { mutableStateOf(LocalDate.now().with(java.time.DayOfWeek.MONDAY)) }
    var meals by remember { mutableStateOf<List<MealDto>>(emptyList()) }
    var offline by remember { mutableStateOf(false) }
    var updated by remember { mutableStateOf<Long?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var mealType by remember { mutableStateOf("dinner") }
    var shoppingLists by remember { mutableStateOf<List<dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto>>(emptyList()) }
    var sendTargetMeal by remember { mutableStateOf<MealDto?>(null) }
    var sendWeek by remember { mutableStateOf(false) }
    var pickerOpen by remember { mutableStateOf(false) }
    val datePicker = androidx.compose.material3.rememberDatePickerState()
    fun refresh() { scope.launch {
        repository.shoppingLists().onSuccess { shoppingLists = it }
        repository.meals(week.toString()).onSuccess { meals = it.data.data; offline = it.isOffline; updated = it.updatedAtEpochMs }
            .onFailure { snackbar.showSnackbar(it.message ?: "Unable to load meals") }
    } }
    LaunchedEffect(week) {
        repository.cachedMeals(week.toString())?.let { meals = it.data.data; offline = true; updated = it.updatedAtEpochMs }
        refresh()
    }

    Scaffold(topBar = { TopAppBar(title = { Text("Meal plan") }, actions = { Row {
        TextButton(onClick = onRecipes) { Text("Recipes") }
        TextButton(onClick = { week = week.minusWeeks(1) }) { Text("‹") }
        TextButton(onClick = { week = week.plusWeeks(1) }) { Text("›") }
    } }) }, snackbarHost = { SnackbarHost(snackbar) }, floatingActionButton = {
        if (!offline) FloatingActionButton(onClick = { title = ""; date = week.toString(); showCreate = true }) { Icon(Icons.Default.Add, "Plan meal") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (offline) OfflineBanner(updated)
            Text("Week of $week", Modifier.padding(horizontal = 20.dp, vertical = 10.dp), color = dev.rostekus.yuvomi.ui.theme.LocalAccents.current.meals, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            if (!offline && shoppingLists.isNotEmpty()) TextButton(onClick = { sendWeek = true; sendTargetMeal = null }) { Text("Send week to shopping") }
            if (meals.isEmpty()) FamilyEmpty("A week of possibilities. Add a meal plan.")
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(meals.sortedWith(compareBy(MealDto::date, MealDto::mealType)), key = { it.id }) { meal ->
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("${meal.date} · ${meal.mealType.replaceFirstChar { it.uppercase() }}", color = dev.rostekus.yuvomi.ui.theme.LocalAccents.current.meals)
                            Text(meal.title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                            meal.cookName?.let { Text("Cook: $it") }
                            meal.ingredients.forEach { ingredient -> Text("• ${ingredient.quantity.orEmpty()} ${ingredient.name}".trim()) }
                            if (!offline) TextButton(onClick = { scope.launch {
                                repository.deleteMeal(meal.id).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to remove meal") }
                            } }) { Text("Remove") }
                            if (!offline && shoppingLists.isNotEmpty()) TextButton(onClick = { sendTargetMeal = meal; sendWeek = false }) { Text("To shopping list") }
                        }
                    }
                }
            }
        }
    }
    if (showCreate) AlertDialog(
        onDismissRequest = { showCreate = false }, title = { Text("Plan a meal") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Meal") }, singleLine = true)
            OutlinedTextField(date, {}, label = { Text("Date") }, readOnly = true, singleLine = true,
                modifier = Modifier.fillMaxWidth().clickable { pickerOpen = true })
            Row { listOf("breakfast", "lunch", "dinner", "snack").forEach { kind -> TextButton(onClick = { mealType = kind }) { Text(if (kind == mealType) "• ${kind}" else kind) } } }
        } },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = {
            showCreate = false
            val body = buildJsonObject { put("date", date); put("meal_type", mealType); put("title", title) }
            scope.launch { repository.createMeal(body).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to save meal") } }
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
    )
    if (sendWeek || sendTargetMeal != null) AlertDialog(
        onDismissRequest = { sendWeek = false; sendTargetMeal = null },
        title = { Text("Send to shopping list") },
        text = { Column { shoppingLists.forEach { list ->
            TextButton(onClick = {
                val target = sendTargetMeal
                val forWeek = sendWeek
                sendWeek = false; sendTargetMeal = null
                scope.launch {
                    val result = if (forWeek) repository.sendWeekToShopping(week.toString(), list.id)
                        else target?.let { repository.sendMealToShopping(it.id, list.id) } ?: Result.success(Unit)
                    result.onSuccess { snackbar.showSnackbar("Added ingredients to ${list.name}") }
                        .onFailure { snackbar.showSnackbar(it.message ?: "Unable to send ingredients") }
                }
            }) { Text(list.name) }
        } } },
        confirmButton = {}, dismissButton = { TextButton(onClick = { sendWeek = false; sendTargetMeal = null }) { Text("Cancel") } }
    )
    if (pickerOpen) androidx.compose.material3.DatePickerDialog(
        onDismissRequest = { pickerOpen = false },
        confirmButton = { TextButton(onClick = {
            datePicker.selectedDateMillis?.let { date = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString() }
            pickerOpen = false
        }) { Text("Set date") } },
        dismissButton = { TextButton(onClick = { pickerOpen = false }) { Text("Cancel") } }
    ) { androidx.compose.material3.DatePicker(state = datePicker) }
}

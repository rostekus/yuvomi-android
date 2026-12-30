package dev.rostekus.yuvomi.ui.meals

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.data.net.RecipeDto
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.ui.common.FamilyEmpty
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
fun RecipesScreen(repository: FamilyRepository) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val recipes by remember { repository.observeRecipes() }.collectAsState(initial = emptyList())
    var offline by remember { mutableStateOf(false) }
    val updated by remember { repository.recipesSyncedAt() }.collectAsState(initial = null)
    var editor by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var ingredients by remember { mutableStateOf("") }
    var preparation by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<RecipeDto?>(null) }
    var shoppingLists by remember { mutableStateOf<List<dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto>>(emptyList()) }
    fun refresh(force: Boolean = true) { scope.launch {
        repository.shoppingLists().onSuccess { shoppingLists = it }
        repository.syncRecipes(force).onSuccess { offline = false }
            .onFailure { if (it is dev.rostekus.yuvomi.data.net.AppError.Offline) offline = true else snackbar.showSnackbar(it.message ?: "Unable to load recipes") }
    } }
    LaunchedEffect(Unit) { refresh(force = false) }
    Scaffold(topBar = { TopAppBar(title = { Text("Recipes") }) }, snackbarHost = { SnackbarHost(snackbar) }, floatingActionButton = {
        if (!offline) FloatingActionButton(onClick = { editing = null; title = ""; ingredients = ""; preparation = ""; editor = true }) { Icon(Icons.Default.Add, "New recipe") }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (offline) OfflineBanner(updated)
            if (recipes.isEmpty()) FamilyEmpty("Recipes you save will be here.")
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(recipes, key = { it.id }) { recipe ->
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(recipe.title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = dev.rostekus.yuvomi.ui.theme.LocalAccents.current.meals)
                            recipe.servings?.let { Text("$it servings") }
                            recipe.ingredients.forEach { Text("• ${it.quantity.orEmpty()} ${it.name}".trim()) }
                            recipe.preparation?.takeIf(String::isNotBlank)?.let { Text(it, maxLines = 4) }
                            if (!offline && recipe.source == "native") Row {
                                TextButton(onClick = { editing = recipe; title = recipe.title; preparation = recipe.preparation.orEmpty(); ingredients = recipe.ingredients.joinToString("\n") { it.name }; editor = true }) { Text("Edit") }
                                if (shoppingLists.isNotEmpty()) TextButton(onClick = {
                                    scope.launch { repository.sendRecipeToShopping(recipe.id, shoppingLists.first().id).onSuccess { snackbar.showSnackbar("Added ingredients to ${shoppingLists.first().name}") }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to send ingredients") } }
                                }) { Text("To shopping") }
                                TextButton(onClick = { scope.launch {
                                    repository.deleteRecipe(recipe.id).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to delete recipe") }
                                } }) { Text("Delete", color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (editor) AlertDialog(onDismissRequest = { editor = false }, title = { Text(if (editing == null) "New recipe" else "Edit recipe") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(title, { title = it }, label = { Text("Recipe name") }, singleLine = true)
            OutlinedTextField(ingredients, { ingredients = it }, label = { Text("Ingredients · one per line") }, minLines = 3)
            OutlinedTextField(preparation, { preparation = it }, label = { Text("Preparation") }, minLines = 3)
        }
    }, confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = {
        editor = false
        val parsed = ingredients.lines().filter(String::isNotBlank)
        val body = buildJsonObject {
            put("title", title); put("preparation", preparation)
            put("ingredients", kotlinx.serialization.json.buildJsonArray { parsed.forEach { line -> add(buildJsonObject { put("name", line.trim()) }) } })
        }
        val target = editing
        scope.launch {
            if (target == null) repository.createRecipe(body).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to save recipe") }
            else repository.updateRecipe(target.id, target.copy(title = title, preparation = preparation,
                ingredients = parsed.map { dev.rostekus.yuvomi.data.net.RecipeIngredientDto(it) })).onSuccess { refresh() }.onFailure { snackbar.showSnackbar(it.message ?: "Unable to update recipe") }
        }
    }) { Text("Save") } }, dismissButton = { TextButton(onClick = { editor = false }) { Text("Cancel") } })
}

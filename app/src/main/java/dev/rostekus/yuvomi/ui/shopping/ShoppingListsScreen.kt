package dev.rostekus.yuvomi.ui.shopping

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.rostekus.yuvomi.data.net.ShoppingListSummaryDto
import dev.rostekus.yuvomi.data.repo.ShoppingRepository
import dev.rostekus.yuvomi.ui.common.OfflineBanner
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListsScreen(
    shoppingRepository: ShoppingRepository,
    onSelectList: (ShoppingListSummaryDto) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var lists by remember { mutableStateOf<List<ShoppingListSummaryDto>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isOffline by remember { mutableStateOf(false) }
    var updatedAt by remember { mutableStateOf<Long?>(null) }

    fun refresh() {
        scope.launch {
            isRefreshing = true
            shoppingRepository.refreshLists()
                .onSuccess { res ->
                    lists = res.data
                    isOffline = res.isOffline
                    updatedAt = res.updatedAtEpochMs
                }
                .onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Failed to load lists")
                }
            isRefreshing = false
        }
    }

    LaunchedEffect(Unit) {
        shoppingRepository.getCachedLists()?.let { cached ->
            lists = cached.data
            updatedAt = cached.updatedAtEpochMs
        }
    }

    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Shopping") }) },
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
                if (lists.isEmpty() && !isRefreshing) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No shopping lists found.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(lists, key = { it.id }) { list ->
                            val openCount = (list.itemTotal - list.itemChecked).coerceAtLeast(0)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectList(list) }
                            ) {
                                ListItem(
                                    headlineContent = { Text(list.name) },
                                    supportingContent = {
                                        val ro = if (list.acceptsNewItems == 0) " • Read-only" else ""
                                        Text("$openCount open • ${list.itemChecked}/${list.itemTotal} checked$ro")
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

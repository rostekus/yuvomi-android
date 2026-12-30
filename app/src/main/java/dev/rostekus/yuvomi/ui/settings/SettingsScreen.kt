package dev.rostekus.yuvomi.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Switch
import androidx.compose.material3.ListItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.data.repo.AuthRepository
import dev.rostekus.yuvomi.data.store.SecretStore
import dev.rostekus.yuvomi.data.store.SettingsStore
import dev.rostekus.yuvomi.ui.setup.CustomHeadersEditor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import dev.rostekus.yuvomi.notify.scheduleReminderSync
import dev.rostekus.yuvomi.notify.clearReminderWork
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    authRepository: AuthRepository,
    settingsStore: SettingsStore,
    secretStore: SecretStore,
    onChangeServer: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val settings by settingsStore.state.collectAsState()
    var remindersEnabled by remember {
        mutableStateOf(context.getSharedPreferences("preferences", 0).getBoolean("reminders_enabled", true))
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        remindersEnabled = granted
        context.getSharedPreferences("preferences", 0).edit().putBoolean("reminders_enabled", granted).apply()
        if (granted) scheduleReminderSync(context) else clearReminderWork(context)
    }
    var headers by remember { mutableStateOf(secretStore.getCustomHeaders()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Account",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = buildString {
                    append(settings.displayName ?: "Signed in")
                    settings.username?.let { append(" (@$it)") }
                },
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = "Server: ${settings.serverUrl.orEmpty()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ListItem(
                headlineContent = { Text("Reminders") },
                supportingContent = { Text("Sync upcoming reminders and show local notifications") },
                trailingContent = {
                    Switch(
                        checked = remindersEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                remindersEnabled = enabled
                                context.getSharedPreferences("preferences", 0).edit().putBoolean("reminders_enabled", enabled).apply()
                                if (enabled) scheduleReminderSync(context) else clearReminderWork(context)
                            }
                        }
                    )
                }
            )

            var changesEnabled by remember { mutableStateOf(context.getSharedPreferences("preferences", 0).getBoolean("change_notifications_enabled", true)) }
            ListItem(
                headlineContent = { Text("Family changes") },
                supportingContent = { Text("Notify about new or changed tasks, lists, notes and events (checked about every 15 minutes)") },
                trailingContent = {
                    Switch(
                        checked = changesEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            changesEnabled = enabled
                            context.getSharedPreferences("preferences", 0).edit().putBoolean("change_notifications_enabled", enabled).apply()
                            if (enabled) dev.rostekus.yuvomi.notify.scheduleChangeWatch(context)
                        }
                    )
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            CustomHeadersEditor(
                headers = headers,
                onHeadersChange = {
                    headers = it
                    statusMessage = null
                },
                initiallyExpanded = true
            )

            if (statusMessage != null) {
                Text(
                    text = statusMessage!!,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = {
                        val url = settings.serverUrl.orEmpty()
                        scope.launch {
                            isBusy = true
                            statusMessage = null
                            authRepository.testConnection(url, headers)
                                .onSuccess { v ->
                                    isError = false
                                    statusMessage = "Connected: ${v.appName}"
                                }
                                .onFailure { err ->
                                    isError = true
                                    statusMessage = err.message ?: "Connection failed"
                                }
                            isBusy = false
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test")
                }

                Button(
                    enabled = !isBusy,
                    onClick = {
                        val url = settings.serverUrl.orEmpty()
                        scope.launch {
                            isBusy = true
                            statusMessage = null
                            authRepository.saveServerConfig(url, headers)
                                .onSuccess {
                                    isError = false
                                    statusMessage = "Headers saved."
                                }
                                .onFailure { err ->
                                    isError = true
                                    statusMessage = err.message ?: "Invalid headers"
                                }
                            isBusy = false
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save headers")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            OutlinedButton(
                enabled = !isBusy,
                onClick = onChangeServer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Change server")
            }

            Button(
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                onClick = {
                    scope.launch {
                        isBusy = true
                        authRepository.signOut()
                        clearReminderWork(context)
                        isBusy = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sign out")
            }
        }
    }
}

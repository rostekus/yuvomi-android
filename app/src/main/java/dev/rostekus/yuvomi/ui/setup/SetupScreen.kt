package dev.rostekus.yuvomi.ui.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.rostekus.yuvomi.BuildConfig
import dev.rostekus.yuvomi.data.net.CustomHeader
import dev.rostekus.yuvomi.data.repo.AuthRepository
import dev.rostekus.yuvomi.data.store.SecretStore
import dev.rostekus.yuvomi.data.store.SettingsStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    authRepository: AuthRepository,
    settingsStore: SettingsStore,
    secretStore: SecretStore,
    onContinueToLogin: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var serverUrl by remember { mutableStateOf(settingsStore.currentServerUrl().orEmpty()) }
    var headers by remember { mutableStateOf(secretStore.getCustomHeaders()) }
    var isTesting by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Connect to Yuvomi") })
        }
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
                text = if (BuildConfig.DEBUG) {
                    "Enter your Yuvomi server URL (HTTPS, or HTTP in debug builds)."
                } else {
                    "Enter your Yuvomi server URL (HTTPS required)."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = serverUrl,
                onValueChange = {
                    serverUrl = it
                    statusMessage = null
                },
                label = { Text("Server URL") },
                placeholder = { Text("https://yuvomi.example.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            CustomHeadersEditor(
                headers = headers,
                onHeadersChange = {
                    headers = it
                    statusMessage = null
                }
            )

            if (statusMessage != null) {
                Text(
                    text = statusMessage!!,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    enabled = !isTesting && !isSaving,
                    onClick = {
                        scope.launch {
                            isTesting = true
                            statusMessage = null
                            val result = authRepository.testConnection(serverUrl, headers)
                            isTesting = false
                            result.onSuccess { version ->
                                isError = false
                                val ver = version.version?.let { " ($it)" } ?: ""
                                statusMessage = "Connected: ${version.appName}$ver"
                            }.onFailure { err ->
                                isError = true
                                statusMessage = err.message ?: "Connection failed"
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Test connection")
                    }
                }

                Button(
                    enabled = !isTesting && !isSaving,
                    onClick = {
                        scope.launch {
                            isSaving = true
                            statusMessage = null
                            val testResult = authRepository.testConnection(serverUrl, headers)
                            if (testResult.isFailure) {
                                isSaving = false
                                isError = true
                                statusMessage = testResult.exceptionOrNull()?.message ?: "Connection failed"
                                return@launch
                            }
                            val saveResult = authRepository.saveServerConfig(serverUrl, headers)
                            isSaving = false
                            saveResult.onSuccess {
                                onContinueToLogin()
                            }.onFailure { err ->
                                isError = true
                                statusMessage = err.message ?: "Failed to save configuration"
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Continue")
                    }
                }
            }
        }
    }
}

package dev.rostekus.yuvomi.data.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "yuvomi_settings")

data class SettingsState(
    val serverUrl: String? = null,
    val deviceId: String = "",
    val userId: Int? = null,
    val username: String? = null,
    val displayName: String? = null
)

class SettingsStore(context: Context) {
    private val dataStore = context.dataStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        val initial = runBlocking {
            val prefs = dataStore.data.first()
            var deviceId = prefs[KEY_DEVICE_ID]
            if (deviceId.isNullOrBlank()) {
                deviceId = UUID.randomUUID().toString()
                dataStore.edit { it[KEY_DEVICE_ID] = deviceId }
            }
            SettingsState(
                serverUrl = prefs[KEY_SERVER_URL],
                deviceId = deviceId,
                userId = prefs[KEY_USER_ID],
                username = prefs[KEY_USERNAME],
                displayName = prefs[KEY_DISPLAY_NAME]
            )
        }
        _state.value = initial

        scope.launch {
            dataStore.data.collect { prefs ->
                _state.value = SettingsState(
                    serverUrl = prefs[KEY_SERVER_URL],
                    deviceId = prefs[KEY_DEVICE_ID] ?: initial.deviceId,
                    userId = prefs[KEY_USER_ID],
                    username = prefs[KEY_USERNAME],
                    displayName = prefs[KEY_DISPLAY_NAME]
                )
            }
        }
    }

    fun currentServerUrl(): String? = _state.value.serverUrl

    fun currentDeviceId(): String = _state.value.deviceId

    suspend fun setServerUrl(url: String?) {
        dataStore.edit { prefs ->
            if (url.isNullOrBlank()) {
                prefs.remove(KEY_SERVER_URL)
            } else {
                prefs[KEY_SERVER_URL] = url
            }
        }
    }

    suspend fun setUserInfo(userId: Int?, username: String?, displayName: String?) {
        dataStore.edit { prefs ->
            if (userId == null) prefs.remove(KEY_USER_ID) else prefs[KEY_USER_ID] = userId
            if (username == null) prefs.remove(KEY_USERNAME) else prefs[KEY_USERNAME] = username
            if (displayName == null) prefs.remove(KEY_DISPLAY_NAME) else prefs[KEY_DISPLAY_NAME] = displayName
        }
    }

    suspend fun clearUserInfo() {
        setUserInfo(null, null, null)
    }

    companion object {
        private val KEY_SERVER_URL = stringPreferencesKey("server_url")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_USER_ID = intPreferencesKey("user_id")
        private val KEY_USERNAME = stringPreferencesKey("username")
        private val KEY_DISPLAY_NAME = stringPreferencesKey("display_name")
    }
}

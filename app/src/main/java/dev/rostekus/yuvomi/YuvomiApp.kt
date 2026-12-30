package dev.rostekus.yuvomi

import android.app.Application
import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.repo.AuthRepository
import dev.rostekus.yuvomi.data.repo.ShoppingRepository
import dev.rostekus.yuvomi.data.repo.TaskRepository
import dev.rostekus.yuvomi.data.store.AndroidKeystoreSecretStore
import dev.rostekus.yuvomi.data.store.JsonCache
import dev.rostekus.yuvomi.data.store.SecretStore
import dev.rostekus.yuvomi.data.store.SettingsStore
import java.io.File

class YuvomiApp : Application() {
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var secretStore: SecretStore
        private set
    lateinit var jsonCache: JsonCache
        private set
    lateinit var apiClient: ApiClient
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var shoppingRepository: ShoppingRepository
        private set
    lateinit var taskRepository: TaskRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
        secretStore = AndroidKeystoreSecretStore(this)
        jsonCache = JsonCache(File(filesDir, "json_cache"))

        lateinit var authRepoRef: AuthRepository
        apiClient = ApiClient(
            originProvider = { settingsStore.currentServerUrl() },
            headersProvider = { secretStore.getCustomHeaders() },
            tokenProvider = { secretStore.getDeviceCredential() },
            onUnauthorized = { authRepoRef.handleUnauthorized() }
        )
        authRepoRef = AuthRepository(apiClient, settingsStore, secretStore, jsonCache)
        authRepository = authRepoRef
        shoppingRepository = ShoppingRepository(apiClient, jsonCache)
        taskRepository = TaskRepository(apiClient, jsonCache)
    }
}

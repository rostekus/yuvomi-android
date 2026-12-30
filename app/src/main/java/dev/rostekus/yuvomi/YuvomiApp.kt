package dev.rostekus.yuvomi

import android.app.Application
import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.repo.AuthRepository
import dev.rostekus.yuvomi.data.repo.FamilyRepository
import dev.rostekus.yuvomi.data.repo.ShoppingRepository
import dev.rostekus.yuvomi.data.repo.TaskRepository
import dev.rostekus.yuvomi.data.store.AndroidKeystoreSecretStore
import dev.rostekus.yuvomi.data.store.JsonCache
import dev.rostekus.yuvomi.data.store.SecretStore
import dev.rostekus.yuvomi.data.store.SettingsStore
import java.io.File
import dev.rostekus.yuvomi.notify.scheduleReminderSync
import dev.rostekus.yuvomi.notify.clearReminderWork
import dev.rostekus.yuvomi.notify.clearChangeWatch
import dev.rostekus.yuvomi.notify.scheduleChangeWatch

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
    lateinit var familyRepository: FamilyRepository
        private set
    lateinit var database: dev.rostekus.yuvomi.data.db.AppDatabase
        private set
    lateinit var localSearch: dev.rostekus.yuvomi.data.db.LocalSearch
        private set
    lateinit var offlineQueue: dev.rostekus.yuvomi.data.offline.OfflineQueue
        private set

    /** Wipes everything stored for the signed-in user: database, file cache and queued offline edits. */
    fun clearLocalData() {
        Thread {
            runCatching { database.clearAllTables() }
            runCatching { offlineQueue.clear() }
        }.start()
    }

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
        secretStore = AndroidKeystoreSecretStore(this)
        jsonCache = JsonCache(File(filesDir, "json_cache"))
        database = androidx.room.Room.databaseBuilder(this, dev.rostekus.yuvomi.data.db.AppDatabase::class.java, "yuvomi.db")
            .fallbackToDestructiveMigration(dropAllTables = true)   // everything in it can be re-downloaded
            .build()

        lateinit var authRepoRef: AuthRepository
        apiClient = ApiClient(
            originProvider = { settingsStore.currentServerUrl() },
            headersProvider = { secretStore.getCustomHeaders() },
            tokenProvider = { secretStore.getDeviceCredential() },
            onUnauthorized = {
                authRepoRef.handleUnauthorized()
                clearReminderWork(this)
                clearChangeWatch(this)
            }
        )
        authRepoRef = AuthRepository(apiClient, settingsStore, secretStore, jsonCache)
        authRepository = authRepoRef
        authRepoRef.onLocalDataCleared = { clearLocalData() }
        offlineQueue = dev.rostekus.yuvomi.data.offline.OfflineQueue(this, apiClient, File(filesDir, "offline"))
        shoppingRepository = ShoppingRepository(apiClient, jsonCache, offlineQueue, database)
        taskRepository = TaskRepository(apiClient, jsonCache, offlineQueue, database)
        familyRepository = FamilyRepository(apiClient, jsonCache, database)
        localSearch = dev.rostekus.yuvomi.data.db.LocalSearch(database)
        scheduleReminderSync(this)
        scheduleChangeWatch(this)
        if (offlineQueue.hasPending()) offlineQueue.scheduleFlush()
    }
}

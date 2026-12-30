package dev.rostekus.yuvomi.data.repo

import dev.rostekus.yuvomi.BuildConfig
import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.net.AppError
import dev.rostekus.yuvomi.data.net.CustomHeader
import dev.rostekus.yuvomi.data.net.CustomHeadersInterceptor
import dev.rostekus.yuvomi.data.net.DeviceCreateRequestDto
import dev.rostekus.yuvomi.data.net.DeviceCreateResponseDto
import dev.rostekus.yuvomi.data.net.ErrorMapper
import dev.rostekus.yuvomi.data.net.HeaderRules
import dev.rostekus.yuvomi.data.net.LoginRequestDto
import dev.rostekus.yuvomi.data.net.LoginResponseDto
import dev.rostekus.yuvomi.data.net.OriginUtils
import dev.rostekus.yuvomi.data.net.VersionResponseDto
import dev.rostekus.yuvomi.data.net.YuvomiApi
import dev.rostekus.yuvomi.data.net.isCloudflareBlocked
import dev.rostekus.yuvomi.data.store.JsonCache
import dev.rostekus.yuvomi.data.store.SecretStore
import dev.rostekus.yuvomi.data.store.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class AuthRepository(
    private val apiClient: ApiClient,
    private val settingsStore: SettingsStore,
    private val secretStore: SecretStore,
    private val jsonCache: JsonCache
) {
    private val _isLoggedIn = MutableStateFlow(!secretStore.getDeviceCredential().isNullOrBlank())
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    suspend fun testConnection(
        rawUrl: String,
        headers: List<CustomHeader>,
        allowHttp: Boolean = BuildConfig.DEBUG
    ): Result<VersionResponseDto> = withContext(Dispatchers.IO) {
        runCatching {
            val origin = OriginUtils.normalizeServerUrl(rawUrl, allowHttp).getOrThrow()
            HeaderRules.validateHeaders(headers)?.let { msg ->
                throw AppError.InvalidServer(msg)
            }

            val probeClient = OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .addInterceptor(CustomHeadersInterceptor({ origin }, { headers }))
                .build()

            val probeApi = Retrofit.Builder()
                .baseUrl("${origin.trimEnd('/')}/")
                .client(probeClient)
                .addConverterFactory(apiClient.json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(YuvomiApi::class.java)

            val response = try {
                probeApi.getVersion()
            } catch (t: Throwable) {
                throw ErrorMapper.fromThrowable(t)
            }

            if (response.isCloudflareBlocked()) {
                throw AppError.CloudflareBlocked()
            }
            if (!response.isSuccessful) {
                throw ErrorMapper.fromResponse(response)
            }

            val rawBody = response.body()?.string().orEmpty()
            val version = runCatching {
                apiClient.json.decodeFromString<VersionResponseDto>(rawBody)
            }.getOrElse {
                throw AppError.InvalidServer("Unexpected response from server.")
            }

            if (version.product != "yuvomi" || version.clientApi != 1) {
                throw AppError.InvalidServer(
                    "Incompatible server (product=${version.product.ifBlank { "unknown" }}, client_api=${version.clientApi})."
                )
            }
            version
        }
    }

    suspend fun saveServerConfig(
        rawUrl: String,
        headers: List<CustomHeader>,
        allowHttp: Boolean = BuildConfig.DEBUG
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val origin = OriginUtils.normalizeServerUrl(rawUrl, allowHttp).getOrThrow()
            HeaderRules.validateHeaders(headers)?.let { msg ->
                throw AppError.InvalidServer(msg)
            }

            val previousOrigin = settingsStore.currentServerUrl()
            val cleanedHeaders = headers
                .map { CustomHeader(it.name.trim(), it.value) }
                .filter { it.name.isNotEmpty() }

            secretStore.setCustomHeaders(cleanedHeaders)
            if (previousOrigin != null && previousOrigin != origin) {
                secretStore.clearCredential()
                settingsStore.clearUserInfo()
                jsonCache.clearAll()
                onLocalDataCleared()
                _isLoggedIn.value = false
            }
            settingsStore.setServerUrl(origin)
            origin
        }
    }

    suspend fun login(
        username: String,
        password: String,
        deviceName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val trimmedUser = username.trim()
        if (trimmedUser.isEmpty() || password.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Username and password are required."))
        }

        val api = try {
            apiClient.requireApi()
        } catch (t: Throwable) {
            return@withContext Result.failure(ErrorMapper.fromThrowable(t))
        }

        apiClient.cookieJar.clear()
        try {
            val loginResp = try {
                api.login(LoginRequestDto(trimmedUser, password))
            } catch (t: Throwable) {
                return@withContext Result.failure(ErrorMapper.fromThrowable(t))
            }

            if (loginResp.isCloudflareBlocked()) {
                return@withContext Result.failure(AppError.CloudflareBlocked())
            }
            if (!loginResp.isSuccessful) {
                return@withContext Result.failure(ErrorMapper.fromResponse(loginResp))
            }

            val loginBody = loginResp.body()?.string().orEmpty()
            val parsedLogin = runCatching {
                apiClient.json.decodeFromString<LoginResponseDto>(loginBody)
            }.getOrElse {
                return@withContext Result.failure(AppError.InvalidServer("Unexpected login response."))
            }

            if (parsedLogin.twoFactorRequired == true) {
                return@withContext Result.failure(AppError.Server(400, "two_factor_required", "2FA not supported yet"))
            }

            val csrfToken = parsedLogin.csrfToken?.takeIf { it.isNotBlank() }
                ?: return@withContext Result.failure(AppError.InvalidServer("Missing CSRF token in login response."))

            val deviceResp = try {
                api.createDevice(
                    csrfToken = csrfToken,
                    request = DeviceCreateRequestDto(
                        name = deviceName.ifBlank { "Android" }.take(80),
                        platform = "android",
                        deviceId = settingsStore.currentDeviceId()
                    )
                )
            } catch (t: Throwable) {
                return@withContext Result.failure(ErrorMapper.fromThrowable(t))
            }

            if (deviceResp.isCloudflareBlocked()) {
                return@withContext Result.failure(AppError.CloudflareBlocked())
            }
            if (!deviceResp.isSuccessful) {
                return@withContext Result.failure(ErrorMapper.fromResponse(deviceResp))
            }

            val deviceBody = deviceResp.body()?.string().orEmpty()
            val parsedDevice = runCatching {
                apiClient.json.decodeFromString<DeviceCreateResponseDto>(deviceBody)
            }.getOrElse {
                return@withContext Result.failure(AppError.InvalidServer("Unexpected device registration response."))
            }

            secretStore.setDeviceCredential(parsedDevice.credential)
            val user = parsedLogin.user
            settingsStore.setUserInfo(
                userId = user?.id,
                username = user?.username ?: trimmedUser,
                displayName = user?.displayName ?: trimmedUser
            )
            _isLoggedIn.value = true

            // End temporary cookie session; ignore errors since credential is already stored.
            runCatching { api.logout(csrfToken) }
            Result.success(Unit)
        } finally {
            apiClient.cookieJar.clear()
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        runCatching {
            apiClient.requireApi().revokeCurrentDevice()
        }
        clearLocalSession()
    }

    /** Called after the file cache is wiped so the database and offline queue are wiped too. */
    var onLocalDataCleared: () -> Unit = {}

    fun handleUnauthorized() {
        secretStore.clearCredential()
        jsonCache.clearAll()
        onLocalDataCleared()
        _isLoggedIn.value = false
    }

    private suspend fun clearLocalSession() {
        secretStore.clearCredential()
        settingsStore.clearUserInfo()
        jsonCache.clearAll()
        onLocalDataCleared()
        _isLoggedIn.value = false
    }
}

package dev.rostekus.yuvomi.data.net

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class ApiClient(
    private val originProvider: () -> String?,
    private val headersProvider: () -> List<CustomHeader>,
    private val tokenProvider: () -> String?,
    private val onUnauthorized: () -> Unit
) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    val cookieJar = InMemoryCookieJar()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(cookieJar)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(CustomHeadersInterceptor(originProvider, headersProvider))
        .addInterceptor(AuthInterceptor(originProvider, tokenProvider, onUnauthorized))
        .addInterceptor { chain ->
            // Any write means the local copies may be out of date, so the next screen sync must not be skipped.
            val request = chain.request()
            if (request.method != "GET" && request.method != "HEAD") dev.rostekus.yuvomi.data.db.MutationClock.last = System.currentTimeMillis()
            chain.proceed(request)
        }
        .build()

    @Volatile
    private var cachedOrigin: String? = null

    @Volatile
    private var cachedApi: YuvomiApi? = null

    fun apiFor(origin: String): YuvomiApi {
        val normalized = origin.trimEnd('/') + "/"
        val existing = cachedApi
        if (existing != null && cachedOrigin == normalized) {
            return existing
        }
        synchronized(this) {
            val recheck = cachedApi
            if (recheck != null && cachedOrigin == normalized) {
                return recheck
            }
            val created = Retrofit.Builder()
                .baseUrl(normalized)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(YuvomiApi::class.java)
            cachedOrigin = normalized
            cachedApi = created
            return created
        }
    }

    fun requireApi(): YuvomiApi {
        val origin = originProvider()?.takeIf { it.isNotBlank() }
            ?: throw AppError.InvalidServer("Server URL is not configured.")
        return apiFor(origin)
    }
}

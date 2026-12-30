package dev.rostekus.yuvomi.data.net

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

sealed class AppError(override val message: String) : Exception(message) {
    class CloudflareBlocked : AppError("Blocked by Cloudflare Access, check headers")
    class Unauthorized(message: String = "Session expired. Please sign in again.") : AppError(message)
    class RateLimited : AppError("Too many requests. Please wait a moment and try again.")
    class Offline(message: String = "You appear to be offline.") : AppError(message)
    class Server(val code: Int, val reason: String?, message: String) : AppError(message)
    class InvalidServer(message: String) : AppError(message)
}

@Serializable
data class ServerErrorBody(
    val error: String? = null,
    val message: String? = null,
    val reason: String? = null
)

object ErrorMapper {
    private val json = Json { ignoreUnknownKeys = true }

    fun fromResponse(response: Response<*>): AppError {
        val code = response.code()
        if (code in 300..399) {
            return AppError.CloudflareBlocked()
        }
        val contentType = response.headers()["Content-Type"] ?: ""
        val rawBody = runCatching { response.errorBody()?.string() }.getOrNull().orEmpty()
        if (isHtmlResponse(contentType, rawBody)) {
            return AppError.CloudflareBlocked()
        }
        return mapHttpCode(code, rawBody)
    }

    fun fromOkHttpResponse(code: Int, contentType: String?, bodyText: String?): AppError {
        if (code in 300..399 || isHtmlResponse(contentType.orEmpty(), bodyText.orEmpty())) {
            return AppError.CloudflareBlocked()
        }
        return mapHttpCode(code, bodyText.orEmpty())
    }

    fun fromThrowable(t: Throwable): AppError {
        return when (t) {
            is AppError -> t
            is HttpException -> {
                val resp = t.response()
                if (resp != null) fromResponse(resp)
                else AppError.Server(t.code(), null, t.message())
            }
            is IOException -> AppError.Offline()
            else -> AppError.Server(0, null, t.message ?: "Unexpected error")
        }
    }

    fun isHtmlResponse(contentType: String, body: String): Boolean {
        if (contentType.contains("text/html", ignoreCase = true)) return true
        val trimmed = body.trimStart()
        return trimmed.startsWith("<!doctype html", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true)
    }

    private fun mapHttpCode(code: Int, rawBody: String): AppError {
        val parsed = runCatching { json.decodeFromString<ServerErrorBody>(rawBody) }.getOrNull()
        val serverMessage = parsed?.error?.takeIf { it.isNotBlank() }
            ?: parsed?.message?.takeIf { it.isNotBlank() }

        return when (code) {
            401 -> AppError.Unauthorized(serverMessage ?: "Authentication required.")
            429 -> AppError.RateLimited()
            else -> AppError.Server(
                code = code,
                reason = parsed?.reason,
                message = serverMessage ?: "Request failed ($code)"
            )
        }
    }
}

fun Response<ResponseBody>.isCloudflareBlocked(): Boolean {
    if (code() in 300..399) return true
    val contentType = headers()["Content-Type"].orEmpty()
    if (contentType.contains("text/html", ignoreCase = true)) return true
    val peek = runCatching {
        body()?.source()?.peek()?.readUtf8(256)
            ?: errorBody()?.source()?.peek()?.readUtf8(256)
    }.getOrNull().orEmpty()
    return ErrorMapper.isHtmlResponse(contentType, peek)
}

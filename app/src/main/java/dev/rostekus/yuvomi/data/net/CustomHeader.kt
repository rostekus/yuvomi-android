package dev.rostekus.yuvomi.data.net

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Serializable
data class CustomHeader(
    val name: String,
    val value: String
)

object HeaderRules {
    val RESERVED_HEADERS = setOf(
        "authorization",
        "cookie",
        "host",
        "content-type",
        "x-csrf-token"
    )

    fun isReserved(name: String): Boolean =
        name.trim().lowercase() in RESERVED_HEADERS

    fun validateHeaders(headers: List<CustomHeader>): String? {
        for (header in headers) {
            val trimmedName = header.name.trim()
            if (trimmedName.isEmpty() && header.value.isEmpty()) continue
            if (trimmedName.isEmpty()) {
                return "Header name cannot be empty."
            }
            if (isReserved(trimmedName)) {
                return "Header '$trimmedName' is reserved and cannot be overridden."
            }
            if (trimmedName.any { it.isISOControl() || it == ':' || it.isWhitespace() }) {
                return "Header name '$trimmedName' contains invalid characters."
            }
            if (header.value.any { it == '\r' || it == '\n' }) {
                return "Header value for '$trimmedName' contains invalid line breaks."
            }
        }
        return null
    }
}

object OriginUtils {
    fun normalizeServerUrl(raw: String, allowHttp: Boolean): Result<String> {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Server URL is required."))
        }
        val withScheme = if ("://" !in trimmed) {
            "https://$trimmed"
        } else {
            trimmed
        }
        val parsed = withScheme.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid server URL."))

        if (!allowHttp && !parsed.isHttps) {
            return Result.failure(IllegalArgumentException("HTTPS is required in release builds."))
        }
        if (parsed.scheme != "https" && parsed.scheme != "http") {
            return Result.failure(IllegalArgumentException("Only HTTP and HTTPS URLs are supported."))
        }

        val portSuffix = if ((parsed.scheme == "https" && parsed.port == 443) ||
            (parsed.scheme == "http" && parsed.port == 80)
        ) {
            ""
        } else {
            ":${parsed.port}"
        }
        return Result.success("${parsed.scheme}://${parsed.host}$portSuffix")
    }

    fun matchesOrigin(requestUrl: HttpUrl, configuredOrigin: String?): Boolean {
        if (configuredOrigin.isNullOrBlank()) return false
        val originUrl = configuredOrigin.toHttpUrlOrNull() ?: return false
        return requestUrl.scheme == originUrl.scheme &&
            requestUrl.host.equals(originUrl.host, ignoreCase = true) &&
            requestUrl.port == originUrl.port
    }
}

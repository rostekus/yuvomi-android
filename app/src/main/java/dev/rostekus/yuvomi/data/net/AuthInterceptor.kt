package dev.rostekus.yuvomi.data.net

import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(
    private val originProvider: () -> String?,
    private val tokenProvider: () -> String?,
    private val onUnauthorized: () -> Unit
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val configuredOrigin = originProvider()
        val token = tokenProvider()

        val authedRequest = if (!token.isNullOrBlank() &&
            OriginUtils.matchesOrigin(request.url, configuredOrigin) &&
            request.header("Authorization") == null &&
            request.header("X-Skip-Auth") == null
        ) {
            request.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else if (request.header("X-Skip-Auth") != null) {
            request.newBuilder()
                .removeHeader("X-Skip-Auth")
                .build()
        } else {
            request
        }

        val response = chain.proceed(authedRequest)
        if (response.code == 401 && !token.isNullOrBlank() &&
            OriginUtils.matchesOrigin(request.url, configuredOrigin) &&
            !request.url.encodedPath.endsWith("/api/v1/auth/login")
        ) {
            onUnauthorized()
        }
        return response
    }
}

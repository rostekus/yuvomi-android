package dev.rostekus.yuvomi.data.net

import okhttp3.Interceptor
import okhttp3.Response

class CustomHeadersInterceptor(
    private val originProvider: () -> String?,
    private val headersProvider: () -> List<CustomHeader>
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val configuredOrigin = originProvider()
        if (!OriginUtils.matchesOrigin(request.url, configuredOrigin)) {
            return chain.proceed(request)
        }

        val customHeaders = headersProvider()
        if (customHeaders.isEmpty()) {
            return chain.proceed(request)
        }

        val builder = request.newBuilder()
        for (header in customHeaders) {
            val name = header.name.trim()
            if (name.isEmpty() || HeaderRules.isReserved(name)) continue
            builder.header(name, header.value)
        }
        return chain.proceed(builder.build())
    }
}

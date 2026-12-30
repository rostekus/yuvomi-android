package dev.rostekus.yuvomi

import dev.rostekus.yuvomi.data.net.AppError
import dev.rostekus.yuvomi.data.net.AuthInterceptor
import dev.rostekus.yuvomi.data.net.CustomHeader
import dev.rostekus.yuvomi.data.net.CustomHeadersInterceptor
import dev.rostekus.yuvomi.data.net.ErrorMapper
import dev.rostekus.yuvomi.data.net.HeaderRules
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class InterceptorsAndErrorTest {

    @Test
    fun `reserved header names are rejected case-insensitively`() {
        val reserved = listOf("Authorization", "cookie", "HOST", "Content-Type", "x-csrf-token")
        for (name in reserved) {
            val error = HeaderRules.validateHeaders(listOf(CustomHeader(name, "val")))
            assertNotNull("Expected rejection for $name", error)
        }
        assertNull(HeaderRules.validateHeaders(listOf(CustomHeader("CF-Access-Client-Id", "abc"))))
    }

    @Test
    fun `custom headers are sent to configured origin only`() {
        val configuredServer = MockWebServer()
        val otherServer = MockWebServer()
        configuredServer.start()
        otherServer.start()
        try {
            configuredServer.enqueue(MockResponse(code = 200, body = "{}"))
            otherServer.enqueue(MockResponse(code = 200, body = "{}"))

            val origin = "http://${configuredServer.hostName}:${configuredServer.port}"
            val client = OkHttpClient.Builder()
                .followRedirects(false)
                .addInterceptor(
                    CustomHeadersInterceptor(
                        originProvider = { origin },
                        headersProvider = {
                            listOf(
                                CustomHeader("CF-Access-Client-Id", "id-123"),
                                CustomHeader("Authorization", "should-be-ignored")
                            )
                        }
                    )
                )
                .build()

            client.newCall(Request.Builder().url("$origin/api/v1/version").build()).execute().close()
            val req1 = configuredServer.takeRequest()
            assertEquals("id-123", req1.headers["CF-Access-Client-Id"])
            assertNull(req1.headers["Authorization"])

            val otherUrl = "http://${otherServer.hostName}:${otherServer.port}/api/v1/version"
            client.newCall(Request.Builder().url(otherUrl).build()).execute().close()
            val req2 = otherServer.takeRequest()
            assertNull(req2.headers["CF-Access-Client-Id"])
        } finally {
            configuredServer.close()
            otherServer.close()
        }
    }

    @Test
    fun `302 and html responses map to cloudflare error`() {
        val redirectErr = ErrorMapper.fromOkHttpResponse(302, null, null)
        assertTrue(redirectErr is AppError.CloudflareBlocked)
        assertEquals("Blocked by Cloudflare Access, check headers", redirectErr.message)

        val htmlErr = ErrorMapper.fromOkHttpResponse(200, "text/html; charset=utf-8", "<html>Login</html>")
        assertTrue(htmlErr is AppError.CloudflareBlocked)
        assertEquals("Blocked by Cloudflare Access, check headers", htmlErr.message)
    }

    @Test
    fun `401 on configured origin triggers unauthorized callback`() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse(code = 401, body = """{"error":"Unauthorized"}"""))
            val origin = "http://${server.hostName}:${server.port}"
            val cleared = AtomicBoolean(false)

            val client = OkHttpClient.Builder()
                .addInterceptor(
                    AuthInterceptor(
                        originProvider = { origin },
                        tokenProvider = { "tok-123" },
                        onUnauthorized = { cleared.set(true) }
                    )
                )
                .build()

            val resp = client.newCall(Request.Builder().url("$origin/api/v1/shopping").build()).execute()
            resp.close()
            assertTrue(cleared.get())
        } finally {
            server.close()
        }
    }
}

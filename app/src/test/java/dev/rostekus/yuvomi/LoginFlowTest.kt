package dev.rostekus.yuvomi

import dev.rostekus.yuvomi.data.net.ApiClient
import dev.rostekus.yuvomi.data.net.AppError
import dev.rostekus.yuvomi.data.net.DeviceCreateRequestDto
import dev.rostekus.yuvomi.data.net.DeviceCreateResponseDto
import dev.rostekus.yuvomi.data.net.ErrorMapper
import dev.rostekus.yuvomi.data.net.LoginRequestDto
import dev.rostekus.yuvomi.data.net.LoginResponseDto
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Headers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginFlowTest {

    @Test
    fun `login success exchanges cookie and csrf for device credential then logs out`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val origin = "http://${server.hostName}:${server.port}"
            server.enqueue(
                MockResponse(
                    code = 200,
                    headers = Headers.headersOf("Set-Cookie", "yuvomi_sid=abc; Path=/; HttpOnly"),
                    body = """{"user":{"id":1,"username":"alex","display_name":"Alex"},"csrfToken":"csrf-123"}"""
                )
            )
            server.enqueue(
                MockResponse(
                    code = 201,
                    body = """{"data":{"id":5,"name":"Pixel","platform":"android","created_at":"2026-01-01T00:00:00Z","current":true},"credential":"dev-secret-token"}"""
                )
            )
            server.enqueue(MockResponse(code = 200, body = """{"ok":true}"""))

            val apiClient = ApiClient(
                originProvider = { origin },
                headersProvider = { emptyList() },
                tokenProvider = { null },
                onUnauthorized = {}
            )
            val api = apiClient.apiFor(origin)

            val loginResp = api.login(LoginRequestDto("alex", "secret"))
            assertTrue(loginResp.isSuccessful)
            val parsedLogin = apiClient.json.decodeFromString<LoginResponseDto>(loginResp.body()!!.string())
            assertEquals("csrf-123", parsedLogin.csrfToken)

            val deviceResp = api.createDevice(
                parsedLogin.csrfToken!!,
                DeviceCreateRequestDto("Pixel", "android", "uuid-1")
            )
            assertTrue(deviceResp.isSuccessful)
            val parsedDevice = apiClient.json.decodeFromString<DeviceCreateResponseDto>(deviceResp.body()!!.string())
            assertEquals("dev-secret-token", parsedDevice.credential)

            val logoutResp = api.logout(parsedLogin.csrfToken!!)
            assertTrue(logoutResp.isSuccessful)

            server.takeRequest() // login
            val deviceReq = server.takeRequest()
            assertEquals("csrf-123", deviceReq.headers["X-CSRF-Token"])
            assertTrue(deviceReq.headers["Cookie"]?.contains("yuvomi_sid=abc") == true)
        } finally {
            server.close()
        }
    }

    @Test
    fun `bad password returns 401 unauthorized`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val origin = "http://${server.hostName}:${server.port}"
            server.enqueue(MockResponse(code = 401, body = """{"error":"Invalid username or password"}"""))

            val apiClient = ApiClient({ origin }, { emptyList() }, { null }, {})
            val resp = apiClient.apiFor(origin).login(LoginRequestDto("alex", "wrong"))
            val err = ErrorMapper.fromResponse(resp)
            assertTrue(err is AppError.Unauthorized)
            assertEquals("Invalid username or password", err.message)
        } finally {
            server.close()
        }
    }

    @Test
    fun `twoFactorRequired response is detected`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val origin = "http://${server.hostName}:${server.port}"
            server.enqueue(MockResponse(code = 200, body = """{"twoFactorRequired":true,"recoveryAvailable":true}"""))

            val apiClient = ApiClient({ origin }, { emptyList() }, { null }, {})
            val resp = apiClient.apiFor(origin).login(LoginRequestDto("alex", "pass"))
            val parsed = apiClient.json.decodeFromString<LoginResponseDto>(resp.body()!!.string())
            assertEquals(true, parsed.twoFactorRequired)
        } finally {
            server.close()
        }
    }

    @Test
    fun `device creation failure maps server error`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val origin = "http://${server.hostName}:${server.port}"
            server.enqueue(MockResponse(code = 400, body = """{"error":"Invalid device_id"}"""))

            val apiClient = ApiClient({ origin }, { emptyList() }, { null }, {})
            val resp = apiClient.apiFor(origin).createDevice(
                "csrf-1",
                DeviceCreateRequestDto("Pixel", "android", "bad")
            )
            val err = ErrorMapper.fromResponse(resp)
            assertTrue(err is AppError.Server)
            assertEquals("Invalid device_id", err.message)
        } finally {
            server.close()
        }
    }
}

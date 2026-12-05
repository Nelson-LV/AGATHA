package com.hivend.agatha.data.remote.auth

import com.hivend.agatha.data.remote.ApiError
import com.hivend.agatha.data.remote.ApiResult
import com.hivend.agatha.data.remote.NetworkModule
import com.hivend.agatha.data.remote.apiCall
import com.hivend.agatha.data.remote.isRetryable
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/** La key de la app en el cliente compartido y la reacción a 401/403 (MOBILE_AUTH_GUIDE.md). */
class ApiKeyInterceptorTest {

    private val json = NetworkModule.provideJson()
    private val server = MockWebServer()
    private val loggedErrors = mutableListOf<String>()
    private val monitor = ApiAccessMonitor { loggedErrors += it }

    @Before
    fun startServer() = server.start()

    @After
    fun stopServer() = server.close()

    private fun api(apiKey: String): AuthApi = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .client(NetworkModule.provideOkHttpClient(ApiKeyInterceptor(apiKey, monitor)))
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create()

    private fun ok() = MockResponse.Builder().code(200).body("""{"principal":"mobile"}""").build()

    private fun error(code: Int, name: String) =
        MockResponse.Builder().code(code).body("""{"code":"$name","message":"x"}""").build()

    @Test
    fun `every request carries the build key as is`() = runBlocking {
        server.enqueue(ok())
        val result = apiCall(json) { api(KEY).me() }

        assertEquals(ApiResult.Success(AuthPrincipalDto("mobile")), result)
        val request = server.takeRequest()
        assertEquals("/api/auth/me", request.url.encodedPath)
        assertEquals(KEY, request.headers[API_KEY_HEADER])
    }

    @Test
    fun `a build without key sends no header and still works`() = runBlocking {
        server.enqueue(ok())
        val result = apiCall(json) { api("").me() }

        assertTrue(result is ApiResult.Success)
        assertNull(server.takeRequest().headers[API_KEY_HEADER])
        assertFalse(monitor.updateRequired.value)
    }

    @Test
    fun `a 401 asks to update the app and is not retried`() = runBlocking {
        server.enqueue(error(401, "UNAUTHORIZED"))
        val result = apiCall(json) { api(KEY).me() }

        assertTrue(monitor.updateRequired.value)
        val failure = (result as ApiResult.Failure).error
        assertEquals(401, (failure as ApiError.Http).code)
        assertFalse(failure.isRetryable)
    }

    @Test
    fun `a later success clears the update notice`() = runBlocking {
        server.enqueue(error(401, "UNAUTHORIZED"))
        server.enqueue(ok())
        apiCall(json) { api(KEY).me() }
        apiCall(json) { api(KEY).me() }

        assertFalse(monitor.updateRequired.value)
    }

    @Test
    fun `a 403 is logged as an integration error without the key and is not retried`() = runBlocking {
        server.enqueue(error(403, "FORBIDDEN"))
        val result = apiCall(json) { api(KEY).me() }

        assertFalse(monitor.updateRequired.value)
        assertEquals(1, loggedErrors.size)
        assertTrue(loggedErrors.single().contains("/api/auth/me"))
        assertFalse(loggedErrors.single().contains(KEY))
        assertFalse(((result as ApiResult.Failure).error).isRetryable)
    }

    private companion object {
        // Ilustrativa: 43 caracteres con el formato de la guía, no es una key real.
        const val KEY = "test-key_0123456789abcdefghijklmnopqrstuvwx"
    }
}

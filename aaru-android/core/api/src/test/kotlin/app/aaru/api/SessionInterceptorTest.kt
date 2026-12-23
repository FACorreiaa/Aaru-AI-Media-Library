package app.aaru.api

import app.aaru.testing.ApiServerRule
import java.time.ZoneId
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class SessionInterceptorTest {
    @get:Rule
    val api = ApiServerRule()
    private val server get() = api.server
    private var token: String? = "first"
    private val rejected = mutableListOf<String>()
    private lateinit var http: OkHttpClient

    @Before
    fun start() {
        http =
            AaruClient.http(
                token = { token },
                onUnauthorized = { rejected += it },
                zone = { ZoneId.of("Europe/Lisbon") }
            )
    }

    private fun get(code: Int): Int {
        api.answer(code)
        return http.newCall(Request.Builder().url(server.url("/v1/me")).build()).execute().use { it.code }
    }

    @Test
    fun `sends the bearer token and the time zone`() {
        get(200)
        val request = server.takeRequest()
        assertEquals("Bearer first", request.headers["Authorization"])
        assertEquals("Europe/Lisbon", request.headers["X-Timezone"])
    }

    @Test
    fun `sends no authorization when signed out`() {
        token = null
        get(401)
        assertNull(server.takeRequest().headers["Authorization"])
        assertEquals(emptyList<String>(), rejected)
    }

    @Test
    fun `reports a rejected token once, and a new token again`() {
        assertEquals(401, get(401))
        get(401)
        assertEquals(listOf("first"), rejected)
        token = "second"
        get(401)
        assertEquals(listOf("first", "second"), rejected)
    }

    @Test
    fun `another status is not a rejection`() {
        get(403)
        get(500)
        assertEquals(emptyList<String>(), rejected)
    }
}

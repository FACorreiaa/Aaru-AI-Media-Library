package app.aaru.data.auth

import app.aaru.api.AaruClient
import app.aaru.api.generated.DefaultApi
import app.aaru.data.CallResult
import app.aaru.data.session.SessionManager
import app.aaru.data.session.SessionState
import app.aaru.data.session.TokenStore
import app.aaru.testing.ApiServerRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The real client against a server on this machine. */
class AuthRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private object NoStore : TokenStore {
        override suspend fun read(): String? = null

        override suspend fun save(token: String) = Unit

        override suspend fun clear() = Unit
    }

    private val session: SessionManager by lazy {
        SessionManager(NoStore, { api }, { emptySet() }, CoroutineScope(Dispatchers.Unconfined))
    }
    private val api: DefaultApi by lazy {
        AaruClient.api(server.url, AaruClient.http(server.url, { session.token }, { session.rejected(it) }))
    }
    private val auth by lazy { AuthRepository(api, session) }

    private fun sent() = server.server.takeRequest().body?.utf8()

    @Test
    fun `asks for a code, then the right one signs in`() = runBlocking {
        server.answer(202)
        server.answer(200, """{"token":"t1","userId":"$USER","expiresAt":"2027-03-01T00:00:00Z"}""")
        assertEquals(CallResult.Done(Unit), auth.sendCode("a@b.example"))
        assertEquals("""{"email":"a@b.example"}""", sent())
        assertEquals(CallResult.Done(Unit), auth.signIn("a@b.example", "123456"))
        assertEquals("""{"email":"a@b.example","code":"123456"}""", sent())
        assertEquals(SessionState.SignedIn, session.state.value)
        assertEquals("t1", session.token)
    }

    @Test
    fun `a wrong code gives the server's words, and is not an ended session`() = runBlocking {
        server.answer(401, """{"code":"unauthorized","message":"This code is wrong, expired, or already used."}""")
        assertEquals(
            CallResult.Refused("This code is wrong, expired, or already used."),
            auth.signIn("a@b.example", "000000")
        )
        assertEquals(SessionState.SignedOut(endedByServer = false), session.state.value)
    }

    @Test
    fun `an answer that cannot be read is a refusal without words`() = runBlocking {
        server.answer(502, "<html>Bad gateway</html>")
        assertEquals(CallResult.Refused(null), auth.sendCode("a@b.example"))
        server.answer(200, """{"token":"t1","userId":"$USER","expiresAt":"soon"}""")
        assertEquals(CallResult.Refused(null), auth.signIn("a@b.example", "123456"))
        server.answer(200, """{"token":"t1","userId":"someone","expiresAt":"2027-03-01T00:00:00Z"}""")
        assertEquals(CallResult.Refused(null), auth.signIn("a@b.example", "123456"))
        assertNull(session.token)
    }

    @Test
    fun `no connection says so`() = runBlocking {
        val url = server.url
        server.server.close()
        val alone = AuthRepository(AaruClient.api(url, AaruClient.http(url, { null }, { })), session)
        assertEquals(CallResult.Offline, alone.sendCode("a@b.example"))
    }

    private companion object {
        const val USER = "0193d1a4-7d2c-7c3e-9a55-1f6f0a2b3c4d"
    }
}

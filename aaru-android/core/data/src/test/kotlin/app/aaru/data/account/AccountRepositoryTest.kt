package app.aaru.data.account

import app.aaru.api.AaruClient
import app.aaru.api.generated.DefaultApi
import app.aaru.data.CallResult
import app.aaru.data.session.SessionManager
import app.aaru.data.session.SessionScoped
import app.aaru.data.session.SessionState
import app.aaru.data.session.TokenStore
import app.aaru.testing.ApiServerRule
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The real session and client against a server on this machine. */
class AccountRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private class MemoryStore(@Volatile var token: String?) : TokenStore {
        override suspend fun read() = token

        override suspend fun save(token: String) {
            this.token = token
        }

        override suspend fun clear() {
            token = null
        }
    }

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val store = MemoryStore("kept")
    private var resets = 0
    private val api: DefaultApi by lazy {
        AaruClient.api(server.url, AaruClient.http(server.url, session::token, session::rejected))
    }
    private val session: SessionManager =
        SessionManager(store, { api }, { setOf(SessionScoped { resets++ }) }, scope)
    private val account by lazy { AccountRepository(api, session, scope) }

    private fun assertStillSignedIn() {
        assertEquals(SessionState.SignedIn, session.state.value)
        assertEquals("kept", store.token)
        assertEquals(0, resets)
    }

    private fun assertForgotten() {
        assertEquals(SessionState.SignedOut(endedByServer = false), session.state.value)
        assertNull(store.token)
        assertEquals(1, resets)
    }

    @Test
    fun `signing out ends this session`() = runBlocking {
        server.answer(204)
        account.signOut()
        assertEquals("DELETE /v1/auth/session", server.server.takeRequest().run { "$method ${url.encodedPath}" })
        assertForgotten()
    }

    @Test
    fun `other devices are signed out, and this one is not`() = runBlocking {
        server.answer(204)
        assertEquals(CallResult.Done(Unit), account.signOutOthers())
        assertEquals("DELETE /v1/auth/sessions", server.server.takeRequest().run { "$method ${url.encodedPath}" })
        assertStillSignedIn()
    }

    @Test
    fun `a deleted account leaves nothing here, and its session is not asked to end again`() = runBlocking {
        server.answer(204)
        assertEquals(CallResult.Done(Deletion.Deleted), account.delete())
        assertEquals("DELETE /v1/me", server.server.takeRequest().run { "$method ${url.encodedPath}" })
        assertEquals(1, server.server.requestCount)
        assertForgotten()
    }

    @Test
    fun `an old session has to sign in again before it deletes the account`() = runBlocking {
        server.answer(403, """{"code":"reauth_required","message":"For your safety, sign in again."}""")
        assertEquals(CallResult.Done(Deletion.SignInAgain), account.delete())
        assertStillSignedIn()
    }

    @Test
    fun `an account that was not deleted is kept`() = runBlocking {
        server.answer(403, """{"code":"forbidden","message":"Not now."}""")
        assertEquals(CallResult.Refused("Not now."), account.delete())
        server.answer(500, "<html>")
        assertEquals(CallResult.Refused(null), account.delete())
        server.server.close()
        assertEquals(CallResult.Offline, account.delete())
        assertStillSignedIn()
    }

    @Test
    fun `leaving the page does not leave a deleted account signed in`() = runBlocking {
        server.server.enqueue(MockResponse.Builder().code(204).headersDelay(300, TimeUnit.MILLISECONDS).build())
        val page = launch(Dispatchers.IO) { account.delete() }
        server.server.takeRequest()
        page.cancelAndJoin()
        withTimeout(5_000) { session.state.first { it != SessionState.SignedIn } }
        assertEquals(SessionState.SignedOut(endedByServer = false), session.state.value)
    }
}

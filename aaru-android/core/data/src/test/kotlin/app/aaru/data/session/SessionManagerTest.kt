package app.aaru.data.session

import app.aaru.api.AaruClient
import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.MagicLinkVerifyRequest
import app.aaru.api.generated.models.Session
import app.aaru.testing.ApiServerRule
import java.security.ProviderException
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The real client against a server on this machine; only where the token rests is a stand-in. */
class SessionManagerTest {
    @get:Rule
    val server = ApiServerRule()

    /** [erasing] holds an erase back, as a slow disk would. */
    private class MemoryStore(@Volatile var token: String? = null, val erasing: Job? = null) : TokenStore {
        override suspend fun read() = token

        override suspend fun save(token: String) {
            this.token = token
        }

        override suspend fun clear() {
            erasing?.join()
            token = null
        }
    }

    private class Repository : SessionScoped {
        var resets = 0

        override fun reset() {
            resets++
        }
    }

    private inner class Fixture(stored: String? = null, erasing: Job? = null) {
        val store = MemoryStore(stored, erasing)
        val repositories = List(3) { Repository() }
        val resets get() = repositories.map { it.resets }
        val api: DefaultApi by lazy {
            AaruClient.api(server.url, AaruClient.http(server.url, manager::token, manager::rejected))
        }
        val manager = SessionManager(
            store = store,
            api = { api },
            scoped = { repositories.toSet() },
            scope = CoroutineScope(Dispatchers.Unconfined)
        )
    }

    private fun session(token: String) = Session(token, UUID.randomUUID(), OffsetDateTime.parse("2027-03-01T00:00:00Z"))

    @Test
    fun `signs in, gets a 401, and every repository resets once`() = runBlocking {
        val app = Fixture()
        assertEquals(SessionState.SignedOut(), app.manager.state.value)
        assertEquals("nothing is left of whoever was here", listOf(1, 1, 1), app.resets)

        server.answer(
            200,
            """{"token":"t1","userId":"${UUID.randomUUID()}","expiresAt":"2027-03-01T00:00:00Z"}"""
        )
        val answer = app.api.verifyMagicLink(MagicLinkVerifyRequest(email = "a@example.com", code = "123456"))
        app.manager.signIn(checkNotNull(answer.body()))
        assertEquals(SessionState.SignedIn, app.manager.state.value)
        assertEquals("t1", app.store.token)
        assertNull(server.server.takeRequest().headers["Authorization"])

        // Several requests are out with the token when the server refuses it.
        repeat(4) { server.answer(401, """{"code":"unauthorized","message":"Sign in again."}""") }
        List(4) { async(Dispatchers.IO) { app.api.getMe().code() } }.awaitAll()

        assertEquals(listOf(2, 2, 2), app.resets)
        assertEquals(SessionState.SignedOut(endedByServer = true), app.manager.state.value)
        assertNull(app.manager.token)
        withTimeout(5_000) { while (app.store.token != null) delay(10) }
    }

    @Test
    fun `a stored session opens signed in and is sent`() = runBlocking {
        val app = Fixture(stored = "kept")
        assertEquals(SessionState.SignedIn, app.manager.state.value)
        server.answer(500)
        app.api.getMe()
        assertEquals("Bearer kept", server.server.takeRequest().headers["Authorization"])
    }

    @Test
    fun `signing out tells the server and forgets everything here`() = runBlocking {
        val app = Fixture(stored = "kept")
        server.answer(204)
        app.manager.signOut()
        val asked = server.server.takeRequest()
        assertEquals("Bearer kept", asked.headers["Authorization"])
        assertEquals(listOf(1, 1, 1), app.resets)
        assertEquals(SessionState.SignedOut(), app.manager.state.value)
        assertNull(app.store.token)
    }

    @Test
    fun `signing out waits until the token is erased`() = runBlocking {
        val erasing = Job()
        val app = Fixture(stored = "kept", erasing = erasing)
        server.answer(204)
        val signingOut = launch(Dispatchers.IO) { app.manager.signOut() }
        withTimeout(5_000) { app.manager.state.first { it == SessionState.SignedOut() } }
        assertNull(withTimeoutOrNull(200) { signingOut.join() })
        erasing.complete()
        signingOut.join()
        assertNull(app.store.token)
    }

    @Test
    fun `signing out works offline, and with a session the server already ended`() = runBlocking {
        val offline = Fixture(stored = "kept")
        server.server.close()
        offline.manager.signOut()
        assertEquals(SessionState.SignedOut(), offline.manager.state.value)
        assertEquals(listOf(1, 1, 1), offline.resets)
    }

    @Test
    fun `the user signing out is never told the server did it`() = runBlocking {
        val app = Fixture(stored = "expired")
        server.answer(401)
        app.manager.signOut()
        assertEquals(SessionState.SignedOut(endedByServer = false), app.manager.state.value)
        assertEquals(listOf(1, 1, 1), app.resets)
    }

    @Test
    fun `a late refusal of the last session leaves the new one alone`() {
        val app = Fixture(stored = "old")
        app.manager.signIn(session("new"))
        app.manager.rejected("old")
        assertEquals(SessionState.SignedIn, app.manager.state.value)
        assertEquals("new", app.store.token)
        assertEquals(listOf(0, 0, 0), app.resets)
    }

    @Test
    fun `says it is loading until the store has answered`() = runBlocking {
        val gate = CompletableDeferred<String?>()
        val slow = object : TokenStore {
            override suspend fun read() = gate.await()

            override suspend fun save(token: String) = Unit

            override suspend fun clear() = Unit
        }
        val manager =
            SessionManager(slow, { error("not asked") }, { emptySet() }, CoroutineScope(Dispatchers.Unconfined))
        assertEquals(SessionState.Loading, manager.state.value)
        gate.complete(null)
        withTimeout(1_000) { manager.state.first { it == SessionState.SignedOut() } }
        Unit
    }

    /** Some phones' Keystores fail with errors of their own, which no signature names. */
    private object BrokenStore : TokenStore {
        override suspend fun read(): String? = throw ProviderException("Keystore")

        override suspend fun save(token: String): Unit = throw ProviderException("Keystore")

        override suspend fun clear(): Unit = throw ProviderException("Keystore")
    }

    private val crashes = CopyOnWriteArrayList<Throwable>()

    private fun manager(store: TokenStore, api: () -> DefaultApi) = SessionManager(
        store,
        api,
        { emptySet() },
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined + CoroutineExceptionHandler { _, e -> crashes += e })
    )

    @Test
    fun `a Keystore that fails means signing in again, not a crash`() = runBlocking {
        val manager = manager(BrokenStore) { error("not asked") }
        assertEquals(SessionState.SignedOut(), manager.state.value)
        manager.signIn(session("t1"))
        assertEquals(SessionState.SignedIn, manager.state.value)
        manager.rejected("t1")
        assertEquals(SessionState.SignedOut(endedByServer = true), manager.state.value)
        assertEquals(emptyList<Throwable>(), crashes)
    }

    @Test
    fun `signing out finishes here whatever goes wrong with the server`() = runBlocking {
        val store = MemoryStore("kept")
        val manager = manager(store) { error("an answer nobody expected") }
        manager.signOut()
        assertEquals(SessionState.SignedOut(), manager.state.value)
        assertNull(store.token)
        assertEquals(emptyList<Throwable>(), crashes)
    }
}

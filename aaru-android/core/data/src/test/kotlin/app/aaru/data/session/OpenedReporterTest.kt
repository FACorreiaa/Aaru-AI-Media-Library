package app.aaru.data.session

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import app.aaru.api.AaruClient
import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.Session
import app.aaru.api.generated.models.SportSettings
import app.aaru.data.CallResult
import app.aaru.data.sports.SportsHere
import app.aaru.testing.ApiServerRule
import app.aaru.testing.MainDispatcherRule
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class OpenedReporterTest {
    @get:Rule
    val server = ApiServerRule()

    @get:Rule
    val main = MainDispatcherRule()

    private class App : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private object NoStore : TokenStore {
        override suspend fun read(): String? = null

        override suspend fun save(token: String) = Unit

        override suspend fun clear() = Unit
    }

    /** Counts how often it is asked whether the server has Sports. */
    private class Here : SportsHere {
        var looks = 0
        override val setting = MutableStateFlow<SportSettings?>(null)

        override suspend fun look() = CallResult.Done(Unit).also { looks++ }

        override suspend fun watchIn(country: String?) = CallResult.Done(Unit)
    }

    private val sports = Here()
    private lateinit var api: DefaultApi
    private val session = SessionManager(NoStore, { api }, { emptySet() }, CoroutineScope(Dispatchers.Unconfined))
    private val app = App()

    /** A reply that came after the test would find no main thread, and the next test would fail for it. */
    @After
    fun stop() = runBlocking { app.lifecycleScope.coroutineContext.job.cancelAndJoin() }

    private fun start() {
        api = AaruClient.api(server.url, AaruClient.http(server.url, session::token, session::rejected))
        OpenedReporter(session, api, sports).start(app)
    }

    private fun signIn() =
        session.signIn(Session("t1", UUID.randomUUID(), OffsetDateTime.parse("2027-03-01T00:00:00Z")))

    private fun reported() = server.server.takeRequest(2, TimeUnit.SECONDS)?.target

    private fun nothingReported() = assertNull(server.server.takeRequest(200, TimeUnit.MILLISECONDS))

    @Test
    fun `each time the app comes to the front is one open, on Android`() {
        repeat(2) { server.answer(204) }
        start()
        signIn()
        nothingReported()
        app.lifecycle.currentState = Lifecycle.State.STARTED
        assertEquals("/v1/connections/mal/pull?client=android", reported())
        // A dialog over the app, and back.
        app.lifecycle.currentState = Lifecycle.State.RESUMED
        app.lifecycle.currentState = Lifecycle.State.STARTED
        nothingReported()
        assertEquals(1, sports.looks)
        app.lifecycle.currentState = Lifecycle.State.CREATED
        app.lifecycle.currentState = Lifecycle.State.STARTED
        assertEquals("/v1/connections/mal/pull?client=android", reported())
        assertEquals("the server may have Sports since", 2, sports.looks)
    }

    @Test
    fun `signed out there is nobody to count, until they sign in`() {
        server.answer(204)
        start()
        app.lifecycle.currentState = Lifecycle.State.STARTED
        nothingReported()
        assertEquals(0, sports.looks)
        signIn()
        assertEquals("/v1/connections/mal/pull?client=android", reported())
    }
}

package app.aaru.data.firstrun

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.testing.ApiServerRule
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The real client and a real store, against a server on this machine. */
class StandingRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val store by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { File(folder.root, "account.preferences_pb") }
    }

    /** The app as it opens: the store outlives it, its memory does not. */
    private fun app(patience: Duration = 5.seconds) = StandingRepository(
        AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })),
        store,
        scope
    ).also { it.patience = patience }

    @After
    fun stop() = scope.cancel()

    private fun me(rest: String = "") = server.answer(
        200,
        """{"userId":"438868CD-F89D-45E0-BA48-51E3CE9543DC","providers":["email"]$rest}"""
    )

    private fun asked() = server.server.takeRequest(5, TimeUnit.SECONDS)?.run { "$method ${url.encodedPath}" }

    private fun StandingRepository.until(met: (Standing) -> Boolean) =
        runBlocking { withTimeout(5_000) { standing.first(met) } }

    private fun StandingRepository.checked(): FirstRunStands {
        check()
        return until { it.firstRun != FirstRunStands.Checking }.firstRun
    }

    @Test
    fun `a new account has its first run to do, and AI sharing to answer`() {
        me(""","onboardingPending":true,"aiSharing":{"state":"unanswered"}""")
        val app = app()
        assertEquals(FirstRunStands.Pending, app.checked())
        assertEquals(AISharing.State.unanswered, app.standing.value.sharing)
        assertEquals("GET /v1/me", asked())
    }

    @Test
    fun `it is asked once, however often the app is drawn anew`() {
        me(""","onboardingPending":true""")
        val app = app()
        repeat(3) { app.check() }
        app.checked()
        app.check()
        assertEquals(1, server.server.requestCount)
    }

    @Test
    fun `a server that says nothing of a first run has none, and sharing is unanswered`() {
        me()
        val app = app()
        assertEquals(FirstRunStands.Done, app.checked())
        assertEquals(AISharing.State.unanswered, app.standing.value.sharing)
    }

    @Test
    fun `an account that is done opens at once from then on, and its answer is still read`() {
        me(""","onboardingPending":false""")
        app().checked()
        server.server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .headersDelay(500, TimeUnit.MILLISECONDS)
                .body(
                    """{"userId":"438868CD-F89D-45E0-BA48-51E3CE9543DC","providers":[],
                    "onboardingPending":true,"aiSharing":{"state":"allowed"}}"""
                ).build()
        )
        val again = app()
        assertEquals(FirstRunStands.Done, again.checked())
        assertNull(again.standing.value.sharing)
        assertEquals(FirstRunStands.Done, again.until { it.sharing == AISharing.State.allowed }.firstRun)
    }

    @Test
    fun `a check that fails opens the app, and is asked again the next time`() {
        server.answer(500, "<html>")
        assertEquals(FirstRunStands.Done, app().checked())
        me(""","onboardingPending":true""")
        assertEquals(FirstRunStands.Pending, app().checked())
    }

    @Test
    fun `a check that takes too long opens the app, and is asked again the next time`() {
        server.server.enqueue(MockResponse.Builder().code(200).headersDelay(4, TimeUnit.SECONDS).build())
        assertEquals(FirstRunStands.Done, app(patience = 200.milliseconds).checked())
        me(""","onboardingPending":true""")
        assertEquals(FirstRunStands.Pending, app().checked())
    }

    @Test
    fun `the end of the first run opens the app at once and is told once`() {
        me(""","onboardingPending":true""")
        server.server.enqueue(MockResponse.Builder().code(204).headersDelay(300, TimeUnit.MILLISECONDS).build())
        val app = app()
        app.checked()
        app.finish(skipped = true)
        assertEquals(FirstRunStands.Done, app.standing.value.firstRun)
        app.finish(skipped = false)
        asked()
        val told = server.server.takeRequest(5, TimeUnit.SECONDS)
        assertEquals("PUT /v1/me/onboarding", told?.run { "$method ${url.encodedPath}" })
        assertEquals("""{"skipped":true}""", told?.body?.utf8())
        assertNull(server.server.takeRequest(600, TimeUnit.MILLISECONDS))
    }

    @Test
    fun `a first run put off opens the app, before its check or after, and the server is not told`() {
        me(""","onboardingPending":true,"aiSharing":{"state":"unanswered"}""")
        val before = app()
        before.putOff()
        assertEquals(FirstRunStands.Done, before.checked())
        assertEquals(FirstRunStands.Done, before.until { it.sharing == AISharing.State.unanswered }.firstRun)
        me(""","onboardingPending":true""")
        val after = app()
        assertEquals("the next launch has it again", FirstRunStands.Pending, after.checked())
        after.putOff()
        assertEquals(FirstRunStands.Done, after.standing.value.firstRun)
        after.finish(skipped = true)
        repeat(2) { assertEquals("GET /v1/me", asked()) }
        assertNull(server.server.takeRequest(600, TimeUnit.MILLISECONDS))
        after.reset()
        me(""","onboardingPending":true""")
        assertEquals("the next account has its own", FirstRunStands.Pending, after.checked())
    }

    @Test
    fun `an end the server never heard of brings the first run back`() {
        me(""","onboardingPending":true""")
        server.answer(500)
        val app = app()
        app.checked()
        app.finish(skipped = true)
        repeat(2) { asked() }
        me(""","onboardingPending":true""")
        assertEquals(FirstRunStands.Pending, app().checked())
    }

    @Test
    fun `the next account is asked about for itself`() {
        me(""","onboardingPending":false,"aiSharing":{"state":"allowed"}""")
        val app = app()
        app.checked()
        app.reset()
        assertEquals(Standing(), app.standing.value)
        me(""","onboardingPending":true""")
        assertEquals(FirstRunStands.Pending, app.checked())
        me(""","onboardingPending":true""")
        assertEquals(FirstRunStands.Pending, app().checked())
    }

    @Test
    fun `an answer for the last account says nothing of the next`() {
        server.server.enqueue(
            MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json")
                .headersDelay(400, TimeUnit.MILLISECONDS)
                .body(
                    """{"userId":"438868CD-F89D-45E0-BA48-51E3CE9543DC","providers":[],
                    "onboardingPending":false,"aiSharing":{"state":"allowed"}}"""
                ).build()
        )
        val app = app()
        app.check()
        asked()
        app.reset()
        Thread.sleep(700)
        assertEquals(Standing(), app.standing.value)
        me(""","onboardingPending":true""")
        assertEquals(FirstRunStands.Pending, app.checked())
    }

    @Test
    fun `an answer to AI sharing holds once the server has it`() = runBlocking {
        val app = app()
        server.answer(200, """{"state":"declined","decidedAt":"2026-12-30T10:00:00Z"}""")
        assertEquals(CallResult.Done(Unit), app.answer(allowed = false))
        assertEquals(AISharing.State.declined, app.standing.value.sharing)
        val sent = server.server.takeRequest()
        assertEquals("PUT /v1/me/ai-sharing", "${sent.method} ${sent.url.encodedPath}")
        assertEquals("""{"allowed":false}""", sent.body?.utf8())
    }

    @Test
    fun `an answer that was not saved changes nothing`() = runBlocking {
        val app = app()
        server.answer(500, """{"code":"internal","message":"Not now."}""")
        assertEquals(CallResult.Refused("Not now."), app.answer(allowed = true))
        assertNull(app.standing.value.sharing)
    }

    @Test
    fun `another look brings an answer given elsewhere, and a failed one keeps the last`() = runBlocking {
        val app = app()
        me(""","aiSharing":{"state":"allowed"}""")
        assertEquals(CallResult.Done(Unit), app.look())
        assertEquals(AISharing.State.allowed, app.standing.value.sharing)
        server.answer(500, """{"code":"internal","message":"Not now."}""")
        assertEquals(CallResult.Refused("Not now."), app.look())
        assertEquals(AISharing.State.allowed, app.standing.value.sharing)
    }

    @Test
    fun `a look from before a no does not bring the yes back`() = runBlocking {
        val app = app()
        val gate = CountDownLatch(1)
        server.server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val looks = request.method == "GET"
                if (looks) gate.await(5, TimeUnit.SECONDS)
                val sharing = """{"state":"${if (looks) "allowed" else "declined"}"}"""
                val me = """{"userId":"438868CD-F89D-45E0-BA48-51E3CE9543DC","providers":[],"aiSharing":$sharing}"""
                return MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(if (looks) me else sharing)
                    .build()
            }
        }
        val look = launch(Dispatchers.Default) { app.look() }
        assertEquals("GET /v1/me", asked())
        app.answer(allowed = false)
        gate.countDown()
        look.join()
        assertEquals(AISharing.State.declined, app.standing.value.sharing)
    }

    @Test
    fun `an answer counts also when its screen was left before the server had it`() = runBlocking {
        val app = app()
        val gate = CountDownLatch(1)
        server.server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                gate.await(5, TimeUnit.SECONDS)
                return MockResponse.Builder()
                    .addHeader("Content-Type", "application/json")
                    .body("""{"state":"declined"}""")
                    .build()
            }
        }
        val screen = launch(Dispatchers.Default) { app.answer(allowed = false) }
        assertEquals("PUT /v1/me/ai-sharing", asked())
        screen.cancelAndJoin()
        gate.countDown()
        assertEquals(AISharing.State.declined, app.until { it.sharing != null }.sharing)
    }

    @Test
    fun `a refusal means the answer changed elsewhere, so it is asked for again`() {
        me(""","onboardingPending":false,"aiSharing":{"state":"allowed"}""")
        val app = app()
        app.checked()
        app.until { it.sharing == AISharing.State.allowed }
        app.refused()
        assertEquals(AISharing.State.unanswered, app.standing.value.sharing)
        server.answer(200, """{"state":"declined"}""")
        runBlocking { app.answer(false) }
        app.refused()
        assertEquals("a no stays a no", AISharing.State.declined, app.standing.value.sharing)
    }
}

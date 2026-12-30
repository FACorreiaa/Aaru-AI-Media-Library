package app.aaru.data.requests

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.testing.ApiServerRule
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client, against the answers the Go server gave (`src/test/resources/request*.json`). */
@RunWith(RobolectricTestRunner::class)
class RequestRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    /** What each call answers, and what was asked. One in [held] waits to be let go. */
    private inner class Answers : Dispatcher() {
        val asked = CopyOnWriteArrayList<String>()
        val by = mutableMapOf<String, MockResponse>()
        val held = mutableMapOf<String, CountDownLatch>()

        override fun dispatch(request: RecordedRequest): MockResponse {
            val what = "${request.method} ${request.url.encodedPath}"
            // Taken before it is held: what the server knew when it was asked.
            val answer = by[what] ?: refused
            asked += what
            held[what]?.await()
            return answer
        }
    }

    private val refused = json("""{"code":"not_found","message":"No such plan."}""", code = 404)
    private val tooLate = json("""{"code":"plan_stale","message":"Your library changed."}""", code = 409)
    private val noAnswer = MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
    private val answers = Answers()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val requests by lazy {
        val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        val shelf = SyncedShelf(api, LibraryCache(database.library()), scope)
        RequestRepository(api, ShelfWrites(shelf, scope), shelf, scope)
    }

    private val berserk = UUID.fromString("c9654c65-157c-4b31-baf5-2bda60179d80")
    private val vagabond = UUID.fromString("ab3cce88-85d3-4576-a1da-86adefad037c")
    private val action = UUID.fromString("4c2f04a5-b473-40c1-943a-620564fff5d5")
    private val approved = file("request-approved")
    private val stale = file("request-stale")

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name.json")).readText()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Before
    fun answer() {
        server.server.dispatcher = answers
        answers.by["GET /v1/plans"] = json(file("requests"))
        answers.by["POST /v1/plans/$vagabond/approve"] = json(approved)
    }

    @After
    fun close() = database.close()

    private fun test(body: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, body) }

    private suspend fun shown() = requests.all.first().map { it.id to it.status }

    private fun CallResult<AgentPlan>.status() = (this as CallResult.Done).value.status

    @Test
    fun `they come once asked for, and a failure keeps them`() = test {
        assertEquals(emptyList<AgentPlan>(), requests.all.first())
        requests.refresh()
        val both = listOf(berserk to Status.pending, vagabond to Status.pending)
        assertEquals(both, shown())
        answers.by["GET /v1/plans"] = refused
        requests.refresh()
        assertEquals(both, shown())
    }

    @Test
    fun `an approved one says so until the next look, and the library catches up`() = test {
        requests.refresh()
        assertEquals(Status.applied, requests.answer(vagabond, approved = true).status())
        assertEquals(listOf(berserk to Status.pending, vagabond to Status.applied), shown())
        while ("GET /v1/library/sync" !in answers.asked) delay(10)
        answers.by["GET /v1/plans"] = json("""{"items":[]}""")
        requests.refresh()
        assertEquals(emptyList<Any>(), shown())
    }

    @Test
    fun `one that was refused says so, and leaves the library alone`() = test {
        requests.refresh()
        answers.by["POST /v1/plans/$berserk/deny"] = json(stale.replace("\"stale\"", "\"denied\""))
        assertEquals(Status.denied, requests.answer(berserk, approved = false).status())
        assertEquals(berserk to Status.denied, shown().first())
        assertFalse("GET /v1/library/sync" in answers.asked)
    }

    @Test
    fun `one that ran out or was answered elsewhere says what became of it`() = test {
        requests.refresh()
        answers.by["POST /v1/plans/$berserk/approve"] = tooLate
        answers.by["GET /v1/plans/$berserk"] = json(stale)
        assertEquals(Status.stale, requests.answer(berserk, approved = true).status())
        assertEquals(berserk to Status.stale, shown().first())
    }

    @Test
    fun `an approval whose answer was lost still counts, and one that never arrived does not`() = test {
        requests.refresh()
        answers.by["POST /v1/plans/$vagabond/approve"] = noAnswer
        assertEquals(CallResult.Offline, requests.answer(vagabond, approved = true))
        val plan = approved.substringAfter("\"plan\": ").trimEnd().removeSuffix("}")
        answers.by["GET /v1/plans/$vagabond"] = json(plan)
        assertEquals(Status.applied, requests.answer(vagabond, approved = true).status())
    }

    @Test
    fun `a no that nothing explains leaves it waiting`() = test {
        requests.refresh()
        answers.by["POST /v1/plans/$vagabond/approve"] = json("""{"code":"internal","message":"Try later."}""", 500)
        answers.by["GET /v1/plans/$vagabond"] = json(stale.replace("\"stale\"", "\"pending\""))
        assertEquals(CallResult.Refused("Try later."), requests.answer(vagabond, approved = true))
        assertEquals(vagabond to Status.pending, shown().last())
    }

    @Test
    fun `a look from before the answer does not bring the question back`() = test {
        requests.refresh()
        val gate = CountDownLatch(1)
        answers.held["GET /v1/plans"] = gate
        val before = answers.asked.size
        val look = launch(Dispatchers.Default) { requests.refresh() }
        while (answers.asked.size == before) delay(10)
        requests.answer(vagabond, approved = true)
        gate.countDown()
        look.join()
        assertEquals(listOf(berserk to Status.pending, vagabond to Status.applied), shown())
    }

    @Test
    fun `one taken back no longer says that it was applied`() = test {
        requests.refresh()
        requests.answer(vagabond, approved = true)
        requests.undone(action)
        assertEquals(listOf(berserk to Status.pending), shown())
    }

    @Test
    fun `nothing of it is left for whoever signs in next`() = test {
        requests.refresh()
        val gate = CountDownLatch(1)
        answers.held["GET /v1/plans"] = gate
        val before = answers.asked.size
        val look = launch(Dispatchers.Default) { requests.refresh() }
        while (answers.asked.size == before) delay(10)
        requests.reset()
        gate.countDown()
        look.join()
        assertEquals(emptyList<Any>(), shown())
    }
}

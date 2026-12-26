package app.aaru.data.lists

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client, against the answers the Go server gave (`src/test/resources/list*.json`). */
@RunWith(RobolectricTestRunner::class)
class ListRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    /** What each call answers, as "GET /v1/lists", and what was asked. One in [held] waits to be let go. */
    private inner class Answers : Dispatcher() {
        val asked = CopyOnWriteArrayList<RecordedRequest>()
        val by = mutableMapOf<String, MockResponse>()
        val held = mutableMapOf<String, CountDownLatch>()

        override fun dispatch(request: RecordedRequest): MockResponse {
            asked += request
            val what = request.what
            val answer = by[what] ?: refused
            held[what]?.await()
            return answer
        }

        fun count(what: String) = asked.count { it.what == what }
    }

    private val RecordedRequest.what get() = "$method ${url.encodedPath}"
    private val answers = Answers()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lists by lazy {
        val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        ListRepository(api, ShelfWrites(SyncedShelf(api, LibraryCache(database.library()), scope), scope))
    }
    private val pages: ListPages by lazy { lists.Pages() }

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name.json")).readText()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    private val refused = json("""{"code":"not_found","message":"No such list."}""", code = 404)
    private val index = file("lists")
    private val friday = file("list")
    private val roadmap = file("list-roadmap")
    private val fridayId = idOf(friday)
    private val roadmapId = idOf(roadmap)

    /** The list's own id is the first at its level of the file. */
    private fun idOf(file: String) =
        UUID.fromString(checkNotNull(Regex("""\n  "id": "([^"]+)"""").find(file)).groupValues[1])

    private fun path(id: UUID) = "/v1/lists/$id"

    @Before
    fun answer() {
        server.server.dispatcher = answers
        answers.by["GET /v1/lists"] = json(index)
        answers.by["GET ${path(fridayId)}"] = json(friday)
        answers.by["GET ${path(roadmapId)}"] = json(roadmap)
    }

    @After
    fun close() = database.close()

    private fun test(body: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, body) }

    private suspend fun lines() = lists.index.first().lists?.map { "${it.name} ${it.itemCount}" }

    private suspend fun titles() = pages.list(fridayId).first()?.items?.map { it.title.title }

    private suspend fun titled(title: String): UUID =
        checkNotNull(pages.list(fridayId).first()).items.first { it.title.title == title }.title.id

    /** The list by another name. */
    private fun friday(name: String = "Friday nights") = json(friday.replace("Friday nights", name))

    @Test
    fun `the lists come once asked for, and a failure keeps what was there`() = test {
        assertNull(lines())
        lists.refresh()
        assertEquals(listOf("Hickman’s Marvel, in order 7", "Friday nights 6", "Book club 0"), lines())
        answers.by["GET /v1/lists"] = refused
        lists.refresh()
        val now = lists.index.first()
        assertEquals(CallResult.Refused("No such list."), now.problem)
        assertEquals(3, now.lists?.size)
        assertEquals(false, now.loading)
    }

    @Test
    fun `a roadmap list comes with its steps`() = test {
        val list = (pages.read(roadmapId) as CallResult.Done).value
        assertEquals(listOf("The Fantastic Four", "Avengers", "The end"), list.roadmap?.steps?.map { it.heading })
        assertEquals(listOf("Infinity (#1-6)", "Avengers: Time Runs Out"), list.roadmap?.steps?.get(1)?.missing)
        assertEquals(list, pages.list(roadmapId).first())
    }

    @Test
    fun `a new name shows in the index and on the list`() = test {
        lists.refresh()
        pages.read(fridayId)
        answers.by["PATCH ${path(fridayId)}"] = friday("Saturdays")
        lists.rename(fridayId, " Saturdays ")
        assertEquals("""{"name":"Saturdays"}""", answers.asked.last().body?.utf8())
        assertEquals("Saturdays 6", lines()?.get(1))
        assertEquals("Saturdays", pages.list(fridayId).first()?.name)
    }

    @Test
    fun `a new list comes last, where the server puts it`() = test {
        lists.refresh()
        answers.by["POST /v1/lists"] =
            json(friday.replace("$fridayId".uppercase(), "${UUID(0, 9)}").replace("Friday nights", "New"))
        lists.create("New")
        assertEquals("New 6", lines()?.last())
        assertEquals(4, lines()?.size)
    }

    @Test
    fun `a deleted list is gone at once, and back when it is refused`() = test {
        lists.refresh()
        val saved = CountDownLatch(1)
        answers.held["DELETE ${path(fridayId)}"] = saved
        val delete = async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { lists.delete(fridayId) }
        assertEquals(2, lines()?.size)
        saved.countDown()
        assertEquals(CallResult.Refused("No such list."), delete.await())
        assertEquals(3, lines()?.size)
        answers.by["DELETE ${path(fridayId)}"] = MockResponse.Builder().code(204).build()
        assertEquals(CallResult.Done(Unit), lists.delete(fridayId))
        assertEquals(listOf("Hickman’s Marvel, in order 7", "Book club 0"), lines())
    }

    @Test
    fun `a move shows at once and sends every title, each from the one before it`() = test {
        pages.read(fridayId)
        val before = checkNotNull(titles())
        assertEquals(listOf("Severance", "Arrival", "Slow Horses", "In Rainbows", "The Wire", "Dune"), before)
        val order = "PUT ${path(fridayId)}/order"
        val saved = CountDownLatch(1)
        answers.held[order] = saved
        val (dune, wire, severance) = listOf("Dune", "The Wire", "Severance").map { titled(it) }
        val first = async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { pages.move(fridayId, dune, severance) }
        val second =
            async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { pages.move(fridayId, wire, before = null) }
        val wanted = listOf("Dune", "Severance", "Arrival", "Slow Horses", "In Rainbows", "The Wire")
        assertEquals(wanted, titles())
        saved.countDown()
        first.await()
        second.await()
        val sent = answers.asked.filter { it.what == order }
        assertEquals(2, sent.size)
        sent.forEach { assertEquals(6, Regex("[0-9a-fA-F-]{36}").findAll(it.body?.utf8().orEmpty()).count()) }
    }

    @Test
    fun `a change that is refused goes back, and the list is read again`() = test {
        pages.read(fridayId)
        val before = titles()
        val gone = titled("Arrival")
        assertEquals(CallResult.Refused("No such list."), pages.remove(fridayId, gone))
        assertEquals(before, titles())
        assertEquals(2, answers.count("GET ${path(fridayId)}"))
    }

    @Test
    fun `a read that began before a write ended is made again`() = test {
        pages.read(fridayId)
        val old = CountDownLatch(1)
        answers.held["GET ${path(fridayId)}"] = old
        val read = async(Dispatchers.Default) { pages.read(fridayId) }
        while (answers.count("GET ${path(fridayId)}") < 2) delay(5)
        answers.by["PATCH ${path(fridayId)}"] = friday("Saturdays")
        lists.rename(fridayId, "Saturdays")
        answers.by["GET ${path(fridayId)}"] = friday("Saturdays")
        old.countDown()
        read.await()
        assertEquals(3, answers.count("GET ${path(fridayId)}"))
        assertEquals("Saturdays", pages.list(fridayId).first()?.name)
    }

    @Test
    fun `the lists that hold a title are found by reading those with any`() = test {
        val dune = MediaRef(MediaType.movie, ids = ExternalIds(tmdb = "438631"))
        assertEquals(CallResult.Done(setOf(fridayId)), lists.holding(dune))
        assertEquals("not the empty one", 3, answers.asked.size)
        answers.by["GET ${path(roadmapId)}"] = refused
        assertTrue(lists.holding(dune) is CallResult.Refused)
    }

    @Test
    fun `nothing of one user's is left for the next, nor comes in late`() = test {
        lists.refresh()
        val old = CountDownLatch(1)
        answers.held["GET ${path(fridayId)}"] = old
        val read = async(Dispatchers.Default) { pages.read(fridayId) }
        while (answers.count("GET ${path(fridayId)}") < 1) delay(5)
        lists.reset()
        old.countDown()
        read.await()
        assertEquals(ListsIndex(), lists.index.first())
        assertNull(pages.list(fridayId).first())
    }
}

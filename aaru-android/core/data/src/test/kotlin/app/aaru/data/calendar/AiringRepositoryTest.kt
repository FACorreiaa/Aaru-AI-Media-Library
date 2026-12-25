package app.aaru.data.calendar

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.title.TitleRepository
import app.aaru.rules.DaySpan
import app.aaru.rules.monthGrid
import app.aaru.testing.ApiServerRule
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client, against the answers the Go server gave Home (`src/test/resources/home-calendar.json`). */
@RunWith(RobolectricTestRunner::class)
class AiringRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    /** What each path answers, and what it was asked. An answer in [held] waits to be let go. */
    private inner class Answers : Dispatcher() {
        val asked = CopyOnWriteArrayList<RecordedRequest>()
        val by = mutableMapOf(CALENDAR to json(file("home-calendar")), SYNC to json(file("library-sync")))
        var write = json(file("title-item"))
        val held = mutableMapOf<String, CountDownLatch>()

        override fun dispatch(request: RecordedRequest): MockResponse {
            asked += request
            val path = request.url.encodedPath
            val answer = by[path] ?: write
            held[if (path in by) path else WRITE]?.await()
            return answer
        }

        val calendars get() = asked.filter { it.url.encodedPath == CALENDAR }
    }

    private val answers = Answers()
    private var now = Instant.parse("2026-12-24T15:00:00Z")
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("America/New_York")
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val api by lazy { AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })) }
    private val shelf by lazy { SyncedShelf(api, LibraryCache(database.library()), scope) }
    private val calendar: AiringCalendar by lazy {
        val writes = ShelfWrites(shelf, scope)
        AiringRepository(api, TitleRepository(api, writes), shelf, writes, clock)
    }
    private val week = DaySpan(LocalDate.parse("2026-12-21"), LocalDate.parse("2026-12-27"))

    @Before
    fun answer() {
        server.server.dispatcher = answers
    }

    @After
    fun close() = database.close()

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name.json")).readText()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    private val refused = json("""{"code":"unavailable","message":"Not now."}""", code = 503)

    private fun test(body: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, body) }

    private suspend fun shown() = calendar.airings.first()

    private suspend fun ticks() = shown().entries.associate { it.number to it.watched }

    @Test
    fun `days are asked for once, and a longer month in two parts that count as one`() = test {
        calendar.read(week)
        assertEquals(listOf(5, 6), shown().entries.map { it.number })
        assertTrue(shown().covers(week))
        assertFalse(shown().loading)
        calendar.read(week.copy(last = week.first))
        val url = answers.calendars.single().url
        assertEquals("2026-12-20T00:00:00Z", url.queryParameter("from"))
        assertEquals("2026-12-29T00:00:00Z", url.queryParameter("to"))
        calendar.read(monthGrid(YearMonth.parse("2026-08")))
        assertEquals(3, answers.calendars.size)
        assertEquals("the same episode twice is one", listOf(5, 6), shown().entries.map { it.number })
        assertFalse("what was there before is not this", shown().covers(week))
    }

    @Test
    fun `what did not come leaves what was there, and never says it covers more`() = test {
        calendar.read(week)
        answers.by[CALENDAR] = refused
        val later = DaySpan(week.last.plusDays(1), week.last.plusDays(7))
        calendar.read(later)
        assertEquals(CallResult.Refused("Not now."), shown().problem)
        assertEquals(2, shown().entries.size)
        assertFalse(shown().covers(later))
        answers.by[CALENDAR] = json(file("home-calendar"))
        calendar.read(week)
        assertNull("it was asked again, though it was all there", shown().problem)
        assertEquals(3, answers.calendars.size)
    }

    @Test
    fun `it is read again when asked, after a while, and when the library changed elsewhere`() = test {
        calendar.read(week)
        calendar.read(week, asked = true)
        assertEquals(2, answers.calendars.size)
        now += Duration.ofMinutes(16)
        calendar.read(week)
        assertEquals(3, answers.calendars.size)
        shelf.sync()
        answers.by[SYNC] = json(file("library-sync-later"))
        shelf.sync()
        calendar.read(week)
        assertEquals(4, answers.calendars.size)
    }

    @Test
    fun `a mark shows at once, is sent for the first watch, and is no reason to read again`() = test {
        calendar.read(week)
        val saved = CountDownLatch(1).also { answers.held[WRITE] = it }
        val entry = shown().entries.first()
        val mark = async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { calendar.mark(entry, watched = true) }
        assertEquals(mapOf(5 to true, 6 to false), ticks())
        saved.countDown()
        assertTrue(mark.await() is CallResult.Done)
        val sent = answers.asked.last()
        assertEquals("PUT", sent.method)
        assertTrue(sent.url.encodedPath, sent.url.encodedPath.endsWith("/episodes/3/5"))
        assertEquals("""{"watched":true}""", sent.body?.utf8())
        calendar.read(week)
        assertEquals(mapOf(5 to true, 6 to false), ticks())
        assertEquals(1, answers.calendars.size)
    }

    @Test
    fun `a mark that was refused goes back`() = test {
        calendar.read(week)
        answers.write = refused
        val result = calendar.mark(shown().entries.first(), watched = true)
        assertEquals(CallResult.Refused("Not now."), result)
        assertEquals(mapOf(5 to false, 6 to false), ticks())
    }

    @Test
    fun `an answer that is older than a mark does not take it back`() = test {
        calendar.read(week)
        val entry = shown().entries.first()
        val old = CountDownLatch(1).also { answers.held[CALENDAR] = it }
        val read = launch(Dispatchers.Default) { calendar.read(week, asked = true) }
        while (answers.calendars.size < 2) delay(5)
        calendar.mark(entry, watched = true)
        answers.by[CALENDAR] = json(file("home-calendar").replaceFirst("\"watched\": false", "\"watched\": true"))
        old.countDown()
        read.join()
        assertEquals("it asked once more", 3, answers.calendars.size)
        assertEquals(mapOf(5 to true, 6 to false), ticks())
    }

    private companion object {
        const val CALENDAR = "/v1/calendar"
        const val SYNC = "/v1/library/sync"
        const val WRITE = "write"
    }
}

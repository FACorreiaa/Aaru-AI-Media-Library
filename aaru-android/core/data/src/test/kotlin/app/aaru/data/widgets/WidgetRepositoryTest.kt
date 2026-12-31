package app.aaru.data.widgets

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.AaruJson
import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.BadgeOrigin
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.LibrarySync
import app.aaru.api.generated.models.Progress
import app.aaru.api.generated.models.ProgressUnseen
import app.aaru.api.generated.models.StreakDayState
import app.aaru.api.generated.models.StreakState
import app.aaru.api.generated.models.UpNext
import app.aaru.data.home.HomeCache
import app.aaru.data.home.HomeFeed
import app.aaru.data.home.HomeRepository
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.LibraryRepository
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.session.SessionManager
import app.aaru.data.session.TokenStore
import app.aaru.data.title.TitleRepository
import app.aaru.testing.ApiServerRule
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client, database and session, against answers the Go server gave. No screen is ever open. */
@RunWith(RobolectricTestRunner::class)
class WidgetRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    private class Answers(val by: MutableMap<String, MockResponse>) : Dispatcher() {
        val asked = CopyOnWriteArrayList<RecordedRequest>()

        override fun dispatch(request: RecordedRequest): MockResponse {
            asked += request
            return by[request.url.encodedPath] ?: MockResponse(code = 500)
        }

        fun count(path: String) = asked.count { it.url.encodedPath == path }
    }

    private val streak = StreakState(3, 9, true, listOf(StreakDayState(LocalDate.parse("2026-12-24"), true)))

    private val answers = Answers(
        mutableMapOf(
            "/v1/up-next" to json(file("home-up-next")),
            "/v1/calendar" to json(file("home-calendar")),
            "/v1/library/sync" to json(listeningTo("Rainbows Avenue")),
            "/v1/me/progress" to json(AaruJson.encodeToString(progress()))
        )
    )

    private fun progress() = Progress(120, 2, 100, 300, 20, streak, ProgressUnseen(0, BadgeOrigin.live, emptyList()))

    /** The library with one album in progress. */
    private fun listeningTo(album: String): String {
        val sync = AaruJson.decodeFromString<LibrarySync>(file("library-sync"))
        return AaruJson.encodeToString(
            sync.copy(
                items = sync.items.map {
                    if (it.title.title == album) it.copy(status = LibraryStatus.inProgress) else it
                }
            )
        )
    }

    private val clock = Clock.fixed(Instant.parse("2026-12-24T15:00:00Z"), ZoneId.of("America/New_York"))

    private class Tokens(@Volatile var token: String?) : TokenStore {
        override suspend fun read() = token

        override suspend fun save(token: String) {
            this.token = token
        }

        override suspend fun clear() {
            token = null
        }
    }

    private val tokens = Tokens("t1")
    private val scopes = mutableListOf<CoroutineScope>()

    /** The process as a widget starts it: the cache and the token outlive it. */
    private inner class Process {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        private val api: DefaultApi by lazy {
            AaruClient.api(server.url, AaruClient.http(server.url, session::token, session::rejected))
        }
        private val shelf by lazy { SyncedShelf(api, LibraryCache(database.library()), scope) }
        private val writes by lazy { ShelfWrites(shelf, scope) }
        private val feed by lazy { HomeFeed(api, HomeCache(database.home()), shelf, clock, scope) }
        val session: SessionManager = SessionManager(tokens, { api }, { setOf(feed, shelf) }, scope)
        val library by lazy { LibraryRepository(api, shelf, writes) }
        private val home by lazy { HomeRepository(feed, api, TitleRepository(api, writes), writes, clock) }
        val widgets: Widgets by lazy { WidgetRepository(session, feed, home, shelf) }

        fun shown() = runBlocking { withTimeout(5_000) { widgets.snapshots.first() } }

        fun refresh() = also { runBlocking { widgets.refresh() } }

        val card get() = checkNotNull(shown()).upNext.first()
    }

    @Before
    fun answer() {
        server.server.dispatcher = answers
    }

    @After
    fun close() {
        scopes.forEach { it.cancel() }
        database.close()
    }

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name.json")).readText()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    private val refused = json("""{"code":"unavailable","message":"Not now."}""", code = 503)

    private fun until(what: String, met: suspend () -> Boolean) = runBlocking {
        withTimeout(5_000) { while (!met()) delay(10) }
        assertTrue(what, met())
    }

    @Test
    fun `reads what the widgets show, and nothing else`() {
        val shown = checkNotNull(Process().refresh().shown())
        assertEquals(listOf("A Very Long Anime"), shown.upNext.map { it.title.title })
        assertEquals(listOf(5, 6), shown.airings.map { it.number })
        assertEquals(listOf("Rainbows Avenue"), shown.listening.map { it.title.title })
        assertEquals(streak, shown.streak)
        assertEquals(
            setOf("/v1/up-next", "/v1/calendar", "/v1/library/sync", "/v1/me/progress"),
            answers.asked.map { it.url.encodedPath }.toSet()
        )
    }

    @Test
    fun `a process a widget has started shows what the device kept, offline too`() {
        val before = Process().refresh().shown()
        until("all of it on disk") { database.home().parts().size == 3 && database.library().entries().isNotEmpty() }
        server.server.close()
        val later = Process()
        assertEquals("the first thing shown", before, later.shown())
        assertEquals("a refresh that fails keeps it", before, later.refresh().shown())
    }

    @Test
    fun `nothing before the first read, and nothing is asked for when nobody is signed in`() {
        assertNull(Process().shown())
        tokens.token = null
        val out = Process()
        assertNull(out.refresh().shown())
        assertEquals(0, answers.asked.size)
    }

    @Test
    fun `signing out empties the widgets at once`() {
        val app = Process().refresh()
        assertNotNull(app.shown())
        runBlocking { app.session.signOut() }
        assertNull(app.shown())
        until("nor on disk") { database.home().parts().isEmpty() }
    }

    @Test
    fun `a check moves the show on at once, saves the episode, and then reads what is really next`() = runBlocking {
        val app = Process().refresh()
        val card = app.card
        val path = "/v1/library/items/${card.libraryItemId}/episodes/1/1"
        answers.by[path] = json(file("title-item")).newBuilder().headersDelay(300, TimeUnit.MILLISECONDS).build()
        val real = card.copy(next = EpisodeRef(2, 1), remainingCount = 5)
        val upNext = AaruJson.decodeFromString<UpNext>(file("home-up-next")).copy(continueWatching = listOf(real))
        answers.by["/v1/up-next"] = json(AaruJson.encodeToString(upNext))
        val mark = async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) {
            app.widgets.markWatched(card.libraryItemId, card.next)
        }
        until("the next one, before the answer") { app.card.next == EpisodeRef(1, 2) }
        assertTrue(mark.await())
        val write = answers.asked.single { it.url.encodedPath == path }
        assertEquals("PUT", write.method)
        assertEquals("{\"watched\":true}", write.body?.utf8())
        assertEquals(real, app.card)
    }

    @Test
    fun `a check that is not saved puts the show back and says so`() = runBlocking {
        val app = Process().refresh()
        val card = app.card
        answers.by["/v1/library/items/${card.libraryItemId}/episodes/1/1"] = refused
        assertFalse(app.widgets.markWatched(card.libraryItemId, card.next))
        assertEquals(card, app.card)
    }

    @Test
    fun `a second tap on the same check marks nothing more`() = runBlocking {
        val app = Process().refresh()
        val card = app.card
        assertTrue(app.widgets.markWatched(card.libraryItemId, EpisodeRef(card.next.season, card.next.number + 1)))
        assertEquals(0, answers.asked.count { it.method == "PUT" })
    }

    @Test
    fun `a change to the library is read once it is over, and only while there is a widget`() {
        val app = Process().refresh()
        var wanted = false
        app.scope.launch { app.widgets.follow { wanted } }
        answers.by["/v1/library/sync"] = json(file("library-sync-later"))
        runBlocking { app.library.sync() }
        runBlocking { delay(2_500) }
        assertEquals("no widget", 1, answers.count("/v1/up-next"))
        wanted = true
        answers.by["/v1/library/sync"] = json(listeningTo("Dark"))
        runBlocking { app.library.sync() }
        until("read again") { answers.count("/v1/up-next") == 2 }
    }
}

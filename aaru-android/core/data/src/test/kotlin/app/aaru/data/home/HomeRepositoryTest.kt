package app.aaru.data.home

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.AaruJson
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.api.generated.models.UpNext
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.LibraryRepository
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.title.TitleRepository
import app.aaru.testing.ApiServerRule
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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

/** The real client and the real database, against answers the Go server gave (`src/test/resources/home-*`). */
@RunWith(RobolectricTestRunner::class)
class HomeRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    /** The server: what each path answers, and what it was asked. */
    private inner class Answers : Dispatcher() {
        val asked = CopyOnWriteArrayList<RecordedRequest>()
        val by = mutableMapOf(
            "/v1/up-next" to answer("home-up-next"),
            "/v1/calendar" to answer("home-calendar"),
            "/v1/library/watching" to answer("library-watching"),
            "/v1/me/stats" to answer("home-week"),
            "/v1/discover" to answer("home-discover"),
            "/v1/tonight" to answer("home-tonight"),
            "/v1/library/sync" to answer("library-sync")
        )

        override fun dispatch(request: RecordedRequest): MockResponse {
            asked += request
            return by[request.url.encodedPath] ?: MockResponse(code = 500)
        }

        fun count(path: String) = asked.count { it.url.encodedPath == path }
    }

    private val answers = Answers()
    private var now = Instant.parse("2026-12-24T15:00:00Z")
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("America/New_York")
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }

    /** The app as it opens: the cache outlives it, its memory does not. */
    private inner class App {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        private val shelf = SyncedShelf(api, LibraryCache(database.library()), scope)
        private val writes = ShelfWrites(shelf, scope)
        val library = LibraryRepository(api, shelf, writes)
        private val feed = HomeFeed(api, HomeCache(database.home()), shelf, clock, scope)
        val home = HomeRepository(feed, api, TitleRepository(api, writes), writes, clock)
        val parts get() = home.parts.value
        val card get() = checkNotNull(parts.upNext).continueWatching.first()

        fun signOut() = feed.reset()

        /** Discover's rows too, which Home itself does not wait for. */
        fun refresh(asked: Boolean = false) = also {
            runBlocking {
                home.refresh(asked)
                feed.writer().askDiscover()
            }
        }
    }

    @Before
    fun answer() {
        server.server.dispatcher = answers
    }

    @After
    fun close() = database.close()

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name.json")).readText()

    private fun answer(file: String) = json(file(file))

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    private val refused = json("""{"code":"unavailable","message":"Not now."}""", code = 503)

    private fun until(what: String, met: suspend () -> Boolean) = runBlocking {
        withTimeout(5_000) { while (!met()) delay(10) }
        assertTrue(what, met())
    }

    private fun saved() = until("every part on disk") { database.home().parts().size == 6 }

    @Test
    fun `reads every part, for the user's own day and place`() {
        val parts = App().refresh().parts
        assertEquals(listOf("A Very Long Anime"), parts.upNext?.continueWatching?.map { it.title.title })
        assertEquals(1, parts.upNext?.counts?.onHold)
        assertEquals(listOf(5, 6), parts.airing?.map { it.number })
        assertEquals(listOf(6, 28), parts.watching?.map { it.remainingCount })
        assertEquals(7, parts.week?.buckets?.size)
        assertEquals("tv_trending", parts.discover?.first()?.id)
        assertEquals("2026-12-24", parts.tonight?.day.toString())
        assertNull(parts.problem)
        fun asked(path: String) = answers.asked.first { it.url.encodedPath == path }.url
        assertEquals("America/New_York", asked("/v1/tonight").queryParameter("tz"))
        assertEquals("America/New_York", asked("/v1/me/stats").queryParameter("tz"))
        assertEquals("last7", asked("/v1/me/stats").queryParameter("span"))
        assertEquals("2026-12-21T00:00:00-05:00", asked("/v1/calendar").queryParameter("from"))
    }

    @Test
    fun `opens with the last Home, offline too, and says why it is old`() {
        val before = App().refresh().parts
        saved()
        server.server.close()
        val app = App()
        until("the cached Home") { app.parts.upNext != null }
        assertEquals(before, app.parts)
        app.refresh()
        assertEquals(before.copy(problem = CallResult.Offline), app.parts)
    }

    @Test
    fun `a part that fails keeps what it had, and the rest come in`() {
        val app = App()
        answers.by["/v1/discover"] = refused
        answers.by["/v1/tonight"] = refused
        app.refresh()
        assertNull("no word of it", app.parts.problem)
        assertNull(app.parts.discover)
        assertNotNull(app.parts.upNext)
        answers.by["/v1/up-next"] = refused
        answers.by["/v1/discover"] = answer("home-discover")
        app.refresh(asked = true)
        assertEquals(CallResult.Refused("Not now."), app.parts.problem)
        assertNotNull("still there", app.parts.upNext)
        assertNotNull(app.parts.discover)
    }

    @Test
    fun `Home does not wait for Discover's rows, which are asked for once and come in later`() {
        answers.by["/v1/discover"] =
            answer("home-discover").newBuilder().headersDelay(1, TimeUnit.SECONDS).build()
        val app = App()
        runBlocking { app.home.refresh(asked = true) }
        assertNotNull(app.parts.upNext)
        assertFalse(app.parts.loading)
        assertNull("still on their way", app.parts.discover)
        runBlocking { app.home.refresh(asked = true) }
        assertEquals("a second look at Home is not held up either", 2, answers.count("/v1/up-next"))
        until("the rows") { app.parts.discover != null }
        assertEquals(1, answers.count("/v1/discover"))
    }

    @Test
    fun `an airing is marked at once, and goes back when it is not saved`() = runBlocking {
        val app = App().refresh()
        fun marked() = app.parts.airing?.map { it.watched }
        val entry = checkNotNull(app.parts.airing).first()
        val path = "/v1/library/items/${entry.libraryItemId}/episodes/3/5"
        answers.by[path] = refused.newBuilder().headersDelay(300, TimeUnit.MILLISECONDS).build()
        val mark = async(start = CoroutineStart.UNDISPATCHED) { app.home.mark(entry, watched = true) }
        assertEquals(listOf(true, false), marked())
        assertEquals(CallResult.Refused("Not now."), mark.await())
        assertEquals(listOf(false, false), marked())
        answers.by[path] = answer("title-item")
        assertTrue(app.home.mark(entry, watched = true) is CallResult.Done)
        assertEquals(listOf(true, false), marked())
    }

    @Test
    fun `asks again only for a reason`() {
        val app = App().refresh()
        fun asked() = answers.count("/v1/up-next")
        app.refresh()
        assertEquals("nothing has changed", 1, asked())
        now += Duration.ofMinutes(29)
        app.refresh()
        assertEquals("not long ago", 1, asked())
        app.refresh(asked = true)
        assertEquals("the user pulled", 2, asked())
        now += Duration.ofMinutes(31)
        app.refresh()
        assertEquals("a while ago", 3, asked())
        now = Instant.parse("2026-12-25T05:00:00Z")
        app.refresh()
        assertEquals("another day", 4, asked())

        runBlocking { app.library.sync() }
        app.refresh()
        assertEquals("the first sync says nothing new", 4, asked())
        answers.by["/v1/library/sync"] = answer("library-sync-later")
        runBlocking { app.library.sync() }
        app.refresh()
        assertEquals("changed on another device", 5, asked())
        runBlocking { app.library.sync() }
        app.refresh()
        assertEquals("the same again", 5, asked())
    }

    @Test
    fun `the shelf is brought level with what is being watched, which is no reason to ask again`() {
        val app = App()
        runBlocking { app.library.sync() }
        val severance = app.library.shelf.value.entries.first { it.title.title == "Severance" }
        val aired = file("library-watching").replaceFirst("\"airedCount\": 9", "\"airedCount\": 10")
        answers.by["/v1/library/watching"] = json(aired)
        app.refresh()
        val shelf = app.library.shelf.value
        assertEquals(9, severance.progress?.airedCount)
        assertEquals(10, shelf.entries.first { it.id == severance.id }.progress?.airedCount)
        app.refresh()
        assertEquals(1, answers.count("/v1/library/watching"))
    }

    @Test
    fun `a failed Home is asked for again`() {
        answers.by["/v1/up-next"] = refused
        val app = App().refresh()
        app.refresh()
        assertEquals(2, answers.count("/v1/up-next"))
    }

    @Test
    fun `a tick goes to the first watch, moves the card on at once, and comes back when it is not saved`() =
        runBlocking {
            val app = App().refresh()
            val card = app.card
            val path = "/v1/library/items/${card.libraryItemId}/episodes/1/1"
            answers.by[path] = refused.newBuilder().headersDelay(300, TimeUnit.MILLISECONDS).build()
            val tick = async(start = CoroutineStart.UNDISPATCHED) { app.home.tick(card) }
            assertEquals(EpisodeRef(1, 2), app.card.next)
            assertEquals(card.remainingCount - 1, app.card.remainingCount)
            assertEquals(CallResult.Refused("Not now."), tick.await())
            assertEquals(card, app.card)
            assertEquals("PUT", answers.asked.last().method)
            assertEquals("{\"watched\":true}", answers.asked.last().body?.utf8())
        }

    @Test
    fun `the last aired episode takes the card away, and a failure puts it back in its place`() = runBlocking {
        val app = App().refresh()
        val first = app.card.copy(remainingCount = 1)
        answers.by["/v1/up-next"] = json(
            app.api { copy(continueWatching = listOf(first, app.card.copy(libraryItemId = UUID(0, 9)))) }
        )
        app.refresh(asked = true)
        assertEquals(CallResult.Refused(null), app.home.tick(first))
        assertEquals(first, app.card)
        assertEquals(2, app.parts.upNext?.continueWatching?.size)
    }

    private fun App.api(change: UpNext.() -> UpNext) = AaruJson.encodeToString(checkNotNull(parts.upNext).change())

    @Test
    fun `what is set aside goes at once, and comes back when it could not be`() = runBlocking {
        val app = App().refresh()
        val item = checkNotNull(app.parts.tonight).picks.first().libraryItemId
        assertEquals(CallResult.Refused(null), app.home.setAside(item, Verdict.notTonight))
        assertTrue(app.parts.hidden.isEmpty())

        answers.by["/v1/tonight/$item/feedback"] = MockResponse(code = 204)
        answers.by["/v1/tonight"] = refused
        assertEquals(CallResult.Done(Unit), app.home.setAside(item, Verdict.notTonight))
        assertEquals("the next answer did not come, so it stays hidden", setOf(item), app.parts.hidden)
        val sent = answers.asked.last { it.method == "POST" }
        assertEquals("{\"verdict\":\"not_tonight\"}", sent.body?.utf8())
        assertEquals("America/New_York", sent.url.queryParameter("tz"))

        answers.by["/v1/tonight"] = answer("home-tonight")
        app.refresh(asked = true)
        assertTrue("the server leaves it out itself", app.parts.hidden.isEmpty())
    }

    @Test
    fun `signing out leaves nothing, on the device either`() {
        val app = App().refresh()
        saved()
        app.signOut()
        assertEquals(HomeParts(), app.parts)
        until("an empty disk") { database.home().parts().isEmpty() }
    }
}

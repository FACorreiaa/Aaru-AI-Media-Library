package app.aaru.data.discover

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.AaruJson
import app.aaru.api.generated.models.DiscoverRows
import app.aaru.data.CallResult
import app.aaru.data.home.HomeCache
import app.aaru.data.home.HomeFeed
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.SyncedShelf
import app.aaru.rules.Season
import app.aaru.rules.SeasonKind
import app.aaru.rules.SeasonOfYear
import app.aaru.testing.ApiServerRule
import java.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DiscoverRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    /** The app as it opens: the cache outlives it, its memory does not. */
    private fun app(): DiscoverRepository {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        val shelf = SyncedShelf(api, LibraryCache(database.library()), scope)
        return DiscoverRepository(HomeFeed(api, HomeCache(database.home()), shelf, Clock.systemUTC(), scope), api)
    }

    private val file = checkNotNull(javaClass.getResource("/home-discover.json")).readText()
    private val rows = AaruJson.decodeFromString<DiscoverRows>(file).rows

    private fun shown(discover: Discover) = runBlocking { withTimeout(5_000) { discover.rows.filterNotNull().first() } }

    @After
    fun close() = database.close()

    @Test
    fun `the rows are kept on the device, and stay when they cannot be read again`() {
        server.answer(200, file)
        assertEquals(CallResult.Done(Unit), runBlocking { app().refresh() })
        val later = app()
        assertEquals(rows, shown(later))
        server.answer(503, """{"code":"unavailable","message":"Not now."}""")
        assertEquals(CallResult.Refused("Not now."), runBlocking { later.refresh() })
        assertEquals(rows, shown(later))
    }

    @Test
    fun `the guide is asked for with a country, or without one`() {
        repeat(2) { server.answer(200, """{"channels":[{"name":"HBO","shows":[]}]}""") }
        val guide = runBlocking { app().onAir("PT") } as CallResult.Done
        assertEquals(listOf("HBO"), guide.value.channels.map { it.name })
        runBlocking { app().onAir(null) }
        assertEquals("/v1/discover/on-air?region=PT", server.server.takeRequest().target)
        assertEquals("/v1/discover/on-air", server.server.takeRequest().target)
    }

    @Test
    fun `a season is asked for by its kind, name, year and page`() {
        server.answer(
            200,
            """{"kind":"shows_new","season":"fall","year":2026,"from":"2026-10-01","until":"2026-12-31",""" +
                """"title":"Fall 2026","items":[],"page":2,"hasMore":false,"unavailable":false}"""
        )
        val fall = SeasonOfYear(Season.Fall, 2026)
        val page = runBlocking { app().season(SeasonKind.NewShows, fall, 2) }
        assertTrue(page is CallResult.Done)
        assertEquals(
            "/v1/discover/season?kind=shows_new&season=fall&year=2026&page=2",
            server.server.takeRequest().target
        )
    }
}

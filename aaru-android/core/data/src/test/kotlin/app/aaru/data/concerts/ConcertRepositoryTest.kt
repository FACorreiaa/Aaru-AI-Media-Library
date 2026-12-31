package app.aaru.data.concerts

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.ConcertPlace
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.rules.ConcertArtist
import app.aaru.rules.ConcertPoint
import app.aaru.rules.ConcertRadius
import app.aaru.rules.ConcertSearch
import app.aaru.testing.ApiServerRule
import java.math.BigDecimal
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client against a stand-in server. */
@RunWith(RobolectricTestRunner::class)
class ConcertRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val concerts by lazy {
        val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        ConcertRepository(api, ShelfWrites(SyncedShelf(api, LibraryCache(database.library()), scope), scope))
    }

    private val lisboa =
        ConcertPlace("Lisboa", BigDecimal("38.72"), BigDecimal("-9.14"), country = "Portugal", countryCode = "PT")
    private val near = """{"radiusKm":50,"items":[$CONCERT],"page":1,"hasMore":true,"unavailable":false}"""
    private val found =
        """{"query":"Lorde","scope":"anywhere","items":[],"page":2,"hasMore":false,"unavailable":true}"""

    private fun asked() = checkNotNull(server.server.takeRequest(5, TimeUnit.SECONDS)).run {
        "$method $target ${body?.utf8().orEmpty()}".trim()
    }

    @After
    fun close() = database.close()

    @Test
    fun `around the saved city no place is sent, and around the user only a rounded one`() {
        repeat(2) { server.answer(200, near) }
        val page = runBlocking { concerts.find(ConcertSearch(), page = 1) } as CallResult.Done
        assertEquals(listOf("Radiohead"), (page.value as ConcertsFound.Page).concerts.map { it.name })
        assertTrue((page.value as ConcertsFound.Page).hasMore)
        runBlocking {
            concerts.find(ConcertSearch(ConcertRadius.Far, ConcertPoint.of(38.72345, -9.13987)), page = 2)
        }
        assertEquals("""POST /v1/concerts/near {"radiusKm":50}""", asked())
        assertEquals(
            """POST /v1/concerts/near {"radiusKm":100,"latitude":38.72,"longitude":-9.14,"page":2}""",
            asked()
        )
    }

    @Test
    fun `an artist is searched for by name or as the one picked, and a silent provider is told from nothing on`() {
        repeat(2) { server.answer(200, found) }
        val lorde = ConcertSearch(artist = ConcertArtist("Lorde", "K8v"), anywhere = true)
        val page = runBlocking { concerts.find(lorde, page = 2) }
        assertEquals(CallResult.Done(ConcertsFound.Page(emptyList(), hasMore = false, silent = true)), page)
        runBlocking { concerts.find(ConcertSearch(ConcertRadius.Near, artist = ConcertArtist("Lorde")), page = 1) }
        assertEquals(
            """POST /v1/concerts/search {"q":"Lorde","scope":"anywhere","radiusKm":50,"performerId":"K8v","page":2}""",
            asked()
        )
        assertEquals("""POST /v1/concerts/search {"q":"Lorde","scope":"near","radiusKm":25}""", asked())
    }

    @Test
    fun `without a city it says so, which another refusal is not`() {
        repeat(2) { server.answer(409, """{"code":"no_place","message":"Choose a city."}""") }
        server.answer(429, """{"code":"rate_limited","message":"Too many searches."}""")
        val artist = ConcertSearch(artist = ConcertArtist("Lorde"))
        assertEquals(CallResult.Done(ConcertsFound.NoPlace), runBlocking { concerts.find(ConcertSearch(), 1) })
        assertEquals(CallResult.Done(ConcertsFound.NoPlace), runBlocking { concerts.find(artist, 1) })
        assertEquals(CallResult.Refused("Too many searches."), runBlocking { concerts.find(artist, 1) })
    }

    @Test
    fun `the city is saved, shown, removed, and stays where it was when that fails`() {
        server.answer(200, """{"available":true}""")
        server.answer(200, """{"available":true,"place":$PLACE}""")
        server.answer(503, """{"code":"unavailable","message":"Not now."}""")
        server.answer(204)
        runBlocking { concerts.look() }
        assertNull(concerts.setting.value?.place)
        assertEquals(CallResult.Done(Unit), runBlocking { concerts.save(lisboa) })
        assertEquals(lisboa, concerts.setting.value?.place)
        assertEquals(CallResult.Refused("Not now."), runBlocking { concerts.forget() })
        assertEquals(lisboa, concerts.setting.value?.place)
        assertEquals(CallResult.Done(Unit), runBlocking { concerts.forget() })
        assertEquals("the server still has concerts", true to null, concerts.setting.value?.run { available to place })
        asked()
        assertEquals("PUT /v1/me/concert-place $PLACE", asked())
        assertEquals("DELETE /v1/me/concert-place", asked())
    }

    @Test
    fun `an answer from before the city was saved, or from before a sign-out, is dropped`() {
        val waits = CountDownLatch(1)
        val reached = CountDownLatch(1)
        server.server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val old = request.method == "GET"
                if (old) {
                    reached.countDown()
                    waits.await(5, TimeUnit.SECONDS)
                }
                return MockResponse
                    .Builder()
                    .addHeader("Content-Type", "application/json")
                    .body(if (old) """{"available":true}""" else """{"available":true,"place":$PLACE}""")
                    .build()
            }
        }
        runBlocking {
            val look = async(Dispatchers.IO) { concerts.look() }
            assertTrue(reached.await(5, TimeUnit.SECONDS))
            concerts.save(lisboa)
            waits.countDown()
            look.await()
            assertEquals(lisboa, concerts.setting.value?.place)
        }
        concerts.reset()
        assertNull(concerts.setting.value)
    }

    private companion object {
        const val CONCERT =
            """{"id":"E1","name":"Radiohead","artists":["Radiohead"],"localDate":"2026-11-02","distanceKm":3.4,""" +
                """"url":"https://www.ticketmaster.pt/event/E1"}"""
        const val PLACE =
            """{"name":"Lisboa","latitude":38.72,"longitude":-9.14,"country":"Portugal","countryCode":"PT"}"""
    }
}

package app.aaru.data.sports

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.rules.SportRef
import app.aaru.testing.ApiServerRule
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client against a stand-in server. */
@RunWith(RobolectricTestRunner::class)
class SportRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val api by lazy { AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })) }
    private val writes by lazy { ShelfWrites(SyncedShelf(api, LibraryCache(database.library()), scope), scope) }
    private val marks by lazy { SportMarkKeeper(api, writes) }
    private val here by lazy { SportsHereRepository(api, writes) }

    /** New Year's Eve in UTC, and already 2027 where the user is. */
    private val clock = Clock.fixed(Instant.parse("2026-12-31T16:00:00Z"), ZoneId.of("Asia/Tokyo"))
    private val sports by lazy { SportRepository(api, marks, clock) }

    private val arsenal = SportEntity(SportEntityKind.team, "133604", "Arsenal", "Soccer", following = false)
    private val team = SportRef(SportEntityKind.team, "133604")
    private val derby = SportEvent("902", "Soccer", "Arsenal vs Chelsea", "2026-12-31", SportEventStatus.live, false)

    private fun asked() = checkNotNull(server.server.takeRequest(5, TimeUnit.SECONDS)).run {
        "$method $target ${body?.utf8().orEmpty()}".trim()
    }

    @After
    fun close() = database.close()

    @Test
    fun `a day is the user's own, of all their leagues or of what they follow`() {
        repeat(2) { server.answer(200, DAY) }
        val day = LocalDate.of(2027, 1, 1)
        val shown = runBlocking { sports.day(day, everything = true) } as CallResult.Done
        assertEquals("902", shown.value.groups.single().events.single().id)
        runBlocking { sports.day(day, everything = false) }
        assertEquals("GET /v1/sports/schedule?date=2027-01-01&tz=Asia%2FTokyo&scope=all", asked())
        assertEquals("GET /v1/sports/schedule?date=2027-01-01&tz=Asia%2FTokyo&scope=favorites", asked())
    }

    @Test
    fun `a name is looked for among all three kinds or one of them, and each found stands once`() {
        repeat(2) { server.answer(200, """{"items":[$ARSENAL,$ARSENAL],"unavailable":false}""") }
        val found = runBlocking { sports.find("arsenal", kind = null) } as CallResult.Done
        assertEquals(listOf("Arsenal"), found.value.items.map { it.name })
        runBlocking { sports.find("arsenal", SportEntityKind.team) }
        assertEquals("GET /v1/sports/search?q=arsenal", asked())
        assertEquals("GET /v1/sports/search?q=arsenal&kind=team", asked())
    }

    @Test
    fun `a follow shows, is saved, and is taken back with the server's words when it is refused`() {
        server.answer(200, ARSENAL)
        server.answer(204)
        server.answer(409, """{"code":"too_many_follows","message":"You can follow up to 100 in Sports."}""")
        assertFalse(marks.made.value.follows(arsenal))
        assertEquals(CallResult.Done(Unit), runBlocking { marks.follow(team, true) })
        assertTrue(marks.made.value.follows(arsenal))
        assertEquals(1, marks.made.value.saved)
        runBlocking { marks.follow(team, false) }
        assertFalse(marks.made.value.follows(arsenal.copy(following = true)))
        val refused = runBlocking { marks.follow(team, true) }
        assertEquals(CallResult.Refused("You can follow up to 100 in Sports."), refused)
        assertFalse(marks.made.value.follows(arsenal.copy(following = true)))
        assertEquals("a refusal changes no list", 2, marks.made.value.saved)
        assertTrue(marks.made.value.following.isEmpty())
        assertEquals("PUT /v1/me/sport-follows/team/133604", asked())
        assertEquals("DELETE /v1/me/sport-follows/team/133604", asked())
    }

    @Test
    fun `a star past the fiftieth is refused, and the match stays without one`() {
        server.answer(409, """{"code":"too_many_pins","message":"You can star up to 50 matches and cards."}""")
        server.answer(200, PIN)
        server.answer(204)
        val refused = runBlocking { marks.star("902", true) }
        assertEquals(CallResult.Refused("You can star up to 50 matches and cards."), refused)
        assertFalse(marks.made.value.stars(derby))
        runBlocking { marks.star("902", true) }
        assertTrue(marks.made.value.stars(derby))
        runBlocking { marks.star("902", false) }
        assertFalse("also in a list from before", marks.made.value.stars(derby.copy(isPinned = true)))
        asked()
        assertEquals("PUT /v1/me/sport-pins/902", asked())
        assertEquals("DELETE /v1/me/sport-pins/902", asked())
    }

    @Test
    fun `what the server says later counts, as another device may have changed it since`() {
        server.answer(200, ARSENAL)
        server.answer(200, PIN)
        server.answer(200, """{"items":[],"unavailable":false}""")
        server.answer(200, """{"event":$EVENT,"inYourCountry":[],"elsewhere":[]}""")
        runBlocking {
            marks.follow(team, true)
            marks.star("902", true)
            sports.favorites()
            sports.event("902")
        }
        assertFalse(marks.made.value.follows(arsenal.copy(following = true)))
        assertFalse(marks.made.value.stars(derby))
    }

    @Test
    fun `a page that agrees with a follow does not undo it in a list read before`() {
        server.answer(200, ARSENAL)
        server.answer(
            200,
            """{"entity":$ARSENAL,"live":[],"next":[],"previous":[],"pending":false,"unavailable":false}"""
        )
        runBlocking {
            marks.follow(team, true)
            sports.page(team)
        }
        assertTrue(marks.made.value.follows(arsenal))
    }

    @Test
    fun `an answer a follow overtook does not take it back, and a sign-out forgets it all`() {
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
                    .body(if (old) """{"items":[],"unavailable":false}""" else ARSENAL)
                    .build()
            }
        }
        runBlocking {
            val before = async(Dispatchers.IO) { sports.favorites() }
            assertTrue(reached.await(5, TimeUnit.SECONDS))
            marks.follow(team, true)
            waits.countDown()
            before.await()
        }
        assertTrue(marks.made.value.follows(arsenal))
        marks.reset()
        assertEquals(MarksMade(), marks.made.value)
    }

    @Test
    fun `the country is saved and forgotten, and what was known stays when the server does not answer`() {
        server.answer(200, """{"available":true}""")
        server.answer(200, """{"available":true,"watchCountryCode":"PT"}""")
        server.answer(503, """{"code":"unavailable","message":"Not now."}""")
        server.answer(200, """{"available":true}""")
        assertNull(here.setting.value)
        runBlocking { here.look() }
        assertEquals(true to null, here.setting.value?.run { available to watchCountryCode })
        runBlocking { here.watchIn("PT") }
        assertEquals("PT", here.setting.value?.watchCountryCode)
        assertEquals(CallResult.Refused("Not now."), runBlocking { here.look() })
        assertEquals("PT", here.setting.value?.watchCountryCode)
        runBlocking { here.watchIn(null) }
        assertNull(here.setting.value?.watchCountryCode)
        asked()
        assertEquals("""PUT /v1/me/sport-settings {"watchCountryCode":"PT"}""", asked())
        asked()
        assertEquals("PUT /v1/me/sport-settings {}", asked())
        here.reset()
        assertNull(here.setting.value)
    }

    private companion object {
        const val ARSENAL = """{"kind":"team","id":"133604","name":"Arsenal","sport":"Soccer","following":true}"""
        const val EVENT = """{"id":"902","sport":"Soccer","name":"Arsenal vs Chelsea","day":"2026-12-31",""" +
            """"status":"live","isFavorite":false,"isPinned":false}"""
        const val DAY = """{"date":"2027-01-01","groups":[{"league":"Premier League","sport":"Soccer",""" +
            """"events":[$EVENT]}],"pending":false,"unavailable":false}"""
        const val PIN = """{"eventId":"902","name":"Arsenal vs Chelsea","sport":"Soccer","hasSides":true,""" +
            """"day":"2026-12-31","createdAt":"2026-12-31T16:00:00Z"}"""
    }
}

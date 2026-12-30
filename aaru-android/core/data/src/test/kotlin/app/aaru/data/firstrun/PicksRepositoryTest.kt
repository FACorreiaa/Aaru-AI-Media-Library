package app.aaru.data.firstrun

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.AddLibraryItem
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.rules.MediaKind
import app.aaru.testing.ApiServerRule
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PicksRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val picks by lazy {
        val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        val synced = SyncedShelf(api, LibraryCache(database.library()), scope)
        PicksRepository(api, synced, ShelfWrites(synced, scope), scope)
    }

    @After
    fun close() = database.close()

    private fun asked() = server.server.takeRequest(5, TimeUnit.SECONDS)

    private fun id(last: Int) = UUID.fromString("00000000-0000-0000-0000-%012d".format(last))

    private fun film(last: Int) = MediaRef(MediaType.movie, titleId = id(last))

    private fun summary(last: Int) =
        """{"id":"${id(last)}","type":"movie","title":"Film $last","isAnime":false,"ids":{}}"""

    private fun favorites(vararg films: Int) = """{"film":[${films.joinToString { summary(it) }}],"show":[],"anime":[],
        "manga":[],"book":[],"album":[]}"""

    private fun requestedTitles(body: String?) =
        Regex(""""titleId":"([^"]+)"""").findAll(body.orEmpty()).map { it.groupValues[1] }.toList()

    @Test
    fun `rows are asked for by kind, and an empty one is left out`() = runBlocking {
        val hit = """{"type":"album","title":"Blue","isAnime":false,"ids":{"musicbrainz":"m1"}}"""
        server.answer(
            200,
            """{"rows":[{"id":"a","kind":"album","title":"Popular","items":[$hit]},
            {"id":"b","kind":"album","title":"Jazz","items":[]}]}"""
        )
        val rows = (picks.rows(MediaKind.Music) as CallResult.Done).value
        assertEquals(listOf("Popular"), rows.map { it.title })
        assertEquals("album", asked()?.url?.queryParameter("kind"))
    }

    private val dune = AddLibraryItem(MediaRef(MediaType.movie, ids = ExternalIds(tmdb = "1")), LibraryStatus.finished)
    private val saved = """{"items":[{"index":0,"libraryItemId":"${id(7)}","titleId":"${id(8)}"}],"missed":1}"""

    @Test
    fun `picks go up in one call, and the library catches up with them`() = runBlocking {
        server.answer(200, saved)
        server.answer(200, """{"items":[],"deleted":[],"token":"t"}""")
        val answer = (picks.add(listOf(dune, dune)) as CallResult.Done).value
        assertEquals(1, answer.missed)
        assertEquals(id(8), answer.items.single().titleId)
        assertEquals("/v1/onboarding/picks", asked()?.url?.encodedPath)
        assertEquals("/v1/library/sync", asked()?.url?.encodedPath)
    }

    @Test
    fun `leaving while picks are saved still brings them into the library`() = runBlocking {
        server.server.enqueue(
            MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .headersDelay(300, TimeUnit.MILLISECONDS).body(saved).build()
        )
        server.answer(200, """{"items":[],"deleted":[],"token":"t"}""")
        val screen = launch(Dispatchers.IO) { picks.add(listOf(dune)) }
        asked()
        screen.cancelAndJoin()
        assertEquals("/v1/library/sync", asked()?.url?.encodedPath)
    }

    @Test
    fun `picks that were not saved ask nothing of the library`() = runBlocking {
        server.answer(422, """{"code":"validation","message":"Too many."}""")
        assertEquals(CallResult.Refused("Too many."), picks.add(listOf(dune)))
        asked()
        assertNull(server.server.takeRequest(300, TimeUnit.MILLISECONDS))
    }

    @Test
    fun `starred titles join the end of the favorites there are, each once`() = runBlocking {
        server.answer(200, favorites(1, 2))
        server.answer(200, favorites(1, 2, 3))
        assertEquals(CallResult.Done(Unit), picks.star(MediaKind.Film, listOf(film(2), film(3), film(3))))
        asked()
        val sent = asked()
        assertEquals("PUT /v1/me/favorites/film", sent?.run { "$method ${url.encodedPath}" })
        assertEquals(listOf(1, 2, 3).map { id(it).toString() }, requestedTitles(sent?.body?.utf8()))
    }

    @Test
    fun `a kind holds ten favorites`() = runBlocking {
        server.answer(200, favorites(*(1..9).toList().toIntArray()))
        server.answer(200, favorites(1))
        picks.star(MediaKind.Film, listOf(film(10), film(11)))
        asked()
        assertEquals((1..10).map { id(it).toString() }, requestedTitles(asked()?.body?.utf8()))
    }

    @Test
    fun `favorites that are there already are not sent again`() = runBlocking {
        server.answer(200, favorites(1))
        assertEquals(CallResult.Done(Unit), picks.star(MediaKind.Film, listOf(film(1))))
        assertEquals(1, server.server.requestCount)
    }

    @Test
    fun `favorites that could not be read are not written over`() = runBlocking {
        server.answer(500, "<html>")
        assertTrue(picks.star(MediaKind.Film, listOf(film(1))) is CallResult.Failure)
        assertEquals(1, server.server.requestCount)
    }

    @Test
    fun `related titles come with the pick they are from`() = runBlocking {
        val hit = """{"type":"movie","title":"Dune: Part Two","isAnime":false,"ids":{"tmdb":"2"}}"""
        server.answer(
            200,
            """{"items":[{"hit":$hit,"relation":"sequel","fromTitleId":"${id(
                1
            )}","fromTitle":"Dune"}],"partial":true}"""
        )
        val related = (picks.related(listOf(id(1))) as CallResult.Done).value
        assertEquals("Dune", related.single().fromTitle)
        assertEquals("""{"titleIds":["${id(1)}"]}""", asked()?.body?.utf8())
    }
}

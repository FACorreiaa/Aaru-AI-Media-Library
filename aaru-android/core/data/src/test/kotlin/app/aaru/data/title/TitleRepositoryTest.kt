package app.aaru.data.title

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryItemPatch
import app.aaru.api.generated.models.LibraryRunPatch
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.testing.ApiServerRule
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client, against answers the Go server gave (`src/test/resources`). */
@RunWith(RobolectricTestRunner::class)
class TitleRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val api by lazy { AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })) }
    private val synced by lazy { SyncedShelf(api, LibraryCache(database.library()), scope) }
    private val pages: TitlePages by lazy { TitleRepository(api, ShelfWrites(synced, scope)) }
    private val id = UUID(0, 1)
    private val run = UUID(0, 2)
    private val action = UUID(0, 3)

    @After
    fun close() = database.close()

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name")).readText()

    private fun asked() = server.server.takeRequest().let { "${it.method} ${it.url.encodedPath}" to it.body?.utf8() }

    private fun answerWithAction(delayMillis: Long = 0) = server.server.enqueue(
        MockResponse.Builder()
            .addHeader("Content-Type", "application/json")
            .addHeader("Aaru-Action", action.toString().uppercase())
            .body(file("title-item.json"))
            .headersDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()
    )

    private suspend fun sends(write: TitleWrite): Pair<String, String?> {
        answerWithAction()
        assertEquals(action, (pages.write(id, write) as CallResult.Done).value.action)
        return asked().let { (path, body) -> path.removePrefix("PUT ").replace(ITEM + id, "") to body }
    }

    @Test
    fun `reads an item with its ticks and runs, its title and where to watch it`() = runBlocking {
        server.answer(200, file("title-item.json"))
        val entry = (pages.entry(id) as CallResult.Done).value
        assertEquals(60, entry.watchedEpisodes?.size)
        assertEquals(2, entry.runs?.size)
        assertEquals(listOf(EpisodeRef(1, 1)), entry.runs?.find { it.id == entry.activeRun?.id }?.watchedEpisodes)
        assertEquals("GET $ITEM$id", asked().first)

        server.answer(200, file("title-detail.json"))
        val title = (pages.title(id) as CallResult.Done).value
        assertEquals(listOf(9, 9, 9), title.seasons?.map { it.episodes.size })
        assertEquals("GET /v1/titles/$id", asked().first)

        server.answer(200, file("title-watch.json"))
        val places = (pages.places(id, "US") as CallResult.Done).value
        assertEquals(listOf("Apple TV Plus"), places.streaming.map { it.name })
        assertEquals(2, places.buy.size)
        val request = server.server.takeRequest()
        assertEquals("/v1/titles/$id/watch?region=US", "${request.url.encodedPath}?${request.url.encodedQuery}")
    }

    @Test
    fun `a search result is resolved by what names it`() = runBlocking {
        server.answer(200, file("title-preview.json"))
        val hit =
            CatalogHit(MediaType.movie, "Inception", false, ExternalIds(tmdb = "27205"), year = 2010, byline = "x")
        val preview = (pages.resolve(hit) as CallResult.Done).value
        assertEquals("Inception", preview.title.title)
        assertNull("not in the library", preview.libraryItemId)
        val named = """{"type":"movie","ids":{"tmdb":"27205"},"title":"Inception","year":2010}"""
        assertEquals("POST /v1/titles/resolve" to named, asked())
    }

    @Test
    fun `each write goes where it belongs`() = runBlocking {
        val episode = EpisodeRef(1, 4)
        assertEquals("/episodes/1/4" to """{"watched":true}""", sends(TitleWrite.Tick(episode, true)))
        assertEquals("/episodes/1/4" to """{"watched":false}""", sends(TitleWrite.Tick(episode, false)))
        assertEquals(
            "/runs/$run/episodes/1/4" to """{"watched":false}""",
            sends(TitleWrite.Tick(episode, false, run))
        )
        assertEquals("POST /seasons/2/watched", sends(TitleWrite.Season(2)).first)
        assertEquals("POST /runs/$run/seasons/2/watched", sends(TitleWrite.Season(2, run)).first)
        assertEquals("POST /runs" to """{"mode":"start"}""", sends(TitleWrite.StartRun(log = false)))
        assertEquals("POST /runs" to """{"mode":"log"}""", sends(TitleWrite.StartRun(log = true)))
        assertEquals(
            "PATCH /runs/$run" to """{"finished":true}""",
            sends(TitleWrite.Run(run, LibraryRunPatch(finished = true)))
        )
        assertEquals("DELETE /runs/$run", sends(TitleWrite.DeleteRun(run)).first)
    }

    @Test
    fun `an item's own fields go one by one, and clearing is said, not left out`() = runBlocking {
        suspend fun body(patch: LibraryItemPatch) = sends(TitleWrite.Item(patch))
        assertEquals("PATCH " to """{"rating":8.5}""", body(LibraryItemPatch(rating = BigDecimal("8.5"))))
        assertEquals("""{"rating":0}""", body(LibraryItemPatch(rating = BigDecimal.ZERO)).second)
        assertEquals(
            """{"clear":["rating"]}""",
            body(LibraryItemPatch(clear = listOf(LibraryItemPatch.Clear.rating))).second
        )
        assertEquals("""{"isOwned":false}""", body(LibraryItemPatch(isOwned = false)).second)
    }

    @Test
    fun `a whole show says how many it ticked`() = runBlocking {
        val answer = """{"entry":${file("title-item.json")},"episodes":6}"""
        server.answer(200, answer)
        val written = (pages.write(id, TitleWrite.Show()) as CallResult.Done).value
        assertEquals(6, written.episodes)
        assertNull("nothing was journaled", written.action)
        assertEquals("POST $ITEM$id/watched", asked().first)
        server.answer(200, answer)
        pages.write(id, TitleWrite.Show(run))
        assertEquals("POST $ITEM$id/runs/$run/watched", asked().first)
    }

    @Test
    fun `the page gets the ticks, and the shelf goes without them`() = runBlocking {
        answerWithAction()
        val written = pages.write(id, TitleWrite.Season(1)) as CallResult.Done
        assertNotNull(written.value.entry.watchedEpisodes)
        val kept = synced.shelf.value.entries.single()
        assertEquals(written.value.entry.id, kept.id)
        assertNull(kept.watchedEpisodes)
        assertNull(kept.runs)
    }

    @Test
    fun `fast taps reach the server one at a time, in the order they were made`() = runBlocking {
        repeat(TAPS) { answerWithAction(delayMillis = 20) }
        val sent = (1..TAPS).map { number ->
            launch(start = CoroutineStart.UNDISPATCHED) {
                pages.write(id, TitleWrite.Tick(EpisodeRef(1, number), true))
            }
        }
        sent.forEach { it.join() }
        assertEquals((1..TAPS).map { "PUT $ITEM$id/episodes/1/$it" }, (1..TAPS).map { asked().first })
    }

    @Test
    fun `leaving the page loses neither the write under way nor the one waiting`() = runBlocking {
        repeat(2) { answerWithAction(delayMillis = 100) }
        val leaving = launch(Dispatchers.Default) {
            launch(start = CoroutineStart.UNDISPATCHED) { pages.write(id, TitleWrite.Season(1)) }
            launch(start = CoroutineStart.UNDISPATCHED) { pages.write(id, TitleWrite.Season(2)) }
        }
        assertTrue(asked().first.endsWith("/seasons/1/watched"))
        leaving.cancel()
        assertTrue(asked().first.endsWith("/seasons/2/watched"))
    }

    private companion object {
        const val ITEM = "/v1/library/items/"
        const val TAPS = 12
    }
}

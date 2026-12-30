package app.aaru.data.imports

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.ImportRow
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.data.lists.ListRepository
import app.aaru.rules.Capture
import app.aaru.rules.ImportSource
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
import mockwebserver3.SocketEffect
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

/** The real client, against the answers the Go server gave (`src/test/resources/import-*.json`). */
@RunWith(RobolectricTestRunner::class)
class ImportRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

    /** What each call answers, in turn and then the last again, and what was asked. One in [held] waits. */
    private inner class Answers : Dispatcher() {
        val asked = CopyOnWriteArrayList<RecordedRequest>()
        val held = mutableMapOf<String, CountDownLatch>()
        private val by = mutableMapOf<String, ArrayDeque<MockResponse>>()

        operator fun set(what: String, answer: MockResponse) = put(what, answer)

        fun put(what: String, vararg answers: MockResponse) {
            by[what] = ArrayDeque(answers.toList())
        }

        override fun dispatch(request: RecordedRequest): MockResponse {
            asked += request
            val what = "${request.method} ${request.url.encodedPath}"
            val answers = by[what]
            val answer = if (answers != null && answers.size > 1) answers.removeFirst() else answers?.first() ?: refused
            held[what]?.await()
            return answer
        }

        fun count(what: String) = asked.count { "${it.method} ${it.url.encodedPath}" == what }

        fun last(what: String) = asked.last { "${it.method} ${it.url.encodedPath}" == what }
    }

    private val refused = json("""{"code":"not_found","message":"Not found."}""", code = 404)
    private val noAnswer = MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
    private val answers = Answers()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val imports by lazy {
        val http = AaruClient.http(server.url, { "t1" }, { })
        val api = AaruClient.api(server.url, http)
        val shelf = SyncedShelf(api, LibraryCache(database.library()), scope)
        val writes = ShelfWrites(shelf, scope)
        ImportRepository(api, AaruClient.uploads(server.url, http), writes, shelf, ListRepository(api, writes), scope)
    }
    private val plans: ImportPlans by lazy { imports.Plans() }
    private val captures: Captures by lazy { imports.Sending() }
    private val stremio: StremioLinks by lazy { imports.Stremio() }

    private val id = UUID.fromString("6A1A590A-8655-4E9D-9619-F8459BC27561")
    private val list = file("import-list")
    private val planned = file("import-planned")
    private val applied = file("import-applied")
    private val path = "/v1/imports/$id"
    private val fresh by lazy { applied.replace("$id".uppercase(), "${UUID(0, 9)}").replace("succeeded", "queued") }

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name.json")).readText()

    private fun json(body: String, code: Int = 200) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    @Before
    fun answer() {
        server.server.dispatcher = answers
        answers["GET /v1/imports"] = json(list)
        answers["GET $path"] = json(planned)
    }

    @After
    fun close() = database.close()

    private fun test(body: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, body) }

    private suspend fun jobs() = imports.index.first().jobs

    private suspend fun rows() = plans.detail(id).first()?.rows?.map { it.outcome }

    private suspend fun caughtUp() {
        while (answers.count("GET /v1/library/sync") == 0 || answers.count("GET /v1/lists") == 0) delay(10)
    }

    @Test
    fun `the imports come once asked for, and a failure keeps them`() = test {
        assertNull(jobs())
        imports.refresh()
        assertEquals(3, jobs()?.size)
        answers["GET /v1/imports"] = refused
        imports.refresh()
        assertEquals(3, jobs()?.size)
        assertEquals(CallResult.Refused("Not found."), imports.index.first().problem)
    }

    @Test
    fun `it is read again for as long as the server works on one`() = test {
        val working = list.replaceFirst("\"succeeded\"", "\"running\"")
        answers.put("GET /v1/imports", json(working), json(list))
        imports.watch()
        assertEquals(2, answers.count("GET /v1/imports"))
        assertEquals(ImportJob.State.succeeded, jobs()?.first()?.state)
    }

    @Test
    fun `one import is waited for, whatever becomes of the others and also when an answer does not come`() = test {
        val working = list.replaceFirst("\"succeeded\"", "\"running\"")
        val other = list.replaceFirst("\"planned\"", "\"running\"")
        answers.put("GET /v1/imports", refused, json(working), json(other))
        imports.settled(id)
        assertEquals(3, answers.count("GET /v1/imports"))
        imports.settled(UUID(0, 9))
        assertEquals("one that is not there is not waited for", 4, answers.count("GET /v1/imports"))
    }

    @Test
    fun `each file goes under its own source and type, and is first in the list`() = test {
        imports.refresh()
        answers["POST /v1/imports/csv"] = json(fresh, code = 202)
        val sent = listOf(ImportSource.AnyCsv, ImportSource.MyAnimeList, ImportSource.Spotify).map {
            imports.start(ImportStart.Export(it, ImportFile("a b.csv", "Title".toByteArray())))
            val asked = answers.asked.last()
            assertEquals("Title", asked.body?.utf8())
            assertEquals("a b.csv", asked.url.queryParameter("filename"))
            asked.url.queryParameter("source") to asked.headers["Content-Type"]
        }
        val expected = listOf(
            "auto" to "text/csv",
            "mal" to "application/xml",
            "spotify" to "application/octet-stream"
        )
        assertEquals(expected, sent)
        assertEquals("one import, however often it came", 4, jobs()?.size)
        assertEquals(UUID(0, 9), jobs()?.first()?.id)
    }

    @Test
    fun `accounts, a calendar and a list each have their own door`() = test {
        val asked = listOf(
            ImportStart.Account(ImportSource.AniList, "ann"),
            ImportStart.Account(ImportSource.LastFm, "ann"),
            ImportStart.Account(ImportSource.ListenBrainz, "ann"),
            ImportStart.CatLink("https://example.com/a.ics"),
            ImportStart.CatShows("Severance\n".toByteArray()),
            ImportStart.Trakt
        ).map {
            assertEquals(CallResult.Refused("Not found."), imports.start(it))
            answers.asked.last().run { url.encodedPath.removePrefix("/v1/imports/") to body?.utf8().orEmpty() }
        }
        assertEquals("""{"username":"ann"}""", asked[0].second)
        assertEquals("""{"username":"ann"}""", asked[1].second)
        assertEquals("""{"url":"https://example.com/a.ics"}""", asked[3].second)
        assertEquals("cat" to "Severance\n", asked[4])
        assertEquals(6, asked.map { it.first }.toSet().size)
        assertNull("nothing began", jobs())
    }

    @Test
    fun `a capture sends its text, its link or its pictures`() = test {
        imports.refresh()
        fun sent() = answers.last("POST /v1/imports/capture")
        answers["POST /v1/imports/capture"] = json(fresh, code = 202)
        captures.send(Capture.Text("Dune \"part two\""))
        assertEquals("""{"text":"Dune \"part two\""}""", sent().body?.utf8())
        captures.send(Capture.Link("https://anilist.co/manga/30002"))
        assertEquals("""{"url":"https://anilist.co/manga/30002"}""", sent().body?.utf8())
        captures.send(Capture.Pictures(listOf("one".toByteArray())))
        assertEquals("image/jpeg" to "one", sent().run { headers["Content-Type"] to body?.utf8() })
        val answer = captures.send(Capture.Pictures(listOf("one".toByteArray(), "two".toByteArray())))
        assertEquals(CallResult.Done(CaptureAnswer.Started(checkNotNull(jobs()).first())), answer)
        val form = sent()
        assertTrue(form.headers["Content-Type"].orEmpty().startsWith("multipart/form-data; boundary="))
        val parts = form.body?.utf8().orEmpty()
        assertEquals(
            2,
            Regex("""name="image"; filename="capture.jpg"\r\nContent-Type: image/jpeg""").findAll(parts).count()
        )
        assertTrue(parts.indexOf("one") in 0 until parts.indexOf("two"))
        assertEquals("one import, however often it came", 4, jobs()?.size)
    }

    @Test
    fun `a capture for books says so, whatever it sends`() = test {
        answers["POST /v1/imports/capture"] = json(fresh, code = 202)
        val picture = "one".toByteArray()
        listOf(Capture.Text("Dune"), Capture.Pictures(listOf(picture)), Capture.Pictures(listOf(picture, picture)))
            .forEach {
                captures.send(it, booksOnly = true)
                assertEquals("kind=book", answers.last("POST /v1/imports/capture").url.query)
                captures.send(it)
                assertNull(answers.last("POST /v1/imports/capture").url.query)
            }
    }

    @Test
    fun `a capture refused for want of a yes to AI says so, and any other refusal in the server's words`() = test {
        answers["POST /v1/imports/capture"] = json("""{"code":"ai_sharing_required","message":"Allow it."}""", 403)
        assertEquals(CallResult.Done(CaptureAnswer.SharingNeeded), captures.send(Capture.Text("Dune")))
        answers["POST /v1/imports/capture"] = json("""{"code":"capture_fair_use","message":"That's 30."}""", 429)
        assertEquals(CallResult.Refused("That's 30."), captures.send(Capture.Text("Dune")))
        assertNull("nothing began", jobs())
    }

    @Test
    fun `what is matched and left out changes in its own row`() = test {
        plans.read(id)
        val unmatched = ImportRow.Outcome.unmatched
        val create = ImportRow.Outcome.create
        assertEquals(listOf(create, create, unmatched, unmatched, unmatched), rows())
        answers["POST $path/match-all"] = json(file("import-matched"))
        assertEquals(CallResult.Done(0), plans.guess(id))
        assertEquals(listOf(create, create, create, unmatched, create), rows())
        answers["POST $path/rows/3/resolve"] = json(file("import-resolved"))
        val hit = CatalogHit(MediaType.movie, "Lost", false, ExternalIds(tmdb = "550"))
        assertEquals(CallResult.Done(Unit), plans.match(id, 3, hit))
        assertEquals(List(5) { create }, rows())
        assertEquals(0, plans.detail(id).first()?.job?.stats?.unmatched)
        assertEquals("nothing is in the library yet", 0, answers.count("GET /v1/library/sync"))
        assertEquals(CallResult.Refused("Not found."), plans.leaveOut(id, 2, true))
        assertEquals("""{"leftOut":true}""", answers.last("POST $path/rows/2/left-out").body?.utf8())
    }

    @Test
    fun `approving brings the library and the lists up to date`() = test {
        imports.refresh()
        plans.read(id)
        answers["POST $path/apply"] = json(applied)
        answers["GET $path"] = json(file("import-detail-applied"))
        val job = (plans.approve(id) as CallResult.Done).value
        assertEquals(UUID.fromString("4fced2df-2108-43c4-a8f9-659f8280fa06"), job.actionId)
        assertEquals(ImportJob.State.succeeded, plans.detail(id).first()?.job?.state)
        assertTrue("its rows say what became of them", ImportRow.Outcome.skip in checkNotNull(rows()))
        caughtUp()
    }

    @Test
    fun `an approval whose answer was lost is looked up before it is called a failure`() = test {
        plans.read(id)
        answers["POST $path/apply"] = noAnswer
        assertEquals("it did not get there", CallResult.Offline, plans.approve(id))
        answers["GET $path"] = json(file("import-detail-applied"))
        assertTrue("it did", plans.approve(id) is CallResult.Done)
        caughtUp()
    }

    @Test
    fun `listens never touch the library, and are undone with their import`() = test {
        val listens = file("import-listens")
        val played = UUID.fromString("DBD0783D-7D13-403C-806F-92CFDCA95FF0")
        answers["GET /v1/imports/$played"] = json(listens.replace("planned", "succeeded"))
        val job = Regex("""\{\s+"createdAt".*?\n {2}\}""", RegexOption.DOT_MATCHES_ALL).find(listens)!!.value
        answers["POST /v1/imports/$played/apply"] = json(job.replace("planned", "succeeded"))
        assertTrue(plans.approve(played) is CallResult.Done)
        assertEquals(0, answers.count("GET /v1/library/sync"))
        assertEquals(CallResult.Refused("Not found."), plans.undoListens(played))
        assertTrue(plans.detail(played).first() != null)
    }

    @Test
    fun `a discarded import is gone, also from an answer that began before`() = test {
        imports.refresh()
        plans.read(id)
        val old = CountDownLatch(1)
        answers.held["GET /v1/imports"] = old
        val without = """{"items":[]}"""
        answers.put("GET /v1/imports", json(list), json(without))
        val reading = async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { imports.refresh() }
        while (answers.count("GET /v1/imports") < 2) delay(10)
        answers["DELETE $path"] = MockResponse.Builder().code(204).build()
        assertEquals(CallResult.Done(Unit), plans.discard(id))
        assertEquals(2, jobs()?.size)
        assertNull(plans.detail(id).first())
        old.countDown()
        reading.await()
        assertEquals("the old answer was not believed", 0, jobs()?.size)
    }

    @Test
    fun `nothing of one user's is left for the next`() = test {
        plans.read(id)
        val late = CountDownLatch(1)
        answers.held["GET /v1/imports"] = late
        val reading = async(Dispatchers.Default, CoroutineStart.UNDISPATCHED) { imports.refresh() }
        while (answers.count("GET /v1/imports") == 0) delay(10)
        imports.reset()
        late.countDown()
        reading.await()
        assertNull(jobs())
        assertNull(plans.detail(id).first())
    }

    @Test
    fun `a Stremio code waits, is approved, or ends`() = test {
        val poll = "POST /v1/imports/stremio/link/ABCD"
        answers[poll] = MockResponse.Builder().code(204).build()
        assertEquals(StremioPoll.Pending, stremio.poll("ABCD"))
        answers[poll] = noAnswer
        assertEquals("the next one may get through", StremioPoll.Pending, stremio.poll("ABCD"))
        answers[poll] = json(applied.replace("succeeded", "queued"), code = 202)
        imports.refresh()
        assertEquals(id, (stremio.poll("ABCD") as StremioPoll.Approved).job.id)
        assertEquals(ImportJob.State.queued, jobs()?.first()?.state)
        answers[poll] = refused
        assertEquals(StremioPoll.Ended(CallResult.Refused("Not found.")), stremio.poll("ABCD"))
    }
}

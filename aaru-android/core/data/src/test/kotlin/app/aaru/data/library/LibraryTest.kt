package app.aaru.data.library

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.AaruJson
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.Position
import app.aaru.rules.position
import app.aaru.testing.ApiServerRule
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The real client and the real database, against answers the Go server gave (`src/test/resources`). */
@RunWith(RobolectricTestRunner::class)
class LibraryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val dao = database.library()

    /** The app as it opens: the cache outlives it, its memory does not. */
    private inner class App(on: CoroutineDispatcher = Dispatchers.Default) {
        private val scope = CoroutineScope(SupervisorJob() + on)
        private val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        val synced = SyncedShelf(api, LibraryCache(dao), scope)
        val library = LibraryRepository(api, synced, ShelfWrites(synced, scope))

        val names get() = library.shelf.value.entries.map { it.title.title }.toSet()

        fun entry(title: String) = library.shelf.value.entries.first { it.title.title == title }
    }

    @After
    fun close() = database.close()

    private fun file(name: String) = checkNotNull(javaClass.getResource("/$name")).readText()

    /** The entry as `library-sync.json` has it, answered alone. */
    private fun json(app: App, title: String, change: (String) -> String = { it }) =
        change(AaruJson.encodeToString(app.entry(title)))

    private fun asked() = server.server.takeRequest().let { "${it.method} ${it.url.encodedPath}" to it.body?.utf8() }

    private fun until(what: String, met: suspend () -> Boolean) = runBlocking {
        withTimeout(5_000) { while (!met()) delay(10) }
        assertTrue(what, met())
    }

    private fun synced(): App = App().also {
        server.answer(200, file("library-sync.json"))
        runBlocking { it.library.sync() }
        server.server.takeRequest()
    }

    private fun saved(entries: Int) = until("$entries on disk") { dao.entries().size == entries && dao.token() != null }

    @Test
    fun `what changes before the disk has been read stays changed`() {
        val before = synced()
        val (marked, removed) = before.library.shelf.value.entries.take(2)
        until("all of it on disk") { dao.entries().size == before.names.size }
        val reading = CountDownLatch(1)
        val thread = Executors.newSingleThreadExecutor()
        thread.execute { reading.await() }
        val app = App(on = thread.asCoroutineDispatcher())
        app.synced.writer().put(marked.copy(notes = "At once"))
        app.synced.writer().remove(removed.id)
        reading.countDown()
        until("the rest is read") { app.names == before.names - removed.title.title }
        assertEquals("At once", app.entry(marked.title.title).notes)
        until("the disk follows") { dao.entries().size == app.names.size && dao.entries().any { "At once" in it } }
        val stored = runBlocking { LibraryCache(dao).load() }
        assertEquals(app.library.shelf.value.entries.toSet(), stored.entries.toSet())
        assertNotNull("where the last sync got to", stored.token)
        thread.shutdown()
    }

    @Test
    fun `reads everything the server sends, numbers and an open rewatch included`() {
        val app = synced()
        assertEquals(8, app.names.size)
        assertEquals(BigDecimal("8.5"), app.entry("Piranesi").rating)
        assertEquals(Position.Percent(43), app.entry("Dune").position)
        assertEquals(Position.Chapters(112, null, 12), app.entry("Berserk").position)
        assertEquals(1, app.entry("Dark").activeRun?.progress?.watchedCount)
        val shelf = app.library.shelf.value
        assertTrue(shelf.synced)
        assertFalse(shelf.syncing)
        assertEquals(shelf.entries.sortedByDescending { it.updatedAt }, shelf.entries)
    }

    @Test
    fun `opens with the last library before the network answers, then brings in what changed`() = runBlocking {
        val before = synced()
        saved(8)
        val app = App()
        until("the cached shelf") { app.names.size == 8 }
        assertEquals(before.library.shelf.value.entries.toSet(), app.library.shelf.value.entries.toSet())
        assertFalse("the server has not been asked", app.library.shelf.value.synced)

        server.answer(200, file("library-sync-later.json"))
        app.library.sync()
        assertNotNull("only what changed", server.server.takeRequest().url.queryParameter("since"))
        assertEquals("removed on another device", before.names - "Rainbows Avenue", app.names)
        saved(7)
    }

    @Test
    fun `offline keeps the last library and says why`() = runBlocking {
        synced()
        saved(8)
        val app = App()
        server.server.close()
        app.library.sync()
        val shelf = app.library.shelf.value
        assertEquals(CallResult.Offline, shelf.problem)
        assertEquals(8, shelf.entries.size)
        assertFalse(shelf.syncing)
    }

    @Test
    fun `a change that gets through ends the offline line`() = runBlocking {
        val app = synced()
        server.answer(503, """{"code":"unavailable","message":"Not now."}""")
        app.library.sync()
        assertEquals(CallResult.Refused("Not now."), app.library.shelf.value.problem)
        server.server.takeRequest()

        server.answer(204)
        server.answer(200, file("library-sync-later.json"))
        app.library.remove(app.entry("Piranesi").id)
        until("level with the server again") { app.library.shelf.value.problem == null }
    }

    @Test
    fun `a sync asked for during a sync asks once more`() = runBlocking {
        val app = App()
        server.server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .body(file("library-sync.json"))
                .headersDelay(300, TimeUnit.MILLISECONDS)
                .build()
        )
        server.answer(200, file("library-sync-later.json"))
        val first = async(Dispatchers.Default) { app.library.sync() }
        server.server.takeRequest()
        repeat(3) { launchSync(app) }
        app.library.sync()
        assertEquals("the second answer is in", 7, app.names.size)
        first.await()
        assertEquals(2, server.server.requestCount)
    }

    private fun CoroutineScope.launchSync(app: App) = async(Dispatchers.Default) { app.library.sync() }

    @Test
    fun `an answer for the last user is kept nowhere`() = runBlocking {
        val app = synced()
        saved(8)
        server.server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .body(json(app, "Dune"))
                .headersDelay(300, TimeUnit.MILLISECONDS)
                .build()
        )
        val item = NowItem(app.entry("Dune"), MediaKind.Book)
        val write = async(Dispatchers.Default) { app.library.write(item, NowWrite.Page(10)) }
        server.server.takeRequest()
        app.synced.reset()
        assertEquals("gone at once", Shelf(), app.library.shelf.value)
        write.await()
        assertEquals(Shelf(), app.library.shelf.value)
        until("nothing on disk") { dao.entries().isEmpty() && dao.token() == null }
    }

    @Test
    fun `a step goes to the first watch, or to the open rewatch and never then to the first`() = runBlocking {
        val app = synced()
        val action = UUID.randomUUID()
        fun answer(title: String) = server.server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "application/json")
                .addHeader("Aaru-Action", action.toString().uppercase())
                .body(json(app, title) { it.replace("\"isOwned\":false", "\"isOwned\":true") })
                .build()
        )

        suspend fun write(title: String, kind: MediaKind, step: NowWrite): Pair<String, String?> {
            val item = NowItem(app.entry(title), kind)
            answer(title)
            val result = app.library.write(item, step)
            assertEquals(action, (result as CallResult.Done).value.action)
            assertTrue("the shelf has the answer", app.entry(title).isOwned)
            return asked()
        }
        val severance = app.entry("Severance").id
        assertEquals(
            "PUT /v1/library/items/$severance/episodes/1/4" to """{"watched":true}""",
            write("Severance", MediaKind.Show, NowWrite.Tick(EpisodeRef(1, 4)))
        )
        val dune = app.entry("Dune").id
        assertEquals(
            "PATCH /v1/library/items/$dune" to """{"bookPage":120}""",
            write("Dune", MediaKind.Book, NowWrite.Page(120))
        )
        assertEquals("""{"status":"finished"}""", write("Dune", MediaKind.Book, NowWrite.Finish).second)
        assertEquals("""{"mangaChapter":113}""", write("Berserk", MediaKind.Manga, NowWrite.Chapter(113)).second)

        val run = "/v1/library/items/${app.entry("Dark").id}/runs/${app.entry("Dark").activeRun?.id}"
        assertEquals(
            "PUT $run/episodes/1/2" to """{"watched":true}""",
            write("Dark", MediaKind.Show, NowWrite.Tick(EpisodeRef(1, 2)))
        )
        assertEquals("PATCH $run" to """{"finished":true}""", write("Dark", MediaKind.Show, NowWrite.Finish))
        assertEquals("PATCH $run" to """{"bookPage":3}""", write("Dark", MediaKind.Book, NowWrite.Page(3)))
        assertEquals("PATCH $run" to """{"mangaChapter":3}""", write("Dark", MediaKind.Manga, NowWrite.Chapter(3)))
    }

    @Test
    fun `adds a title, removes one, and a refusal changes nothing`() = runBlocking {
        val app = synced()
        val piranesi = json(app, "Piranesi")
        server.answer(204)
        assertEquals(CallResult.Done(Unit), app.library.remove(app.entry("Piranesi").id))
        assertFalse("Piranesi" in app.names)
        saved(7)
        server.server.takeRequest()

        server.answer(200, piranesi)
        val hit = CatalogHit(MediaType.book, "Piranesi", false, ExternalIds(isbn = "1"), year = 2020)
        app.library.add(hit, LibraryStatus.finished)
        val expected =
            """{"mediaRef":{"type":"book","ids":{"isbn":"1"},"title":"Piranesi","year":2020},"status":"finished"}"""
        assertEquals("POST /v1/library/items" to expected, asked())
        assertTrue("Piranesi" in app.names)
        saved(8)

        server.answer(409, """{"code":"conflict","message":"Not now."}""")
        assertEquals(CallResult.Refused("Not now."), app.library.remove(app.entry("Dune").id))
        assertTrue("Dune" in app.names)
    }

    @Test
    fun `marks a show watched, and undo brings back what was`() = runBlocking {
        val app = synced()
        val severance = json(app, "Severance")
        val id = app.entry("Severance").id
        val action = UUID.randomUUID()
        val journaled = """{"id":"$action","actor":"user","kind":"x","summary":"","itemIds":["$id"],
            "createdAt":"2026-12-24T00:00:00Z"}"""
        val done = severance.replace("in_progress", "finished")
        server.answer(200, """{"entry":$done,"episodes":6,"action":$journaled}""")
        val marked = app.library.markWatched(app.entry("Severance")) as CallResult.Done
        assertEquals(6 to action, marked.value.episodes to marked.value.action)
        assertEquals("POST /v1/library/items/$id/watched", asked().first)
        assertEquals(LibraryStatus.finished, app.entry("Severance").status)

        server.answer(200, journaled)
        server.answer(200, """{"items":[$severance],"deleted":[],"token":"after"}""")
        assertEquals(CallResult.Done(Unit), app.library.undo(action))
        assertEquals(LibraryStatus.inProgress, app.entry("Severance").status)
        assertEquals("POST /v1/actions/$action/undo", asked().first)
        assertEquals("GET /v1/library/sync", asked().first)
    }

    @Test
    fun `an undone add leaves the shelf, and many titles are one more request`() = runBlocking {
        val app = synced()
        val added = app.entry("Arrival").id
        val others = app.names - "Arrival"
        val action = UUID.randomUUID()
        val touched = app.library.shelf.value.entries.joinToString { "\"${it.id}\"" }
        server.answer(
            200,
            """{"id":"$action","actor":"user","kind":"undo","summary":"","itemIds":[$touched],
            "createdAt":"2026-12-24T00:00:00Z"}"""
        )
        server.answer(200, """{"items":[],"deleted":["$added"],"token":"after"}""")
        assertEquals(CallResult.Done(Unit), app.library.undo(action))
        assertEquals(others, app.names)
        assertEquals("the undo and one sync, after the first", 3, server.server.requestCount)
    }

    @Test
    fun `an undo the server refuses says why and asks for nothing more`() = runBlocking {
        val app = synced()
        server.answer(409, """{"code":"conflict","message":"That action was already undone."}""")
        assertEquals(CallResult.Refused("That action was already undone."), app.library.undo(UUID.randomUUID()))
        assertEquals(2, server.server.requestCount)
    }

    @Test
    fun `a film is marked by its status`() = runBlocking {
        val app = synced()
        server.answer(200, json(app, "Arrival") { it.replace("wishlist", "finished") })
        val marked = app.library.markWatched(app.entry("Arrival")) as CallResult.Done
        assertNull("the server named no action", marked.value.action)
        assertEquals("""{"status":"finished"}""", asked().second)
    }

    @Test
    fun `a type added later is kept off the disk, and asked for again next time`() = runBlocking {
        val app = App()
        server.answer(200, file("library-sync.json").replace("\"type\": \"album\"", "\"type\": \"comic\""))
        app.library.sync()
        until("the rest on disk") { dao.entries().size == 7 }
        assertNull(dao.token())
    }

    @Test
    fun `a cache that cannot be read is no library, not a crash`() = runBlocking {
        dao.save(listOf(CachedEntry("1", """{"id":"1"}""")), emptyList(), "old")
        val app = App()
        server.answer(200, file("library-sync.json"))
        app.library.sync()
        assertNull("everything is asked for", server.server.takeRequest().url.queryParameter("since"))
        assertEquals(8, app.names.size)
    }

    @Test
    fun `reads what airs next`() = runBlocking {
        server.answer(200, file("library-watching.json"))
        val app = App()
        val watching = app.library.watching() as CallResult.Done
        assertEquals(6, watching.value.first { it.entry.title.title == "Severance" }.remainingCount)
        assertTrue("what the shelf does not hold is not put on it", app.names.isEmpty())
    }

    @Test
    fun `what was only read brings the shelf up to date, and is not a change`() = runBlocking {
        val app = synced()
        val before = app.library.shelf.value
        val old = app.entry("Severance")
        val aired = old.copy(
            progress = old.progress?.copy(airedCount = 10),
            watchedEpisodes = emptyList(),
            inBacklog = true
        )
        app.synced.writer().refresh(listOf(aired))
        assertEquals(10, app.entry("Severance").progress?.airedCount)
        assertTrue(app.entry("Severance").inBacklog)
        assertNull("the shelf keeps no episodes", app.entry("Severance").watchedEpisodes)
        assertEquals(before.changes, app.library.shelf.value.changes)
        until("the disk follows") { dao.entries().any { "\"airedCount\":10" in it } }
    }

    @Test
    fun `what was only read never undoes a later write or brings a removed title back`() = runBlocking {
        val app = synced()
        val old = app.entry("Severance")
        val gone = app.entry("Dune")
        val later = old.copy(progress = old.progress?.copy(watchedCount = 4), updatedAt = old.updatedAt.plusSeconds(5))
        val writer = app.synced.writer()
        writer.put(later)
        writer.remove(gone.id)
        writer.refresh(listOf(old, gone))
        assertEquals(4, app.entry("Severance").progress?.watchedCount)
        assertFalse("Dune" in app.names)
        app.synced.reset()
        writer.refresh(listOf(old))
        assertEquals("another user's", emptySet<String>(), app.names)
    }
}

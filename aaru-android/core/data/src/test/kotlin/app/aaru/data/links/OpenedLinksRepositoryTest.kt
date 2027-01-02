package app.aaru.data.links

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.ShareKind
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.testing.ApiServerRule
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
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
class OpenedLinksRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var token: String? = "t1"
    private val ended = mutableListOf<String>()
    private val links by lazy {
        val api = AaruClient.api(server.url, AaruClient.http(server.url, { token }, { ended += it }))
        val synced = SyncedShelf(api, LibraryCache(database.library()), scope)
        OpenedLinksRepository(api, synced, ShelfWrites(synced, scope))
    }

    private fun request(): RecordedRequest = checkNotNull(server.server.takeRequest(5, TimeUnit.SECONDS))

    private fun asked() = request().run { "$method $target ${body?.utf8().orEmpty()}".trim() }

    @After
    fun close() = database.close()

    @Test
    fun `a share opens signed out, without a session and without ending one`() {
        token = null
        server.answer(200, """{"kind":"title","unavailable":false,"title":$DUNE}""")
        val found = runBlocking { links.share("Ab3dE9") } as LinkAnswer.Found
        assertEquals(ShareKind.title, found.value.kind)
        assertEquals("Dune", found.value.title?.title)
        assertNull(found.value.from)
        val request = request()
        assertEquals("GET /v1/shares/Ab3dE9", "${request.method} ${request.target}")
        assertNull(request.headers["Authorization"])
        server.answer(401, """{"code":"unauthorized","message":"No."}""")
        assertEquals(LinkAnswer.NotFound(401), runBlocking { links.share("Ab3dE9") })
        assertEquals(emptyList<String>(), ended)
    }

    @Test
    fun `a link that is no good is told from a server that could not say`() {
        server.answer(404, """{"code":"not_found","message":"Not found."}""")
        assertEquals(LinkAnswer.NotFound(404), runBlocking { links.invite("Ab3dE9") })
        server.answer(500, "<html>")
        assertEquals(LinkAnswer.NotFound(500), runBlocking { links.invite("Ab3dE9") })
        server.answer(200, "<html>")
        assertEquals(LinkAnswer.NotFound(null), runBlocking { links.invite("Ab3dE9") })
        server.server.close()
        assertEquals(LinkAnswer.NotFound(null), runBlocking { links.invite("Ab3dE9") })
    }

    @Test
    fun `an invite says who sent it, its title, and where the user stands with them`() {
        server.answer(
            200,
            """{"inviter":$ANA,"expiresAt":"2027-01-16T10:00:00Z","title":$DUNE,"relationship":"incoming"}"""
        )
        val found = runBlocking { links.invite("Ab3dE9") } as LinkAnswer.Found
        assertEquals("ana", found.value.inviter.handle)
        assertEquals("Dune", found.value.title?.title)
        assertEquals(InvitePreview.Relationship.incoming, found.value.relationship)
        assertEquals("GET /v1/invites/Ab3dE9", asked())
    }

    @Test
    fun `a user without a handle claims one`() {
        server.answer(200, me())
        assertEquals(CallResult.Done(false), runBlocking { links.hasHandle() })
        server.answer(200, me(""","handle":"rui"}"""))
        assertEquals(CallResult.Done(true), runBlocking { links.hasHandle() })
        repeat(2) { asked() }
        server.answer(200, me(""","handle":"rui"}"""))
        assertEquals(CallResult.Done(Unit), runBlocking { links.claimHandle(" @Rui ") })
        assertEquals("""PUT /v1/me/profile {"handle":"rui"}""", asked())
        server.answer(409, """{"code":"handle_taken","message":"That handle is taken."}""")
        assertEquals(CallResult.Refused("That handle is taken."), runBlocking { links.claimHandle("ana") })
    }

    @Test
    fun `an accepted invite brings its title to the shelf, and one without leaves it alone`() {
        server.answer(200, """{"friend":$ANA,"titleAdded":false}""")
        val plain = runBlocking { links.accept("Ab3dE9", addTitle = false) } as CallResult.Done
        assertEquals("ana", plain.value.friend.handle)
        assertEquals("""POST /v1/social/invites/Ab3dE9/redeem {"addTitle":false}""", asked())
        assertEquals(1, server.server.requestCount)
        server.answer(200, """{"friend":$ANA,"titleAdded":true}""")
        server.answer(500)
        runBlocking { links.accept("Ab3dE9", addTitle = true) }
        assertEquals("""POST /v1/social/invites/Ab3dE9/redeem {"addTitle":true}""", asked())
        val sync = asked()
        assertTrue(sync, sync.startsWith("GET /v1/library"))
    }

    private fun me(rest: String = "}") =
        """{"userId":"438868CD-F89D-45E0-BA48-51E3CE9543DC","providers":["email"]$rest"""

    private companion object {
        const val ANA = """{"userId":"438868CD-F89D-45E0-BA48-51E3CE9543DD","handle":"ana","displayName":"Ana"}"""
        const val DUNE = """{"id":"00000000-0000-0000-0000-000000000009","type":"movie","title":"Dune",
            "isAnime":false,"ids":{"tmdb":"438631"}}"""
    }
}

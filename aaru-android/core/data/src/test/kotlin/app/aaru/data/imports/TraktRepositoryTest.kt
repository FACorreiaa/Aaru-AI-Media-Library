package app.aaru.data.imports

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.aaru.api.AaruClient
import app.aaru.api.generated.models.TraktConnection
import app.aaru.data.CallResult
import app.aaru.data.library.LibraryCache
import app.aaru.data.library.LibraryDatabase
import app.aaru.data.library.ShelfWrites
import app.aaru.data.library.SyncedShelf
import app.aaru.testing.ApiServerRule
import app.cash.turbine.test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TraktRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    private val database = Room
        .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), LibraryDatabase::class.java)
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val trakt by lazy {
        val api = AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { }))
        TraktRepository(api, ShelfWrites(SyncedShelf(api, LibraryCache(database.library()), scope), scope))
    }

    @After
    fun close() = database.close()

    @Test
    fun `the page leads back to the app`(): Unit = runBlocking {
        server.answer(200, """{"authorizeUrl":"https://trakt.tv/oauth/authorize?state=a"}""")
        assertEquals(CallResult.Done("https://trakt.tv/oauth/authorize?state=a"), trakt.page())
        assertEquals("""{"returnTo":"aaru://settings/trakt"}""", server.server.takeRequest().body?.utf8())
        server.answer(503, """{"code":"trakt_unavailable","message":"Trakt is not available on this server yet."}""")
        assertEquals(CallResult.Refused("Trakt is not available on this server yet."), trakt.page())
    }

    @Test
    fun `it is connected when the server says so, and not after it was disconnected`(): Unit = runBlocking {
        assertNull(trakt.connection.first())
        server.answer(200, """{"connected":true,"username":"ann"}""")
        trakt.refresh()
        assertEquals(TraktConnection(true, "ann"), trakt.connection.first())
        server.answer(500, "")
        trakt.refresh()
        assertEquals("a failure says nothing", TraktConnection(true, "ann"), trakt.connection.first())
        server.answer(204, "")
        assertEquals(CallResult.Done(Unit), trakt.disconnect())
        assertEquals(TraktConnection(false), trakt.connection.first())
        trakt.reset()
        assertNull(trakt.connection.first())
    }

    @Test
    fun `only a failure is worth a word`(): Unit = runBlocking {
        trakt.failures.test {
            listOf("connected", "denied", null, "anything").forEach(trakt::returned)
            expectNoEvents()
            trakt.returned("failed")
            awaitItem()
        }
        assertNull("nobody's word but the server's", trakt.connection.first())
    }
}

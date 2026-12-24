package app.aaru.data.catalog

import app.aaru.api.AaruClient
import app.aaru.data.CallResult
import app.aaru.rules.MediaKind
import app.aaru.testing.ApiServerRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CatalogRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    @Test
    fun `asks for one kind by the server's name for it, or for all`() = runBlocking {
        val catalog = CatalogRepository(AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })))
        val asked = (listOf(null) + MediaKind.entries).map { kind ->
            server.answer(200, """{"items":[],"incomplete":true,"notice":"AniList is down."}""")
            val found = catalog.search("spider-man & co", kind) as CallResult.Done
            assertEquals("AniList is down.", found.value.notice)
            val url = server.server.takeRequest().url
            assertEquals("spider-man & co", url.queryParameter("q"))
            url.queryParameter("type")
        }
        assertEquals(listOf("all", "movie", "show", "anime", "manga", "book", "album"), asked)
    }
}

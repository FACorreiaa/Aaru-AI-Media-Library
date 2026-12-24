package app.aaru.data.history

import app.aaru.api.AaruClient
import app.aaru.data.CallResult
import app.aaru.testing.ApiServerRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Against an answer the Go server gave (`src/test/resources/actions.json`). */
class JournalTest {
    @get:Rule
    val server = ApiServerRule()

    @Test
    fun `reads as many actions as the server gives, newest first`() = runBlocking {
        val journal = JournalRepository(AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })))
        server.answer(200, checkNotNull(javaClass.getResource("/actions.json")).readText())
        val actions = (journal.actions() as CallResult.Done).value
        val summaries = actions.map { it.summary }
        assertEquals(listOf("Undid: Removed Arrival", "Removed Arrival"), summaries.drop(1).take(2))
        assertEquals(actions.sortedByDescending { it.createdAt }, actions)
        val url = server.server.takeRequest().url
        assertEquals("/v1/actions?limit=200", "${url.encodedPath}?${url.encodedQuery}")
    }
}

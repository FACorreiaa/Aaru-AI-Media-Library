package app.aaru.data.books

import app.aaru.api.AaruClient
import app.aaru.data.CallResult
import app.aaru.testing.ApiServerRule
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BooksYearTest {
    @get:Rule
    val server = ApiServerRule()

    private val api by lazy { AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })) }

    @Test
    fun `it is the year where the user is, not in UTC`() {
        val week = checkNotNull(javaClass.getResource("/home-week.json")).readText()
        server.answer(200, week.replace(Regex(""""booksFinished"\s*:\s*\d+"""), """"booksFinished":7"""))
        val clock = Clock.fixed(Instant.parse("2027-01-01T02:00:00Z"), ZoneId.of("America/New_York"))
        assertEquals(CallResult.Done(7), runBlocking { BooksYearRepository(api, clock).read() })
        assertEquals("/v1/me/stats?year=2026&tz=America%2FNew_York", server.server.takeRequest().target)
    }
}

package app.aaru.api

import app.aaru.testing.ApiServerRule
import java.time.OffsetDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The server refuses a time without seconds, and Kotlin leaves them out at midnight. */
class TimesInQueriesTest {
    @get:Rule
    val server = ApiServerRule()

    @Test
    fun `midnight is sent with its seconds`() = runTest {
        server.answer(200, """{"items":[]}""")
        val midnight = OffsetDateTime.parse("2026-12-21T00:00:00-05:00")
        AaruClient.api(
            server.url,
            AaruClient.http(server.url, {
                null
            }, { })
        ).getCalendar(midnight, midnight.plusDays(1))
        val asked = server.server.takeRequest().url
        assertEquals("2026-12-21T00:00:00-05:00", asked.queryParameter("from"))
        assertEquals("2026-12-22T00:00:00-05:00", asked.queryParameter("to"))
    }
}

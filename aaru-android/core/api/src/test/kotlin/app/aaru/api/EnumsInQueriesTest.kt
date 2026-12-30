package app.aaru.api

import app.aaru.api.generated.DefaultApi.KindGetDiscoverSeason
import app.aaru.api.generated.DefaultApi.SeasonGetDiscoverSeason
import app.aaru.testing.ApiServerRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Retrofit sends an enum's `toString()`, and Kotlin's own is the name in the code: `showsNew`. */
class EnumsInQueriesTest {
    @get:Rule
    val server = ApiServerRule()

    @Test
    fun `a choice in a query is sent as the server names it`() = runTest {
        server.answer(422)
        AaruClient
            .api(server.url, AaruClient.http(server.url, { null }, { }))
            .getDiscoverSeason(KindGetDiscoverSeason.showsNew, SeasonGetDiscoverSeason.fall, 2026)
        val asked = server.server.takeRequest().url
        assertEquals("shows_new", asked.queryParameter("kind"))
        assertEquals("fall", asked.queryParameter("season"))
    }
}

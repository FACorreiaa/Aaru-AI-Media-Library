package app.aaru.data.listens

import app.aaru.api.AaruClient
import app.aaru.data.CallResult
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import app.aaru.testing.ApiServerRule
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The real client against a stand-in server. */
class ListenRepositoryTest {
    @get:Rule
    val server = ApiServerRule()

    /** New Year's Eve in UTC, and already 2027 where the user is. */
    private val clock = Clock.fixed(Instant.parse("2026-12-31T16:00:00Z"), ZoneId.of("Asia/Tokyo"))
    private val listens by lazy {
        ListenRepository(AaruClient.api(server.url, AaruClient.http(server.url, { "t1" }, { })), clock)
    }

    /** What was asked for, whatever order its parts came in. */
    private fun asked() = checkNotNull(server.server.takeRequest(5, TimeUnit.SECONDS)).url.run {
        encodedPath to queryParameterNames.associateWith { queryParameter(it) }
    }

    @Test
    fun `the log comes fifty at a time, each page from where the one before ended`() {
        server.answer(200, """{"items":[$LISTEN],"next":"2026-12-30T14:05:00Z"}""")
        server.answer(200, """{"items":[]}""")
        val first = (runBlocking { listens.recent() } as CallResult.Done).value
        assertEquals(OffsetDateTime.parse("2026-12-30T14:05:00Z"), first.next)
        assertEquals("mb1", first.items.single().albumRef?.ids?.musicbrainz)
        val last = (runBlocking { listens.recent(first.next) } as CallResult.Done).value
        assertNull(last.next)
        assertEquals("/v1/me/listens" to mapOf("limit" to "50"), asked())
        assertEquals("/v1/me/listens" to mapOf("limit" to "50", "before" to "2026-12-30T14:05:00Z"), asked())
    }

    @Test
    fun `the top twenty are asked for by the user's own days, and a year by its number there`() {
        repeat(4) { server.answer(200, TOP) }
        fun query(by: String, span: Pair<String, String>) =
            "/v1/me/listens/top" to mapOf("by" to by, span, "tz" to "Asia/Tokyo", "limit" to "20")

        val rows = runBlocking { listens.top(ListenRank.Artists, ListenSpan.Week) }
        assertEquals(3, (rows as CallResult.Done).value.single().count)
        assertEquals(query("artist", "span" to "last7"), asked())
        runBlocking { listens.top(ListenRank.Tracks, ListenSpan.Month) }
        assertEquals(query("track", "span" to "last30"), asked())
        runBlocking { listens.top(ListenRank.Albums, ListenSpan.Year) }
        assertEquals(query("album", "year" to "2027"), asked())
        runBlocking { listens.top(ListenRank.Albums, ListenSpan.All) }
        assertEquals(query("album", "span" to "all"), asked())
    }

    private companion object {
        const val TOP = """{"by":"artist","span":"last7","year":2027,"timeZone":"Asia/Tokyo","listens":3,"minutes":12,
            "items":[{"artist":"Radiohead","count":3,"minutes":12}]}"""
        const val LISTEN = """{"id":"L1","listenedAt":"2026-12-30T14:05:00Z","artist":"Radiohead","track":"Nude",
            "albumRef":{"type":"album","ids":{"musicbrainz":"mb1"}}}"""
    }
}

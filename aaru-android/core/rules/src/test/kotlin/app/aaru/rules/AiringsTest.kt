package app.aaru.rules

import java.time.OffsetDateTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class AiringsTest {
    /** Already the 22nd in UTC. */
    private val honolulu = ZonedDateTime.parse("2026-10-21T18:00:00-10:00[Pacific/Honolulu]")

    @Test
    fun `a date alone is that date everywhere, and a time is the user's day`() {
        val dated = airing(1, "2026-10-21T00:00:00Z", known = false)
        val timed = airing(2, "2026-10-22T05:00:00Z")
        val tomorrow = airing(3, "2026-10-22T00:00:00Z", known = false)
        assertEquals(listOf(dated, timed), listOf(tomorrow, timed, dated).airingToday(honolulu))
    }

    @Test
    fun `from today on, unwatched, by day, with no known time first`() {
        val gone = airing(1, "2026-10-20T00:00:00Z", known = false)
        val seen = airing(2, "2026-10-22T05:00:00Z", watched = true)
        val late = airing(3, "2026-10-22T08:00:00Z")
        val soon = airing(4, "2026-10-22T05:00:00Z")
        val dated = airing(5, "2026-10-21T00:00:00Z", known = false)
        val next = airing(6, "2026-10-23T00:00:00Z", known = false)
        assertEquals(listOf(dated, soon, late, next), listOf(next, late, gone, soon, seen, dated).upcoming(honolulu))
    }

    @Test
    fun `asks from Monday, and on a Monday from the day before`() {
        fun window(now: String) = AiringWindow.of(ZonedDateTime.parse(now))
        assertEquals(
            AiringWindow(
                OffsetDateTime.parse("2026-10-19T00:00-10:00"),
                OffsetDateTime.parse("2026-11-04T00:00-10:00")
            ),
            AiringWindow.of(honolulu)
        )
        assertEquals(
            OffsetDateTime.parse("2026-10-18T00:00+01:00"),
            window("2026-10-19T09:00:00+01:00[Europe/Lisbon]").from
        )
    }
}

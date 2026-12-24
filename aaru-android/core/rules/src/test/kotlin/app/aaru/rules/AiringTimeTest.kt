package app.aaru.rules

import java.time.OffsetDateTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class AiringTimeTest {
    private val now = ZonedDateTime.parse("2026-12-24T22:30:00-05:00[America/New_York]")

    private fun at(time: String, known: Boolean = true) = AiringTime.of(OffsetDateTime.parse(time), known, now)

    @Test
    fun `an exact time counts down, then names the day`() {
        assertEquals(AiringTime.Minutes(1), at("2026-12-24T22:30:20-05:00"))
        assertEquals(AiringTime.Minutes(59), at("2026-12-24T23:29:00-05:00"))
        assertEquals(AiringTime.Hours(1), at("2026-12-24T23:30:00-05:00"))
        assertEquals(AiringTime.Hours(11), at("2026-12-25T10:29:00-05:00"))
        assertEquals(AiringTime.Tomorrow, at("2026-12-25T10:30:00-05:00"))
        assertEquals("on the user's calendar, not in UTC", AiringTime.Tomorrow, at("2026-12-26T03:00:00Z"))
        assertEquals(AiringTime.Today, at("2026-12-24T20:00:00-05:00"))
        assertEquals(AiringTime.Days(7), at("2026-12-31T20:00:00-05:00"))
    }

    @Test
    fun `a date alone is that date everywhere`() {
        assertEquals(AiringTime.Tomorrow, at("2026-12-25T00:00:00Z", known = false))
        assertEquals(AiringTime.Today, at("2026-12-24T00:00:00Z", known = false))
        assertEquals(AiringTime.Days(2), at("2026-12-26T00:00:00Z", known = false))
    }
}

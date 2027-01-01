package app.aaru.rules

import app.aaru.api.generated.models.SportEventStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportEventsTest {
    private val start = Instant.parse("2026-12-19T15:00:00Z")

    @Test
    fun `a minute is marked as one, and a period stays as it is given`() {
        fun clock(progress: String?) = match(SportEventStatus.live, progress = progress).clock
        assertEquals(listOf("67′", "45+2′", "HT", "Q3"), listOf("67", " 45+2 ", "HT", "Q3").map(::clock))
        assertNull(clock(null))
        assertNull(clock("  "))
    }

    @Test
    fun `a match is due from its start, for three hours`() {
        fun due(afterMinutes: Long, status: SportEventStatus = SportEventStatus.scheduled) =
            match(status).isLiveOrDue(start.plusSeconds(afterMinutes * 60))
        assertFalse(due(-1))
        assertTrue(due(0))
        assertTrue(due(179))
        assertFalse(due(180))
        assertFalse("it was put off", due(5, SportEventStatus.postponed))
        assertTrue("it is live, whenever it began", due(600, SportEventStatus.live))
        assertFalse("nobody knows when", match(startsAt = null).isLiveOrDue(start))
    }

    @Test
    fun `a match is on the day it starts where the user is, or the day it is announced for`() {
        val late = match(startsAt = "2026-12-19T22:00:00Z")
        assertEquals(LocalDate.of(2026, 12, 20), late.dayIn(ZoneId.of("Asia/Tokyo")))
        assertEquals(LocalDate.of(2026, 12, 19), late.dayIn(ZoneId.of("America/Los_Angeles")))
        assertEquals(LocalDate.of(2026, 12, 19), match(startsAt = null).dayIn(ZoneId.of("Asia/Tokyo")))
        assertNull(match(startsAt = null).copy(day = "soon").dayIn(ZoneId.of("UTC")))
    }

    @Test
    fun `a match has a winner once it is over, and not on a draw`() {
        val won = match(SportEventStatus.finished, 1 to 2)
        assertEquals("Chelsea", won.winner?.name)
        assertEquals("Arsenal", match(SportEventStatus.finished, 3 to 2).winner?.name)
        assertNull(match(SportEventStatus.finished, 2 to 2).winner)
        assertNull(match(SportEventStatus.live, 3 to 2).winner)
        assertNull(match(SportEventStatus.finished).winner)
        assertTrue(won.hasScore && match(SportEventStatus.live).hasScore)
        assertFalse(match().hasScore)
    }

    @Test
    fun `a card has no sides`() {
        assertTrue(match().copy(home = null, away = null).isCard)
        assertFalse(match().copy(away = null).isCard)
    }

    @Test
    fun `a sport is known by the provider's name for it, and any other has a symbol too`() {
        assertEquals(
            listOf(Sport.Soccer, Sport.Football, Sport.Hockey, Sport.Fighting, Sport.Other, Sport.Other),
            listOf("Soccer", "American Football", "ice hockey", "Fighting", "Darts", null).map(Sport::of)
        )
    }

    @Test
    fun `days reach a year either way from today`() {
        val days = sportDays(LocalDate.of(2026, 12, 19))
        assertEquals(LocalDate.of(2025, 12, 18), days.first)
        assertEquals(LocalDate.of(2027, 12, 20), days.last)
    }
}

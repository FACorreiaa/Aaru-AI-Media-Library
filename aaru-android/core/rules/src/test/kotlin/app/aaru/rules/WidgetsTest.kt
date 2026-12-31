package app.aaru.rules

import app.aaru.api.generated.models.StreakDayState
import app.aaru.api.generated.models.StreakState
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetsTest {
    /** A Wednesday. */
    private fun at(time: String) = ZonedDateTime.parse("2026-10-21T$time+01:00[Europe/Lisbon]")

    private val tonight = airing(1, "2026-10-21T20:00:00Z")

    @Test
    fun `counts down to an exact time under a day away`() {
        assertEquals(Countdown(tonight, Countdown.Time.Soon), Countdown.of(listOf(tonight), at("20:59:59")))
        val friday = airing(2, "2026-10-23T20:00:00Z")
        val time = Countdown.of(listOf(friday), at("20:00:00"))?.time
        assertTrue("more than a day: the day and the clock", time is Countdown.Time.On)
    }

    @Test
    fun `what has just aired is news for an hour, before anything to come`() {
        val later = airing(2, "2026-10-21T21:30:00Z")
        val both = listOf(later, tonight)
        assertEquals(Countdown(tonight, Countdown.Time.Out), Countdown.of(both, at("21:00:00")))
        assertEquals(Countdown(tonight, Countdown.Time.Out), Countdown.of(both, at("21:59:59")))
        assertEquals(Countdown(later, Countdown.Time.Soon), Countdown.of(both, at("22:00:00")))
    }

    @Test
    fun `a date alone counts for its whole day, and never as out now`() {
        val today = airing(1, "2026-10-21T00:00:00Z", known = false)
        val shown = Countdown.of(listOf(today), at("23:59:00"))
        assertEquals(today, shown?.airing)
        assertTrue(shown?.time is Countdown.Time.On)
        assertNull(Countdown.of(listOf(today), at("00:00:00").plusDays(1)))
    }

    @Test
    fun `what was watched is not counted down to`() {
        assertNull(Countdown.of(listOf(tonight.copy(watched = true)), at("20:00:00")))
        assertNull(Countdown.of(emptyList(), at("20:00:00")))
    }

    @Test
    fun `the week starts on Monday and keeps each day's episodes in order`() {
        val sunday = airing(1, "2026-10-25T22:00:00Z")
        val monday = airing(2, "2026-10-19T00:00:00Z", known = false)
        val late = airing(3, "2026-10-21T21:00:00Z", watched = true)
        val nextWeek = airing(4, "2026-10-26T12:00:00Z")
        val week = weekOf(listOf(nextWeek, late, sunday, tonight, monday), at("09:00:00"))
        assertEquals(LocalDate.parse("2026-10-19"), week.first().date)
        assertEquals(listOf(2), week.indices.filter { week[it].isToday })
        assertEquals(listOf(monday), week[0].airings)
        assertEquals("what was watched stays", listOf(tonight, late), week[2].airings)
        assertEquals(listOf(sunday), week[6].airings)
        assertEquals("next week is not in it", 4, week.sumOf { it.airings.size })
    }

    @Test
    fun `a widget changes a day before an episode, when it airs, an hour later, and at midnight`() {
        fun next(now: ZonedDateTime) = nextWidgetChange(listOf(tonight), now)
        assertEquals(Instant.parse("2026-10-20T20:00:00Z"), next(at("20:00:00").minusDays(1)))
        assertEquals(Instant.parse("2026-10-21T20:00:00Z"), next(at("09:00:00")))
        assertEquals(Instant.parse("2026-10-21T21:00:00Z"), next(at("21:00:00")))
        assertEquals("the user's midnight", Instant.parse("2026-10-21T23:00:00Z"), next(at("22:00:00")))
        val quiet = listOf(tonight.copy(watched = true), tonight.copy(airTimeKnown = false))
        assertEquals(Instant.parse("2026-10-21T23:00:00Z"), nextWidgetChange(quiet, at("09:00:00")))
    }

    @Test
    fun `midnight is the clock's, when it moves too`() {
        val change = ZonedDateTime.parse("2026-10-25T00:30:00+01:00[Europe/Lisbon]")
        assertEquals(Instant.parse("2026-10-26T00:00:00Z"), nextWidgetChange(emptyList(), change))
    }

    private fun streak(current: Int, today: Boolean, vararg active: String) = StreakState(
        current = current,
        longest = 12,
        today = today,
        days = (15..21).map { LocalDate.of(2026, 10, it) }.map { StreakDayState(it, it.toString() in active) }
    )

    @Test
    fun `a streak read yesterday stands today, and ends the day after`() {
        val kept = streak(2, today = true, "2026-10-20", "2026-10-21")
        val asRead = kept.on(LocalDate.parse("2026-10-21"))
        assertEquals(2, asRead.current)
        assertTrue(asRead.today)
        val nextDay = kept.on(LocalDate.parse("2026-10-22"))
        assertEquals(2, nextDay.current)
        assertFalse(nextDay.today)
        assertEquals(0, kept.on(LocalDate.parse("2026-10-23")).current)
        assertEquals("the longest is the server's", 12, nextDay.longest)
    }

    @Test
    fun `a run longer than the week is known whole`() {
        val long = streak(
            current = 9,
            today = false,
            "2026-10-15",
            "2026-10-16",
            "2026-10-17",
            "2026-10-18",
            "2026-10-19",
            "2026-10-20"
        )
        assertEquals(9, long.on(LocalDate.parse("2026-10-21")).current)
    }

    @Test
    fun `the seven days move with today`() {
        val kept = streak(2, today = true, "2026-10-16", "2026-10-20", "2026-10-21")
        assertEquals(
            listOf(false, true, false, false, false, true, true),
            kept.week(LocalDate.parse("2026-10-21"))
        )
        assertEquals(
            listOf(true, false, false, false, true, true, false),
            kept.week(LocalDate.parse("2026-10-22"))
        )
        assertEquals(List(7) { false }, streak(0, today = false).week(LocalDate.parse("2026-10-21")))
    }
}

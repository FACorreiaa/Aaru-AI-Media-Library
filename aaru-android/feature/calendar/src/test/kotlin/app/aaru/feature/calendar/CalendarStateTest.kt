package app.aaru.feature.calendar

import app.aaru.data.CallResult
import app.aaru.data.calendar.Airings
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarView
import app.aaru.rules.DaySpan
import app.aaru.rules.weekFrom
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarStateTest {
    private fun date(text: String) = LocalDate.parse(text)

    private val week = weekFrom(date("2026-12-21"))

    @Test
    fun `nothing airs only on days that have loaded`() {
        assertEquals(Standing.Loading, state(airings = Airings()).standing(week))
        assertEquals(Standing.Failed(CallResult.Offline), state(airings = offline).standing(week))
        assertEquals(Standing.Loading, state(airings = offline.copy(loading = true)).standing(week))
        val part = Airings(entries, DaySpan(week.first, week.last.minusDays(1)))
        assertEquals("a day short of it", Standing.Loading, state(airings = part).standing(week))
        assertEquals(Standing.Empty(filtered = false), state(airings = loaded(emptyList())).standing(week))
        assertEquals(Standing.Full, state().standing(week))
    }

    @Test
    fun `what the filters hide is told from what does not air`() {
        val finales = state(filter = CalendarFilter(episodes = CalendarFilter.Episodes.Finales))
        assertEquals(Standing.Full, finales.standing(week))
        assertEquals(Standing.Empty(filtered = true), finales.standing(DaySpan(week.first, date("2026-12-23"))))
        assertEquals(Standing.Empty(filtered = false), finales.standing(DaySpan(week.first, week.first)))
        val anime = state(CalendarView.Missed, filter = CalendarFilter(kind = CalendarFilter.Kind.Anime))
        assertEquals("a date alone has aired from midnight UTC", Standing.Full, anime.missedStanding())
        assertEquals(Standing.Empty(filtered = true), finales.missedStanding())
        assertEquals(Standing.Empty(filtered = false), state(airings = loaded(listOf(severance))).missedStanding())
    }

    @Test
    fun `what was missed is of four weeks, whatever else is loaded`() {
        fun on(day: String) = andor.copy(airsAt = OffsetDateTime.parse("${day}T00:00:00Z"))
        val missed = { day: String -> state(airings = loaded(listOf(on(day)))).missed.size }
        assertEquals(listOf(0, 1, 1), listOf("2026-11-25", "2026-11-26", "2026-12-24").map(missed))
        assertEquals("tomorrow's date, which UTC has reached", 0, missed("2026-12-25"))
        assertEquals(
            Standing.Empty(filtered = false),
            state(airings = loaded(listOf(on("2026-11-25")))).missedStanding()
        )
    }

    @Test
    fun `an older load says so only over the days it has`() {
        assertEquals(CallResult.Offline, state(airings = loaded().copy(problem = CallResult.Offline)).behind)
        assertNull(state(airings = offline).behind)
        assertNull(state().behind)
    }

    @Test
    fun `a date alone is on its own day, west of UTC too`() {
        assertEquals(
            listOf("Frieren: Beyond Journey's End", "Slow Horses", "The Pitt"),
            state().on(today).map {
                it.title.title
            }
        )
        assertEquals(listOf(andor), state().on(date("2026-12-26")))
    }

    @Test
    fun `what is open stays as it was last seen when it has left the calendar`() {
        assertEquals(pitt, state(airings = loaded(emptyList()), opened = pitt).opened)
        val ticked = pitt.copy(watched = true)
        assertEquals(ticked, state(airings = loaded(listOf(ticked)), opened = pitt).opened)
    }

    @Test
    fun `weeks move the day with them, and months open on today or their first day`() {
        val place = Place(today)
        assertEquals(date("2026-12-21"), place.week)
        val next = place.step(CalendarView.Week, 1, today)
        assertEquals(date("2026-12-31") to date("2026-12-28"), next.day to next.week)
        val january = place.step(CalendarView.Month, 1, today)
        assertEquals(date("2027-01-01") to YearMonth.of(2027, 1), january.day to january.month)
        assertEquals(today, january.step(CalendarView.Month, -1, today).day)
        assertEquals(place, place.step(CalendarView.Missed, 1, today))
        assertTrue(place.isAt(today, CalendarView.Month))
        assertFalse(next.isAt(today, CalendarView.Week))
    }

    @Test
    fun `a day of the grid keeps its month, and a day of the strip takes its own`() {
        val spill = date("2027-01-02")
        assertEquals(YearMonth.of(2026, 12), Place(today).select(CalendarView.Month, spill).month)
        assertEquals(YearMonth.of(2027, 1), Place(today).select(CalendarView.Week, spill).month)
        assertEquals("the week it is in", date("2026-12-28"), Place(today).swiped(spill).week)
    }

    @Test
    fun `a week that starts on another day stays while the day is in it`() {
        val place = Place(today).nudge(1)
        assertEquals(date("2026-12-22") to date("2026-12-25"), place.week to place.day)
        assertEquals(date("2026-12-22"), place.swiped(date("2026-12-28")).week)
        assertEquals(date("2026-12-28"), place.swiped(date("2026-12-29")).week)
    }
}

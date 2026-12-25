package app.aaru.rules

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The web's own cases (`aaru-client/src/lib/calendar/model.test.ts`), so the clients agree. */
class DaySpanTest {
    private fun day(text: String) = LocalDate.parse(text)

    @Test
    fun `a week starts on a Monday, across months and a change of the clocks`() {
        assertEquals(day("2026-10-12"), mondayOf(day("2026-10-15")))
        assertEquals(day("2026-10-12"), mondayOf(day("2026-10-12")))
        val week = weekFrom(day("2026-10-26")).days
        assertEquals(7, week.distinct().size)
        assertEquals(day("2026-11-01"), week.last())
    }

    @Test
    fun `a month is its whole weeks, four to six of them`() {
        fun weeks(month: String) = monthGrid(YearMonth.parse(month)).days.size / 7
        assertEquals(DaySpan(day("2026-09-28"), day("2026-11-01")), monthGrid(YearMonth.parse("2026-10")))
        assertEquals(5, weeks("2026-10"))
        assertEquals(6, weeks("2026-08"))
        assertEquals("a February that starts on a Monday", 4, weeks("2027-02"))
    }

    @Test
    fun `a request has a day to spare on either side, and is never over six weeks`() {
        val week = weekFrom(day("2026-10-12")).requests().single()
        assertEquals("2026-10-11T00:00Z" to "2026-10-20T00:00Z", week.from.toString() to week.to.toString())
        assertEquals(1, monthGrid(YearMonth.parse("2026-10")).requests().size)
        val (first, second) = monthGrid(YearMonth.parse("2026-08")).requests()
        assertEquals("2026-07-26T00:00Z" to "2026-09-06T00:00Z", first.from.toString() to first.to.toString())
        assertEquals("2026-09-06T00:00Z" to "2026-09-08T00:00Z", second.from.toString() to second.to.toString())
        assertEquals(1, missedDays(day("2026-10-21")).requests().size)
    }

    @Test
    fun `what was loaded around a week covers it and a step either way`() {
        val monday = day("2026-10-12")
        assertTrue(weekFrom(monday) in aroundWeek(monday))
        assertTrue(weekFrom(monday.plusDays(7)) in aroundWeek(monday))
        assertTrue(weekFrom(monday.minusDays(7)) in aroundWeek(monday))
        assertFalse(weekFrom(monday.plusDays(8)) in aroundWeek(monday))
        assertFalse(day("2026-10-26") in aroundWeek(monday))
    }
}

package app.aaru.rules

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The cases of `StreakTests` in aaru-core, with the same inputs. */
class StreakTest {
    private fun date(text: String) = LocalDate.parse(text)

    private fun day(date: String, zone: String = "Europe/Lisbon", hoursAfterMidnightUtc: Long = 12) = StreakDay(
        date(date),
        zone,
        date(date).atStartOfDay(ZoneOffset.UTC).toInstant() + Duration.ofHours(hoursAfterMidnightUtc)
    )

    @Test
    fun `alive until the end of the next day`() {
        val days = listOf("2026-10-22", "2026-10-20", "2026-10-21").map { day(it) }
        assertEquals(
            StreakSummary(current = 3, longest = 3, today = true, runStart = date("2026-10-20")),
            Streak.summarize(days, date("2026-10-22"))
        )
        assertEquals(3, Streak.summarize(days, date("2026-10-23")).current)
        assertFalse(Streak.summarize(days, date("2026-10-23")).today)
        assertEquals(
            StreakSummary(current = 0, longest = 3, today = false, runStart = null),
            Streak.summarize(days, date("2026-10-24"))
        )
    }

    @Test
    fun `changing time zone never breaks past days`() {
        val days =
            listOf(
                day("2026-10-20", "Europe/Lisbon"),
                day("2026-10-21", "America/New_York"),
                day("2026-10-22", "Asia/Tokyo")
            )
        assertEquals(3, Streak.summarize(days, date("2026-10-22")).current)
    }

    @Test
    fun `travel grace bridges one skipped date`() {
        fun current(vararg days: StreakDay) = Streak.summarize(days.toList(), date("2026-10-22")).current
        // Over the date line: the 21st never happened locally.
        assertEquals(2, current(day("2026-10-20", "America/Los_Angeles", 30), day("2026-10-22", "Asia/Tokyo", 2)))
        // Same zone either side: a missed day is a missed day.
        assertEquals(1, current(day("2026-10-20"), day("2026-10-22")))
        // Different zones but too long apart: no bridge.
        assertEquals(1, current(day("2026-10-20", "Europe/Lisbon", 1), day("2026-10-22", "Asia/Tokyo", 23)))
    }

    @Test
    fun `runs and the longest`() {
        val days = listOf("2026-01-01", "2026-01-02", "2026-01-03", "2026-01-05", "2026-01-06").map { day(it) }
        assertEquals(
            listOf(
                StreakRun(date("2026-01-01"), date("2026-01-03"), 3),
                StreakRun(date("2026-01-05"), date("2026-01-06"), 2)
            ),
            Streak.runs(days)
        )
        assertEquals(3, Streak.summarize(days, date("2026-01-06")).longest)
        assertEquals(
            StreakSummary(0, 0, today = false, runStart = null),
            Streak.summarize(emptyList(), date("2026-01-06"))
        )
    }

    @Test
    fun `the same date twice is one day`() {
        assertEquals(1, Streak.runs(listOf(day("2026-01-01"), day("2026-01-01", "Asia/Tokyo"))).single().days)
    }
}

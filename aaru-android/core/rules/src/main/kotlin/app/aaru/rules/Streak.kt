package app.aaru.rules

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One local day with at least one live progress write (GAM-003). [date] is the day in [timeZone]. */
public data class StreakDay(val date: LocalDate, val timeZone: String, val firstAt: Instant)

/** A run of consecutive streak days, first and last date inclusive. */
public data class StreakRun(val start: LocalDate, val end: LocalDate, val days: Int)

public data class StreakSummary(
    /** Days in the run that is still alive (its last day is today or yesterday); 0 when broken. */
    val current: Int,
    val longest: Int,
    /** Whether today already counts. */
    val today: Boolean,
    /** The live run's first date, the key for its milestone bonuses. */
    val runStart: LocalDate?
)

/**
 * The streak rule, as `Streak` in aaru-core and the server have it, so all agree at midnight.
 *
 * Days are never recomputed: a day belongs to the date it was written under, so changing time zone
 * never breaks a streak after the fact. One allowance for travel: a single missing date is bridged
 * when the days either side were written in different time zones and their first writes are at most
 * 48 hours apart (a flight across the date line can skip a calendar date).
 */
public object Streak {
    public val milestones: List<Int> = listOf(7, 30, 100, 365)
    private val travelGrace = Duration.ofHours(48)

    public fun runs(days: List<StreakDay>): List<StreakRun> {
        val runs = mutableListOf<StreakRun>()
        var previous: StreakDay? = null
        for (day in days.sortedBy { it.date }) {
            val last = previous
            if (last != null && continues(last, day)) {
                runs[runs.lastIndex] = runs.last().let { it.copy(end = day.date, days = it.days + 1) }
            } else if (last?.date != day.date) {
                runs += StreakRun(day.date, day.date, days = 1)
            }
            previous = day
        }
        return runs
    }

    public fun summarize(days: List<StreakDay>, today: LocalDate): StreakSummary {
        val runs = runs(days)
        val last = runs.lastOrNull() ?: return StreakSummary(0, 0, today = false, runStart = null)
        val alive = last.end == today || last.end == today.minusDays(1)
        return StreakSummary(
            current = if (alive) last.days else 0,
            longest = runs.maxOf { it.days },
            today = last.end == today,
            runStart = last.start.takeIf { alive }
        )
    }

    private fun continues(last: StreakDay, next: StreakDay): Boolean =
        when (ChronoUnit.DAYS.between(last.date, next.date)) {
            1L -> true
            2L -> last.timeZone != next.timeZone && Duration.between(last.firstAt, next.firstAt) <= travelGrace
            else -> false
        }
}

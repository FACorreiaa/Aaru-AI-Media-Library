package app.aaru.rules

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.api.generated.models.StreakState
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/** The one episode the countdown shows, and how it says when. */
public data class Countdown(val airing: CalendarEntry, val time: Time) {
    public sealed interface Time {
        /** Aired within the last hour. */
        public data object Out : Time

        /** An exact air time less than a day off, which is counted down to. */
        public data object Soon : Time

        /** The day, and with an exact air time the clock too. */
        public data class On(val day: AirDay) : Time
    }

    public companion object {
        internal val OUT: Duration = Duration.ofHours(1)
        internal val SOON: Duration = Duration.ofDays(1)

        /**
         * What just came out, or what comes next. An exact time counts until it airs, a date alone for its
         * whole day.
         */
        public fun of(airings: List<CalendarEntry>, now: ZonedDateTime): Countdown? {
            val at = now.toOffsetDateTime()
            val unwatched = airings.filterNot { it.watched }.sortedBy { it.airsAt }
            val out = unwatched.firstOrNull {
                it.airTimeKnown && !it.airsAt.isAfter(at) && at.isBefore(it.airsAt + OUT)
            }
            val next = unwatched.firstOrNull {
                if (it.airTimeKnown) it.airsAt.isAfter(at) else it.day(now.zone) >= now.toLocalDate()
            }
            return if (out == null) next?.let { Countdown(it, wait(it, now)) } else Countdown(out, Time.Out)
        }

        private fun wait(airing: CalendarEntry, now: ZonedDateTime): Time {
            val soon = airing.airTimeKnown && airing.airsAt.isBefore(now.toOffsetDateTime() + SOON)
            return if (soon) Time.Soon else Time.On(AirDay.of(airing.airsAt, airing.airTimeKnown, now))
        }
    }
}

/** One day of the week's widget, its episodes in the order they air. */
public data class WeekDay(val date: LocalDate, val isToday: Boolean, val airings: List<CalendarEntry>)

/** This week from its Monday. */
public fun weekOf(airings: List<CalendarEntry>, now: ZonedDateTime): List<WeekDay> {
    val byDay = airings.sortedBy { it.airsAt }.groupBy { it.day(now.zone) }
    return weekFrom(mondayOf(now.toLocalDate())).days.map { day ->
        WeekDay(day, day == now.toLocalDate(), byDay[day].orEmpty())
    }
}

/**
 * When a widget next reads differently with nothing new from the server: at midnight, when an episode
 * airs, when that is no longer news, and when the wait for it is short enough to count down.
 */
public fun nextWidgetChange(airings: List<CalendarEntry>, now: ZonedDateTime): Instant {
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant()
    return airings
        .filter { it.airTimeKnown && !it.watched }
        .map { it.airsAt.toInstant() }
        .flatMap { listOf(it - Countdown.SOON, it, it + Countdown.OUT) }
        .filter { it > now.toInstant() }
        .plus(midnight)
        .min()
}

/** The days the server's answer says were active: the run, back from its last day, and the last week's. */
private val StreakState.known: Set<LocalDate>
    get() {
        val active = days.filter { it.active }.map { it.date }
        val last = active.maxOrNull() ?: return emptySet()
        return active.toSet() + List(current) { last.minusDays(it.toLong()) }
    }

/** What the streak reads on a later day than it was asked for: one that was not kept has ended. */
public fun StreakState.on(today: LocalDate): StreakSummary {
    val summary = Streak.summarize(known.map { StreakDay(it, timeZone = "", firstAt = Instant.EPOCH) }, today)
    return summary.copy(longest = maxOf(summary.longest, longest))
}

/** The seven days up to [today], oldest first, and whether each was active. */
public fun StreakState.week(today: LocalDate): List<Boolean> {
    val days = known
    return (DAYS_BACK downTo 0L).map { today.minusDays(it) in days }
}

private const val DAYS_BACK = 6L

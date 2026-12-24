package app.aaru.rules

import app.aaru.api.generated.models.CalendarEntry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** The day it airs, where the user is. A date alone is midnight UTC of that date, so it is read in UTC. */
public fun CalendarEntry.day(zone: ZoneId): LocalDate =
    airsAt.atZoneSameInstant(if (airTimeKnown) zone else ZoneOffset.UTC).toLocalDate()

/** What to ask the calendar for: two weeks on, and back far enough that no date-only airing of today is missed. */
public data class AiringWindow(val from: OffsetDateTime, val to: OffsetDateTime) {
    public companion object {
        private const val DAYS = 14L

        /** From this week's Monday, or from yesterday on a Monday: a date-only airing is midnight UTC. */
        public fun of(now: ZonedDateTime): AiringWindow {
            val today = now.toLocalDate()
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val start = minOf(monday, today.minusDays(1))
            return AiringWindow(
                start.atStartOfDay(now.zone).toOffsetDateTime(),
                today.plusDays(DAYS).atStartOfDay(now.zone).toOffsetDateTime()
            )
        }
    }
}

/** What is still to watch from today on, by day. In a day, what has no known time comes first. */
public fun List<CalendarEntry>.upcoming(now: ZonedDateTime): List<CalendarEntry> {
    val today = now.toLocalDate()
    return filter { !it.watched && it.day(now.zone) >= today }
        .sortedWith(compareBy({ it.day(now.zone) }, { it.airTimeKnown }, { it.airsAt }, { it.title.title }))
}

/** Of those, what airs today. */
public fun List<CalendarEntry>.airingToday(now: ZonedDateTime): List<CalendarEntry> =
    upcoming(now).takeWhile { it.day(now.zone) == now.toLocalDate() }

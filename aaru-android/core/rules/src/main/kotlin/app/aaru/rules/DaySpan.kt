package app.aaru.rules

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** Whole days where the user is, both ends included. */
public data class DaySpan(val first: LocalDate, val last: LocalDate) {
    public val days: List<LocalDate>
        get() = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList()

    public operator fun contains(day: LocalDate): Boolean = day in first..last

    public operator fun contains(other: DaySpan): Boolean = other.first in this && other.last in this

    /**
     * What to ask the calendar for so that each day is complete, in requests it accepts. A day more on
     * either side covers any distance from UTC, and an air date with no time, which is midnight UTC.
     */
    public fun requests(): List<AiringWindow> {
        val end = last.plusDays(2)
        return generateSequence(first.minusDays(1)) { it.plusDays(LONGEST) }
            .takeWhile { it < end }
            .map { AiringWindow(it.midnight(), minOf(it.plusDays(LONGEST), end).midnight()) }
            .toList()
    }

    private fun LocalDate.midnight() = OffsetDateTime.of(atStartOfDay(), ZoneOffset.UTC)

    private companion object {
        /** The longest range `/v1/calendar` serves in one request, in days. */
        const val LONGEST = 42L
    }
}

private const val WEEK = 7L

/** Weeks start on Monday everywhere, as they do on the other clients. */
public fun mondayOf(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Seven days from [start]. */
public fun weekFrom(start: LocalDate): DaySpan = DaySpan(start, start.plusDays(WEEK - 1))

/** What a week loads: a week more on either side, so that a step rarely waits. */
public fun aroundWeek(start: LocalDate): DaySpan = DaySpan(start.minusDays(WEEK), start.plusDays(2 * WEEK - 1))

/** The weeks that hold [month], four to six of them, from a Monday to a Sunday. */
public fun monthGrid(month: YearMonth): DaySpan =
    DaySpan(mondayOf(month.atDay(1)), mondayOf(month.atEndOfMonth()).plusDays(WEEK - 1))

private const val MISSED_WEEKS = 4L

/** The days Missed looks back over, today with them. */
public fun missedDays(today: LocalDate): DaySpan = DaySpan(today.minusWeeks(MISSED_WEEKS), today)

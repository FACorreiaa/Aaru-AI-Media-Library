package app.aaru.feature.calendar

import app.aaru.rules.CalendarView
import app.aaru.rules.DaySpan
import app.aaru.rules.aroundWeek
import app.aaru.rules.missedDays
import app.aaru.rules.mondayOf
import app.aaru.rules.monthGrid
import app.aaru.rules.weekFrom
import java.time.LocalDate
import java.time.YearMonth

/**
 * Where in time the calendar is: the selected [day], the first day of its [week], and the [month] shown.
 *
 * @property jumps the moves so far that were not a swipe, which the pager of days has to follow.
 */
internal data class Place(
    val day: LocalDate,
    val week: LocalDate = mondayOf(day),
    val month: YearMonth = YearMonth.from(day),
    val jumps: Int = 0
) {
    /** A week or a month on, or back. A month opens on today, or on its first day. */
    fun step(view: CalendarView, by: Long, today: LocalDate): Place = when (view) {
        CalendarView.Week -> nudge(by * DAYS)

        CalendarView.Month -> {
            val month = month.plusMonths(by)
            at(if (month == YearMonth.from(today)) today else month.atDay(1))
        }

        CalendarView.Missed -> this
    }

    /** The seven days shown, and the selected one with them, move by [days]. */
    fun nudge(days: Long): Place {
        val to = day.plusDays(days)
        return Place(to, week.plusDays(days), YearMonth.from(to), jumps + 1)
    }

    fun at(day: LocalDate): Place = Place(day, jumps = jumps + 1)

    /** Another day of what is shown. A month stays, whichever of its grid's days it is. */
    fun select(view: CalendarView, day: LocalDate): Place =
        swiped(day).copy(month = if (view == CalendarView.Month) month else YearMonth.from(day), jumps = jumps + 1)

    fun swiped(day: LocalDate): Place = copy(
        day = day,
        week = if (day in weekFrom(week)) week else mondayOf(day),
        month = YearMonth.from(day)
    )

    fun isAt(today: LocalDate, view: CalendarView): Boolean =
        day == today && (view != CalendarView.Month || month == YearMonth.from(today))

    /** The days [view] shows. */
    fun shows(view: CalendarView, today: LocalDate): DaySpan = when (view) {
        CalendarView.Week -> weekFrom(week)
        CalendarView.Month -> monthGrid(month)
        CalendarView.Missed -> missedDays(today)
    }

    /** The days to load for [view]. */
    fun around(view: CalendarView, today: LocalDate): DaySpan =
        if (view == CalendarView.Week) aroundWeek(week) else shows(view, today)

    private companion object {
        const val DAYS = 7L
    }
}

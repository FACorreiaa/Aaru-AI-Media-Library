package app.aaru.feature.calendar

import app.aaru.api.generated.models.CalendarEntry
import app.aaru.data.CallResult
import app.aaru.data.calendar.Airings
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.rules.DaySpan
import app.aaru.rules.MissedShow
import app.aaru.rules.byDay
import app.aaru.rules.day
import app.aaru.rules.key
import app.aaru.rules.missed
import app.aaru.rules.missedDays
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID

/** What there is to show of some days. "Nothing airs" is said only of days that have loaded. */
internal sealed interface Standing {
    data object Loading : Standing

    data class Failed(val why: CallResult.Failure) : Standing

    /** [filtered]: there is something, and the filters hide it. */
    data class Empty(val filtered: Boolean) : Standing

    data object Full : Standing
}

/**
 * @property look how the user left the calendar, or null until that is read.
 * @property days what airs each day, as far as the filters let it through.
 * @property pending the episodes with a mark on its way.
 * @property opened the airing seen up close.
 */
internal data class CalendarState(
    val now: ZonedDateTime,
    val place: Place,
    val look: CalendarLook? = null,
    val airings: Airings = Airings(),
    val days: Map<LocalDate, List<CalendarEntry>> = emptyMap(),
    val missed: List<MissedShow> = emptyList(),
    val pending: Set<UUID> = emptySet(),
    val opened: CalendarEntry? = null
) {
    val today: LocalDate get() = now.toLocalDate()

    /** Why what is shown is from an earlier load. */
    val behind: CallResult.Failure?
        get() = airings.problem?.takeIf { look != null && airings.covers(place.shows(look.view, today)) }

    fun on(day: LocalDate): List<CalendarEntry> = days[day].orEmpty()

    fun inside(span: DaySpan): List<CalendarEntry> = span.days.flatMap(::on)

    fun standing(span: DaySpan): Standing = unread(span) ?: when {
        span.days.any { on(it).isNotEmpty() } -> Standing.Full
        else -> Standing.Empty(filtered = airings.entries.any { it.day(now.zone) in span })
    }

    fun missedStanding(): Standing = unread(place.shows(CalendarView.Missed, today)) ?: when {
        missed.isNotEmpty() -> Standing.Full
        else -> Standing.Empty(filtered = airings.entries.missed(now).isNotEmpty())
    }

    private fun unread(span: DaySpan): Standing? {
        val problem = airings.problem
        return when {
            airings.covers(span) -> null
            problem != null && !airings.loading -> Standing.Failed(problem)
            else -> Standing.Loading
        }
    }
}

/** Of the days Missed looks back over, whatever else is loaded: more may be, for a month or for another time zone. */
private fun List<CalendarEntry>.missed(now: ZonedDateTime): List<MissedShow> {
    val days = missedDays(now.toLocalDate())
    return filter { it.day(now.zone) in days }.missed(now.toInstant())
}

internal fun calendarState(
    airings: Airings,
    look: CalendarLook,
    place: Place,
    now: ZonedDateTime,
    pending: Set<UUID> = emptySet(),
    opened: CalendarEntry? = null
): CalendarState {
    val matching = airings.entries.filter(look.filter::matches)
    return CalendarState(
        now = now,
        place = place,
        look = look,
        airings = airings,
        days = matching.byDay(now.zone),
        missed = matching.missed(now),
        pending = pending,
        // One that has left the calendar since, as when other days were loaded, stays as it was last seen.
        opened = opened?.let { last -> airings.entries.find { it.key == last.key } ?: last }
    )
}

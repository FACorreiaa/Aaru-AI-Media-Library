package app.aaru.feature.sports

import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportFavorite
import app.aaru.api.generated.models.SportFavorites
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportStandingsList
import app.aaru.data.sports.MarksMade
import app.aaru.rules.DaySpan
import app.aaru.rules.sportDays
import java.time.LocalDate
import java.time.ZonedDateTime

/** The three views of Sports. The first two are of one day. */
internal enum class SportsView { Favorites, All, Tables }

/** What was asked of a day: [everything] in the user's leagues, or what they follow and starred. */
internal data class DayAsked(val day: LocalDate, val everything: Boolean)

/**
 * Where the user is in Sports.
 *
 * @property jumps counts the days that were chosen rather than swiped to, which the pager then goes to.
 */
internal data class SportsPlace(val view: SportsView, val day: LocalDate, val jumps: Int = 0) {
    fun at(day: LocalDate) = if (day == this.day) this else copy(day = day, jumps = jumps + 1)
}

/**
 * @property days what came of each day that was looked at.
 * @property picks what to start with, while nothing is followed.
 * @property isOff the server has no Sports.
 */
internal data class SportsState(
    val now: ZonedDateTime,
    val place: SportsPlace = SportsPlace(SportsView.Favorites, now.toLocalDate()),
    val days: Map<DayAsked, Answer<SportSchedule>> = emptyMap(),
    val follows: Answer<SportFavorites> = Answer(),
    val tables: Answer<SportStandingsList> = Answer(),
    val picks: List<SportEntity> = emptyList(),
    val marks: MarksMade = MarksMade(),
    val isOff: Boolean = false
) {
    val today: LocalDate = now.toLocalDate()

    /** The days there are. */
    val span: DaySpan get() = sportDays(today)

    fun on(day: LocalDate, everything: Boolean): Answer<SportSchedule> = days[DayAsked(day, everything)] ?: Answer()

    /** What is followed still: one just unfollowed is gone before the server says so. */
    val followed: List<SportFavorite> get() = follows.value?.items.orEmpty().filter { marks.follows(it.entity) }
}

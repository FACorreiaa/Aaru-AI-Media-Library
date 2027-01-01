package app.aaru.feature.sports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportEventStatus
import app.aaru.api.generated.models.SportSide
import app.aaru.design.clockWords
import app.aaru.design.dayWords
import app.aaru.design.numeral
import app.aaru.rules.clock
import app.aaru.rules.dayIn
import app.aaru.rules.hasScore
import app.aaru.rules.isCard
import java.time.ZonedDateTime

/** The day an event is on, as short as it can be: "Tomorrow", "Sat, Dec 19". */
@Composable
@ReadOnlyComposable
internal fun eventDay(event: SportEvent, now: ZonedDateTime): String {
    val day = event.dayIn(now.zone) ?: return event.day
    return nearWords(day, now.toLocalDate()) ?: dayWords(day, "EEEdMMM")
}

/** "67′", "HT", or that it is live. */
@Composable
@ReadOnlyComposable
internal fun liveWords(event: SportEvent): String = event.clock ?: stringResource(R.string.sports_live)

/** When it starts, or how it stands. */
@Composable
@ReadOnlyComposable
internal fun statusWords(event: SportEvent, now: ZonedDateTime): String = when (event.status) {
    SportEventStatus.live -> liveWords(event)
    SportEventStatus.finished -> stringResource(R.string.sports_final)
    SportEventStatus.postponed -> stringResource(R.string.sports_postponed)
    SportEventStatus.cancelled -> stringResource(R.string.sports_cancelled)
    else -> event.startsAt?.let { clockWords(it, now.zone) } ?: stringResource(R.string.sports_tba)
}

/** "Tomorrow, 8:45 PM", and only the day while the time is not known. */
@Composable
@ReadOnlyComposable
internal fun whenWords(event: SportEvent, now: ZonedDateTime): String {
    val day = eventDay(event, now)
    val at = event.startsAt?.let { clockWords(it, now.zone) } ?: return day
    return stringResource(R.string.sports_day_time, day, at)
}

@Composable
@ReadOnlyComposable
internal fun sideName(side: SportSide?): String = side?.name ?: stringResource(R.string.sports_tbd)

/** "Arsenal 2, Chelsea 1", "Arsenal against Chelsea", or a card's name. */
@Composable
@ReadOnlyComposable
private fun sidesWords(event: SportEvent): String {
    if (event.isCard) return event.name
    val home = event.home?.score
    val away = event.away?.score
    val names = sideName(event.home) to sideName(event.away)
    return if (event.hasScore && home != null && away != null) {
        listOf(names.first to home, names.second to away).map { (name, score) ->
            stringResource(R.string.sports_side_score, name, numeral(score))
        }.joinToString()
    } else {
        stringResource(R.string.sports_sides, names.first, names.second)
    }
}

/** The whole of a row in one sentence: "Arsenal 2, Chelsea 1, Live, 67′, a favorite, starred". */
@Composable
@ReadOnlyComposable
internal fun spokenWords(event: SportEvent, now: ZonedDateTime, starred: Boolean): String = listOfNotNull(
    sidesWords(event),
    if (event.status == SportEventStatus.live) stringResource(R.string.sports_live) else eventDay(event, now),
    statusWords(event, now),
    event.venue?.takeIf { event.isCard },
    if (event.isFavorite) stringResource(R.string.sports_a_favorite) else null,
    if (starred) stringResource(R.string.sports_starred) else null
).distinct().joinToString()

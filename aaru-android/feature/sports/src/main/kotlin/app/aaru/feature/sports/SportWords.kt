package app.aaru.feature.sports

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.data.CallResult
import app.aaru.design.BETWEEN
import app.aaru.design.R as Design
import app.aaru.design.dayWords
import app.aaru.rules.Sport
import app.aaru.shelf.failureWords
import java.time.LocalDate

/** Aaru's own symbol for a sport, in place of every crest and photo (SPT-016). */
@get:DrawableRes
internal val Sport.icon: Int
    get() = when (this) {
        Sport.Soccer -> R.drawable.ic_sport_soccer
        Sport.Basketball -> R.drawable.ic_sport_basketball
        Sport.Football -> R.drawable.ic_sport_football
        Sport.Baseball -> R.drawable.ic_sport_baseball
        Sport.Hockey -> R.drawable.ic_sport_hockey
        Sport.Fighting -> R.drawable.ic_sport_fighting
        Sport.Wrestling -> R.drawable.ic_sport_wrestling
        Sport.Tennis -> R.drawable.ic_sport_tennis
        Sport.Motorsport -> R.drawable.ic_sport_motor
        Sport.Other -> Design.drawable.ic_sport
    }

@get:StringRes
private val SportEntityKind.label: Int?
    get() = when (this) {
        SportEntityKind.league -> R.string.sports_league
        SportEntityKind.team -> R.string.sports_team
        SportEntityKind.player -> R.string.sports_player
        else -> null
    }

/** "Team · Soccer · England", and for a player their team. */
@Composable
@ReadOnlyComposable
internal fun entityWords(entity: SportEntity): String = listOfNotNull(
    entity.kind.label?.let { stringResource(it) },
    entity.sport,
    entity.teamName ?: entity.country
).filter { it.isNotBlank() }.joinToString(BETWEEN)

/** "Today", "Tomorrow", "Yesterday", or null for any other day. */
@Composable
@ReadOnlyComposable
internal fun nearWords(day: LocalDate, today: LocalDate): String? = when (day) {
    today -> stringResource(R.string.sports_today)
    today.plusDays(1) -> stringResource(R.string.sports_tomorrow)
    today.minusDays(1) -> stringResource(R.string.sports_yesterday)
    else -> null
}

/** The chosen day over the list: "Today · Sat, Dec 19". */
@Composable
@ReadOnlyComposable
internal fun dayTitle(day: LocalDate, today: LocalDate): String =
    listOfNotNull(nearWords(day, today), dayWords(day, "EEEdMMM")).joinToString(BETWEEN)

/** A day as a sentence has it: "Saturday, December 19". */
@Composable
@ReadOnlyComposable
internal fun longDay(day: LocalDate): String = dayWords(day, "EEEEdMMMM")

/** Why there is nothing: [why] it did not come, or else the provider is silent. */
@Composable
internal fun troubleWords(why: CallResult.Failure?): String =
    why?.let { failureWords(it) } ?: stringResource(R.string.sports_silent)

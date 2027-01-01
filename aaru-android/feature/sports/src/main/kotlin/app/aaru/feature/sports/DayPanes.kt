package app.aaru.feature.sports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportSchedule
import app.aaru.api.generated.models.SportScheduleGroup
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.OutlineButton
import app.aaru.design.OwlMessage
import app.aaru.design.SectionTitle
import java.time.LocalDate

/** Everything on [day] in the user's leagues. */
@Composable
internal fun AllPane(day: LocalDate, state: SportsState, on: SportsCallbacks) {
    val answer = state.on(day, everything = true)
    Answered(
        answer,
        stringResource(R.string.sports_day_not_loaded),
        on.onRefresh,
        isSilent = { it.unavailable && it.groups.isEmpty() }
    ) { shown ->
        FromTheTop(listOf(answer.problem, shown.groups.firstOrNull()?.key)) {
            behind(answer.problem)
            groups(shown, state, on)
            if (shown.pending) {
                item("pending") {
                    val says = if (shown.groups.isEmpty()) {
                        R.string.sports_fetching_leagues
                    } else {
                        R.string.sports_fetching_more
                    }
                    QuietLine(stringResource(says), Modifier.padding(AaruSpace.large), working = true)
                }
            } else if (shown.groups.isEmpty()) {
                item("nothing") {
                    val title = if (day == state.today) {
                        stringResource(R.string.sports_all_nothing_today)
                    } else {
                        stringResource(R.string.sports_all_nothing, longDay(day))
                    }
                    OwlMessage(title, stringResource(R.string.sports_all_nothing_body)) { Find(on.to.onFind) }
                }
            }
            credit()
        }
    }
}

/** What the user follows and starred on [day], and on today each of their follows. */
@Composable
internal fun FavoritesPane(day: LocalDate, state: SportsState, on: SportsCallbacks) {
    val shown = state.on(day, everything = false)
    val both = Answer(
        shown.value?.takeIf { state.follows.value != null },
        shown.loading || state.follows.loading,
        shown.problem ?: state.follows.problem
    )
    Answered(both, stringResource(R.string.sports_not_loaded), on.onRefresh) { schedule ->
        val followed = state.followed
        // With the first follow it is another page, and the leagues to begin with were far down the last one.
        key(followed.isEmpty()) {
            FromTheTop(listOf(both.problem, schedule.groups.firstOrNull()?.key)) {
                behind(both.problem)
                groups(schedule, state, on)
                when {
                    // A starred match shows on its day also while nothing is followed.
                    followed.isEmpty() -> start(state, on)

                    schedule.groups.isEmpty() -> item("nothing") {
                        QuietLine(
                            nothingWords(schedule, day, day == state.today),
                            Modifier.padding(AaruSpace.large),
                            working = schedule.pending
                        )
                    }
                }
                if (day == state.today && followed.isNotEmpty()) {
                    item("following") {
                        SectionTitle(
                            stringResource(R.string.sports_following),
                            Modifier.padding(AaruSpace.large)
                        )
                    }
                    items(followed, key = { "follow-${it.entity.kind}-${it.entity.id}" }) {
                        FollowCard(
                            it,
                            state,
                            on,
                            Modifier.padding(horizontal = AaruSpace.large).padding(bottom = AaruSpace.medium)
                        )
                    }
                }
                if (followed.isNotEmpty()) {
                    item("find") { Find(on.to.onFind, Modifier.padding(AaruSpace.large)) }
                }
                credit()
            }
        }
    }
}

@Composable
private fun nothingWords(schedule: SportSchedule, day: LocalDate, isToday: Boolean): String = when {
    schedule.pending -> stringResource(R.string.sports_fetching_fixtures)
    schedule.unavailable -> stringResource(R.string.sports_silent)
    isToday -> stringResource(R.string.sports_nothing_today)
    else -> stringResource(R.string.sports_nothing_on, longDay(day))
}

/** Nothing is followed yet: what would be here, and some leagues to begin with. */
private fun LazyListScope.start(state: SportsState, on: SportsCallbacks) {
    item("start") {
        OwlMessage(
            stringResource(R.string.sports_nothing_followed),
            stringResource(R.string.sports_nothing_followed_body)
        ) { Find(on.to.onFind) }
    }
    picks(state.picks, EntityTaps(state.marks, on.to, on.taps))
}

@Composable
internal fun Find(onFind: () -> Unit, modifier: Modifier = Modifier) =
    OutlineButton(stringResource(R.string.sports_find), onFind, modifier)

private val SportScheduleGroup.key get() = leagueId ?: league

private fun LazyListScope.groups(shown: SportSchedule, state: SportsState, on: SportsCallbacks) =
    shown.groups.forEach { group ->
        val key = group.key
        stickyHeader("day-$key", contentType = "league") { LeagueHeader(group) }
        items(group.events, key = { "day-$key-${it.id}" }, contentType = { "event" }) { event ->
            EventRow(
                event,
                RowLook(state.now),
                state.marks.stars(event),
                { on.to.onEvent(event.id) },
                // With the row's own, its words start where the league's do.
                Modifier.padding(horizontal = AaruSpace.xsmall)
            )
        }
    }

@Composable
private fun LeagueHeader(group: SportScheduleGroup) = Row(
    Modifier
        .fillMaxWidth()
        .background(AaruTheme.colors.paper)
        .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
    verticalAlignment = Alignment.CenterVertically
) {
    SportSymbol(group.sport, 28.dp)
    Text(
        group.league,
        Modifier.weight(1f).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
}

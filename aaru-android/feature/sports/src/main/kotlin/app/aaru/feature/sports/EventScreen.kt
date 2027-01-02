package app.aaru.feature.sports

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportEvent
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.rules.isCard
import app.aaru.shelf.Behind

/** The score, when and where, a card's results or the league's table, and where to watch. */
@Composable
internal fun EventScreen(
    state: EventState,
    toasts: SnackbarHostState,
    on: EventCallbacks,
    modifier: Modifier = Modifier
) {
    val event = state.detail.value?.event
    SportsPage(
        event?.league ?: stringResource(R.string.sports_event),
        toasts,
        on.to.onBack,
        modifier,
        actions = { event?.let { Star(it, state, on.taps) } }
    ) {
        Answered(state.detail, stringResource(R.string.sports_event_not_loaded), on.onRefresh) { detail ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(AaruSpace.large),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.xxlarge)
            ) {
                state.detail.problem?.let { Behind(it) }
                EventHeader(detail.event, state.now, on.to)
                Facts(detail.event, state)
                if (detail.event.isCard) {
                    CardResults(detail)
                } else if (detail.event.leagueId != null) {
                    LeagueTable(state, on)
                }
                WhereToWatch(detail, on.onCountry)
                Credit()
            }
        }
    }
}

@Composable
private fun Star(event: SportEvent, state: EventState, taps: SportTaps) {
    val starred = state.marks.stars(event)
    val writing = event.id in state.marks.starring
    val busy = stringResource(Design.string.working)
    IconButton(
        { taps.onStar(event.id, !starred) },
        Modifier.semantics { if (writing) stateDescription = busy },
        enabled = !writing
    ) {
        Icon(
            painterResource(if (starred) R.drawable.ic_starred else R.drawable.ic_unstarred),
            stringResource(if (starred) R.string.sports_unstar else R.string.sports_star),
            tint = if (starred) AaruTheme.colors.accent else AaruTheme.colors.ink
        )
    }
}

/** When, where and which round. */
@Composable
private fun Facts(event: SportEvent, state: EventState) =
    Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        Fact(R.drawable.ic_time, whenWords(event, state.now))
        event.venue?.takeIf { it.isNotBlank() }?.let { Fact(R.drawable.ic_place, it) }
        event.round?.takeIf { it.isNotBlank() }?.let { Fact(R.drawable.ic_round, it) }
    }

@Composable
private fun Fact(@DrawableRes icon: Int, text: String) = Row(
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = AaruTheme.colors.muted)
    Text(text, Modifier.weight(1f))
}

@Composable
private fun LeagueTable(state: EventState, on: EventCallbacks) =
    Fold(stringResource(R.string.sports_table), state.showsTable, on.onTable) {
        val table = state.table.value
        when {
            table != null -> Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) { TableRows(table) }
            state.table.problem != null -> QuietLine(stringResource(R.string.sports_table_not_loaded))
            else -> QuietLine(stringResource(R.string.sports_fetching_table), working = true)
        }
    }

/** A part of the page that opens under its name. */
@Composable
internal fun Fold(title: String, open: Boolean, onFold: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column {
        val says = stringResource(if (open) R.string.sports_unfolded else R.string.sports_folded)
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onFold)
                .semantics(mergeDescendants = true) {
                    stateDescription = says
                    heading()
                }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                painterResource(if (open) Design.drawable.ic_up else Design.drawable.ic_down),
                contentDescription = null,
                tint = AaruTheme.colors.muted
            )
        }
        AnimatedVisibility(open) { Column(content = content) }
    }

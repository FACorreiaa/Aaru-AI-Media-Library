package app.aaru.feature.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.Poster
import app.aaru.design.card
import app.aaru.design.dayWords
import app.aaru.rules.MediaKind
import app.aaru.rules.MissedShow
import app.aaru.rules.day
import app.aaru.rules.kind
import app.aaru.shelf.R as Shelf

/** What aired in the last four weeks and has no tick, a card per show. */
@Composable
internal fun Missed(state: CalendarState, on: CalendarCallbacks) =
    state.missedStanding().Page(on, empty = { NothingMissed(it, on) }) {
        LazyVerticalGrid(
            GridCells.Adaptive(320.dp),
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AaruSpace.large,
                end = AaruSpace.large,
                top = AaruSpace.small,
                bottom = AaruSpace.section
            ),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
        ) {
            items(state.missed, { it.item.toString() }) { MissedCard(it, state, on) }
        }
    }

@Composable
private fun NothingMissed(filtered: Boolean, on: CalendarCallbacks) = if (filtered) {
    Filtered(stringResource(R.string.calendar_missed_filtered), on)
} else {
    OwlMessage(stringResource(R.string.calendar_caught_up), stringResource(R.string.calendar_caught_up_body))
}

@Composable
private fun MissedCard(show: MissedShow, state: CalendarState, on: CalendarCallbacks) {
    Column(Modifier.card()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.calendar_open_show)) { on.to.onOpen(show.item) }
                .padding(AaruSpace.medium),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Poster(show.title.posterUrl, show.title.kind ?: MediaKind.Show, Modifier.width(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Name(show.title.title)
                Muted(missedWords(show))
                show.title.network?.let { Muted(it, small = true) }
            }
        }
        show.episodes.forEach { episode ->
            HorizontalDivider(color = AaruTheme.colors.line)
            MissedEpisode(episode, state, on)
        }
    }
}

@Composable
private fun MissedEpisode(entry: CalendarEntry, state: CalendarState, on: CalendarCallbacks) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(Shelf.string.airing_open)) { on.onAiring(entry) }
            .heightIn(min = 56.dp)
            .padding(start = AaruSpace.medium, end = AaruSpace.xsmall),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(episodeWords(entry))
            Muted(stringResource(R.string.calendar_aired, dayWords(entry.day(state.now.zone), "EEEdMMM")), small = true)
        }
        MarkButton(entry, state, on)
    }
}

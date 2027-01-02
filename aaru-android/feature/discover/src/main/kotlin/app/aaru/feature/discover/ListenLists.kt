package app.aaru.feature.discover

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.CompactOutlineButton
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.dayWords
import app.aaru.rules.LibraryIndex
import app.aaru.rules.ListenRank
import app.aaru.rules.ListenSpan
import app.aaru.rules.listenDays
import app.aaru.shelf.Behind
import java.time.LocalDate
import java.time.ZonedDateTime

/** The log under its days. */
internal fun LazyListScope.recentListens(
    recent: RecentState,
    library: LibraryIndex,
    now: ZonedDateTime,
    on: ListensCallbacks
) {
    val listens = recent.listens
    when {
        listens == null && recent.loading -> item("loading") { Reading(stringResource(R.string.listens_loading)) }

        listens == null -> item("failed") {
            LoadFailed(
                stringResource(R.string.listens_failed_title),
                stringResource(R.string.listens_failed_body),
                on.onRecent
            )
        }

        else -> {
            recent.problem?.let { item("behind") { Behind(it) } }
            if (listens.isEmpty()) {
                item("none") {
                    OwlMessage(stringResource(R.string.listens_none), stringResource(R.string.listens_none_body))
                }
            }
            listenDays(listens, now.zone).forEach { (day, played) ->
                item("day $day") { DayTitle(day, now.toLocalDate()) }
                items(played, { it.id }) { listen ->
                    ListenRow(listen, now.zone, listen.albumRef?.let(library::find)?.let { { on.onOpen(it) } })
                }
            }
            if (recent.next != null) item("more") { More(recent, on.onMore) }
        }
    }
}

/** What was played most, under what it goes by. */
internal fun LazyListScope.topListens(top: TopState, library: LibraryIndex, on: ListensCallbacks) {
    item("rank") { Ranks(top.rank, on.choose.onRank) }
    item("span") { Spans(top.span, on.choose.onSpan) }
    val rows = top.rows
    when {
        rows == null && top.loading -> item("loading") { Reading(stringResource(R.string.listens_top_loading)) }

        rows == null -> item("failed") {
            LoadFailed(
                stringResource(R.string.listens_top_failed_title),
                stringResource(R.string.listens_failed_body),
                on.onTop
            )
        }

        else -> {
            top.problem?.let { item("behind") { Behind(it) } }
            if (rows.isEmpty()) item("none") { Muted(stringResource(R.string.listens_top_none)) }
            itemsIndexed(rows) { index, row ->
                TopRow(index + 1, row, top.rank, row.albumRef?.let(library::find)?.let { { on.onOpen(it) } })
            }
        }
    }
}

/** "Today", "Yesterday", "Mon, Oct 19", and with its year once that is another. */
@Composable
private fun DayTitle(day: LocalDate, today: LocalDate) = Text(
    when {
        day == today -> stringResource(R.string.listens_today)
        day == today.minusDays(1) -> stringResource(R.string.listens_yesterday)
        day.year == today.year -> dayWords(day, "EEEdMMM")
        else -> dayWords(day, "dMMMy")
    },
    Modifier.padding(top = AaruSpace.medium).semantics { heading() },
    color = AaruTheme.colors.muted,
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.SemiBold
)

@Composable
private fun Ranks(selected: ListenRank, onSelect: (ListenRank) -> Unit) = ChoiceStrip(
    listOf(
        Choice(ListenRank.Artists, stringResource(R.string.listens_artists)),
        Choice(ListenRank.Tracks, stringResource(R.string.listens_tracks)),
        Choice(ListenRank.Albums, stringResource(R.string.music_albums))
    ),
    selected,
    onSelect,
    stringResource(R.string.listens_rank),
    inset = 0.dp
)

@Composable
private fun Spans(selected: ListenSpan, onSelect: (ListenSpan) -> Unit) = ChoiceStrip(
    listOf(
        Choice(ListenSpan.Week, stringResource(R.string.listens_week)),
        Choice(ListenSpan.Month, stringResource(R.string.listens_month)),
        Choice(ListenSpan.Year, stringResource(R.string.listens_year)),
        Choice(ListenSpan.All, stringResource(R.string.listens_all))
    ),
    selected,
    onSelect,
    stringResource(R.string.listens_span),
    inset = 0.dp
)

@Composable
private fun More(recent: RecentState, onMore: () -> Unit) =
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (recent.noMore) {
            Muted(
                stringResource(R.string.listens_no_more),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                lines = Int.MAX_VALUE
            )
        }
        CompactOutlineButton(onMore, enabled = !recent.loadingMore && !recent.loading) {
            Text(stringResource(if (recent.loadingMore) R.string.season_loading_more else R.string.season_more))
        }
    }

/** [says] what is on its way. */
@Composable
private fun Reading(says: String) = Box(Modifier.fillMaxWidth().padding(AaruSpace.xxlarge), Alignment.Center) {
    CircularProgressIndicator(Modifier.semantics { contentDescription = says })
}

package app.aaru.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.DiscoverRow
import app.aaru.design.AaruSpace
import app.aaru.design.FilterField
import app.aaru.design.LoadFailed
import app.aaru.design.OwlMessage
import app.aaru.rules.discoverMatches
import app.aaru.rules.discoverProviders
import app.aaru.rules.key
import app.aaru.shelf.CardRow
import app.aaru.shelf.CardSizes
import app.aaru.shelf.CatalogPoster

/** The server's rows of films, shows and anime. What is typed turns them into one grid of what matches (LIB-005). */
@Composable
internal fun Today(state: TodayState, known: Known, words: TextFieldState, on: DiscoverCallbacks) {
    val rows = state.rows.orEmpty()
    Refreshes(state.loading, on.today.onRefresh) {
        when {
            rows.isNotEmpty() -> Column {
                FilterField(
                    words,
                    stringResource(R.string.today_filter),
                    Modifier
                        .padding(horizontal = AaruSpace.large, vertical = AaruSpace.small)
                        .widthIn(max = 600.dp)
                )
                state.problem?.let { Behind(it, Modifier.padding(horizontal = AaruSpace.large)) }
                val typed = words.text.toString()
                if (typed.isBlank()) Rows(rows, known, on) else Found(rows, typed.trim(), known, on)
            }

            state.loading -> Loading()

            state.problem != null -> Filling {
                LoadFailed(
                    stringResource(R.string.today_failed_title),
                    stringResource(R.string.today_failed_body),
                    on.today.onRefresh
                )
            }

            else -> Filling {
                OwlMessage(stringResource(R.string.today_empty_title), stringResource(R.string.today_empty_body)) {
                    Button(on.onSearch) { Text(stringResource(R.string.discover_search)) }
                }
            }
        }
    }
}

@Composable
private fun Rows(rows: List<DiscoverRow>, known: Known, on: DiscoverCallbacks) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sizes = CardSizes.of(maxWidth)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = AaruSpace.medium, bottom = AaruSpace.section),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xxlarge)
        ) {
            items(rows, key = { it.id }) { DiscoverRowOf(it, known, sizes, on) }
            item("credit") { Credit(discoverProviders(rows), Modifier.padding(horizontal = AaruSpace.large)) }
        }
    }

/** A row with a view of its own leads there. */
@Composable
private fun DiscoverRowOf(row: DiscoverRow, known: Known, sizes: CardSizes, on: DiscoverCallbacks) {
    val cards = remember(row, known) { row.items.distinctBy { it.key }.mapNotNull { known.card(it, row.id) } }
    val more = when (row.id) {
        "anime_season" -> R.string.today_all_seasons to on.today.onSeasons
        "tv_on_air" -> R.string.today_by_channel to { on.onSection(DiscoverSection.OnAir) }
        else -> null
    }
    CardRow(
        row.title,
        cards,
        { it.hit.key },
        note = row.note,
        more = more?.let { stringResource(it.first) },
        onMore = more?.second ?: {}
    ) { CatalogPoster(it, on.cards, Modifier.width(sizes.poster)) }
}

@Composable
private fun Found(rows: List<DiscoverRow>, typed: String, known: Known, on: DiscoverCallbacks) {
    val matches = remember(rows, typed) { discoverMatches(rows, typed) }
    if (matches.isEmpty()) {
        Filling {
            OwlMessage(
                stringResource(R.string.today_nothing_title, typed),
                stringResource(R.string.today_nothing_body)
            ) { Button(on.onSearch) { Text(stringResource(R.string.discover_search)) } }
        }
        return
    }
    val cards = remember(matches, known) { matches.mapNotNull { known.card(it.hit, it.row) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(posterWidth(maxWidth)),
            // Other words are another grid, from its start.
            state = remember(typed) { LazyGridState() },
            contentPadding = PaddingValues(AaruSpace.large),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)
        ) {
            items(cards, key = { it.hit.key }) { CatalogPoster(it, on.cards) }
        }
    }
}

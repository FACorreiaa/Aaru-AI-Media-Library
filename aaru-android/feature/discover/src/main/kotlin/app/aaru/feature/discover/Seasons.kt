package app.aaru.feature.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.CLEAR_OF_SEARCH
import app.aaru.design.Choice
import app.aaru.design.ChoiceStrip
import app.aaru.design.CompactOutlineButton
import app.aaru.design.LoadFailed
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.Refreshes
import app.aaru.design.whole
import app.aaru.rules.SeasonKind
import app.aaru.rules.key
import app.aaru.shelf.CatalogPoster
import app.aaru.shelf.failureWords

/** One season's titles, popular first, with the seasons either side a step away (DISC-002). */
@Composable
internal fun Seasons(state: SeasonsState, known: Known, on: DiscoverCallbacks) {
    val listing = state.listing
    val name = seasonWords(state.season)
    Refreshes(listing.loading, on.seasons.onRefresh) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth
            LazyVerticalGrid(
                GridCells.Adaptive(posterWidth(wide)),
                contentPadding = PaddingValues(
                    start = AaruSpace.large,
                    top = AaruSpace.small,
                    end = AaruSpace.large,
                    bottom = CLEAR_OF_SEARCH
                ),
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.xlarge)
            ) {
                whole("season") { SeasonHeader(state, on.seasons.onStep) }
                whole("kinds") { Kinds(state.kind, on.seasons.onKind, Modifier.requiredWidth(wide)) }
                titles(listing, name, known, on)
                if (listing.hasMore) whole("more") { More(listing, on.seasons.onMore) }
                whole("credit") { Credit(listOf(state.kind.provider)) }
            }
        }
    }
}

private fun LazyGridScope.titles(listing: Listing, name: String, known: Known, on: DiscoverCallbacks) {
    val again = on.seasons.onRefresh
    when {
        listing.isUnavailable -> whole("unavailable") {
            LoadFailed(
                stringResource(R.string.season_unavailable_title),
                stringResource(R.string.season_unavailable_body, name),
                again
            )
        }

        listing.titles.isNotEmpty() -> items(
            listing.titles.mapNotNull { known.card(it, "season") },
            key = { it.hit.key },
            contentType = { "title" }
        ) { CatalogPoster(it, on.cards) }

        listing.pages.isNotEmpty() -> whole("empty") {
            OwlMessage(
                stringResource(R.string.season_empty_title, name),
                stringResource(R.string.season_empty_body)
            )
        }

        listing.problem != null && !listing.loading -> whole("failed") {
            LoadFailed(stringResource(R.string.season_failed, name), failureWords(listing.problem), again)
        }

        else -> items(PLACEHOLDERS, key = { "place $it" }, contentType = { "place" }) { Placeholder(name, it == 0) }
    }
}

/** The size a poster will have, and still: nothing moves while a season loads. The [first] one says what loads. */
@Composable
private fun Placeholder(name: String, first: Boolean) {
    val loading = stringResource(R.string.season_loading, name)
    Box(
        Modifier
            .semantics { if (first) contentDescription = loading }
            .fillMaxWidth()
            .aspectRatio(POSTER)
            .clip(MaterialTheme.shapes.medium)
            .background(AaruTheme.colors.surface)
    )
}

@Composable
private fun Kinds(selected: SeasonKind, onSelect: (SeasonKind) -> Unit, modifier: Modifier) = ChoiceStrip(
    SeasonKind.entries.map { Choice(it, kindWords(it)) },
    selected,
    onSelect,
    stringResource(R.string.season_kinds),
    modifier
)

@Composable
private fun More(listing: Listing, onMore: () -> Unit) = Column(
    Modifier.fillMaxWidth(),
    Arrangement.spacedBy(AaruSpace.small),
    Alignment.CenterHorizontally
) {
    listing.problem?.let { Muted(failureWords(it)) }
    CompactOutlineButton(onMore, enabled = !listing.loading) {
        Text(stringResource(if (listing.loading) R.string.season_loading_more else R.string.season_more))
    }
}

private const val PLACEHOLDERS = 12
private const val POSTER = 2f / 3f

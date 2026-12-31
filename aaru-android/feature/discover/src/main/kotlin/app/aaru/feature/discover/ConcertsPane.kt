package app.aaru.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.ArtistConcerts
import app.aaru.api.generated.models.ConcertPerformer
import app.aaru.design.AaruSpace
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.design.numeral
import app.aaru.rules.ConcertRadius
import java.time.LocalDate

/** What the user can do among the concerts. The empty defaults are for pictures. */
internal class ConcertCallbacks(
    val onRefresh: () -> Unit = {},
    val onArtists: () -> Unit = {},
    val onCity: () -> Unit = {},
    val onMyLocation: () -> Unit = {},
    val onSavedPlace: () -> Unit = {},
    val onRadius: (ConcertRadius) -> Unit = {},
    val onAnywhere: (Boolean) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onPick: (ConcertPerformer) -> Unit = {},
    val onPickAll: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onTickets: (String) -> Unit = {}
)

/** Music's concerts (MUS-003): the user's own artists on tour, then what is on around a place. */
@Composable
internal fun ConcertsPane(state: ConcertsState, words: TextFieldState, today: LocalDate, on: ConcertCallbacks) {
    var all by rememberSaveable { mutableStateOf(false) }
    Refreshes(state.refreshing, on.onRefresh) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = ((maxWidth - WIDEST) / 2).coerceAtLeast(AaruSpace.large)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(side, AaruSpace.medium, side, AaruSpace.section),
                verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
            ) {
                item("artists") { SectionTitle(stringResource(R.string.concerts_artists)) }
                onTour(state.artists, all, { all = !all }, today, on)
                around(state, words, today, on)
                item("credit") { Muted(stringResource(R.string.concerts_credit), small = true) }
            }
        }
    }
}

private fun LazyListScope.onTour(
    artists: ArtistsState,
    all: Boolean,
    onAll: () -> Unit,
    today: LocalDate,
    on: ConcertCallbacks
) {
    val came = artists.concerts
    val concerts = came?.items.orEmpty().distinctBy { it.id }
    when {
        came == null && artists.failed -> item("artists-failed") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted(stringResource(R.string.concerts_artists_failed), Modifier.weight(1f), lines = Int.MAX_VALUE)
                TextButton(on.onArtists) { Text(stringResource(Design.string.try_again)) }
            }
        }

        came == null -> item("artists-loading") {
            ConcertsLoading(2, stringResource(R.string.concerts_artists_loading))
        }

        concerts.isEmpty() -> item("artists-none") { Muted(noneWords(came), lines = Int.MAX_VALUE) }

        else -> {
            // One concert may be in both lists.
            items(if (all) concerts else concerts.take(FIRST), { "artist-${it.id}" }) {
                ConcertRow(it, today, on.onTickets)
            }
            if (concerts.size > FIRST) {
                item("artists-all") {
                    TextButton(onAll) {
                        Text(
                            if (all) {
                                stringResource(R.string.concerts_fewer)
                            } else {
                                stringResource(R.string.concerts_all, numeral(concerts.size))
                            }
                        )
                    }
                }
            }
            if (came.pending > 0) {
                item("artists-pending") {
                    Muted(
                        pluralStringResource(R.plurals.concerts_checking_more, came.pending, numeral(came.pending)),
                        lines = Int.MAX_VALUE
                    )
                }
            }
        }
    }
}

@Composable
private fun noneWords(came: ArtistConcerts): String = when {
    came.unavailable -> stringResource(R.string.concerts_artists_silent)
    came.pending > 0 -> pluralStringResource(R.plurals.concerts_checking, came.pending, numeral(came.pending))
    came.matched == 0 -> stringResource(R.string.concerts_artists_unknown)
    else -> stringResource(R.string.concerts_artists_none)
}

private const val FIRST = 5

/** A list's lines stay short enough to read on a wide window. */
private val WIDEST = 720.dp

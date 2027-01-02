package app.aaru.feature.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.aaru.api.generated.models.OnAirChannel
import app.aaru.api.generated.models.OnAirEpisode
import app.aaru.api.generated.models.OnAirShow
import app.aaru.design.AaruSpace
import app.aaru.design.CLEAR_OF_SEARCH
import app.aaru.design.Filling
import app.aaru.design.LoadFailed
import app.aaru.design.Loading
import app.aaru.design.Muted
import app.aaru.design.Refreshes
import app.aaru.design.dayWords
import app.aaru.rules.key
import app.aaru.shelf.Behind
import app.aaru.shelf.CardRow
import app.aaru.shelf.CardSizes
import app.aaru.shelf.CatalogPoster
import java.time.ZoneId
import java.time.ZoneOffset

/** The shows with a new episode this week, a row for each channel, in the server's order (DISC-003). */
@Composable
internal fun OnAir(state: OnAirState, known: Known, on: DiscoverCallbacks) {
    val channels = state.channels
    Refreshes(state.loading, on.onAir.onRefresh) {
        when {
            !channels.isNullOrEmpty() -> Channels(state, channels, known, on)

            state.loading || (channels == null && state.problem == null) -> Loading()

            channels == null -> Filling {
                LoadFailed(
                    stringResource(R.string.on_air_failed_title),
                    stringResource(R.string.on_air_failed_body),
                    on.onAir.onRefresh
                )
            }

            else -> Filling {
                LoadFailed(
                    stringResource(R.string.on_air_empty_title),
                    stringResource(R.string.on_air_empty_body),
                    on.onAir.onRefresh
                )
            }
        }
    }
}

@Composable
private fun Channels(state: OnAirState, channels: List<OnAirChannel>, known: Known, on: DiscoverCallbacks) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sizes = CardSizes.of(maxWidth)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = AaruSpace.medium, bottom = CLEAR_OF_SEARCH),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.xxlarge)
        ) {
            item("about") {
                Column(
                    Modifier.padding(horizontal = AaruSpace.large),
                    verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)
                ) {
                    Muted(stringResource(R.string.on_air_body))
                    state.problem?.let { Behind(it) }
                }
            }
            items(channels, key = { it.name }) { ChannelRow(it, state.zone, known, sizes, on) }
            item("credit") {
                Credit(listOf("TMDB", "TVmaze", "JustWatch"), Modifier.padding(horizontal = AaruSpace.large))
            }
        }
    }

@Composable
private fun ChannelRow(channel: OnAirChannel, zone: ZoneId, known: Known, sizes: CardSizes, on: DiscoverCallbacks) {
    val count = channel.shows.size
    CardRow(
        channel.name,
        channel.shows.distinctBy { it.item.key },
        { it.item.key },
        note = pluralStringResource(R.plurals.on_air_shows, count, count)
    ) { show ->
        known.card(show.item)?.let { card ->
            CatalogPoster(
                card,
                on.cards,
                Modifier.width(sizes.poster),
                lines = listOfNotNull(episodeWords(show.nextEpisode, zone), alsoWords(show)),
                onWatch = show.watchLink?.let { page -> { on.onAir.onWatch(page) } }
            )
        }
    }
}

/** "S2 E5 · Thu 9:00 PM" where the user is, or "S2 E5 · Thu, Oct 22" while only the day is known. */
@Composable
@ReadOnlyComposable
private fun episodeWords(episode: OnAirEpisode, zone: ZoneId): String {
    // A day alone is midnight in UTC, which is another day elsewhere.
    val time = episode.airsAt.atZoneSameInstant(if (episode.airTimeKnown) zone else ZoneOffset.UTC)
    val said = dayWords(time, if (episode.airTimeKnown) "EEEjmm" else "EEEMMMd")
    return stringResource(R.string.on_air_episode, episode.season, episode.number, said)
}

@Composable
@ReadOnlyComposable
private fun alsoWords(show: OnAirShow): String? = show.streamsOn
    ?.takeIf { it.isNotEmpty() }
    ?.let { services -> stringResource(R.string.on_air_also, listWords(services.map { it.name })) }

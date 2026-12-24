package app.aaru.feature.title

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.AlbumTrack
import app.aaru.api.generated.models.TitleWatch
import app.aaru.api.generated.models.WatchProvider
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Logo
import app.aaru.design.Muted
import app.aaru.rules.albumMinutes
import app.aaru.rules.discs

// The catalog's layer of the title: what it is about, an album's tracks, and where to watch it.

@Composable
internal fun AboutPanel(synopsis: String, modifier: Modifier = Modifier) {
    Panel(modifier) {
        PanelTitle(stringResource(R.string.about))
        Text(synopsis)
    }
}

/** Number, name and length. Nothing plays and nothing is ticked: an album has a status, not progress. */
@Composable
internal fun TracklistPanel(tracks: List<AlbumTrack>?, loading: Boolean, modifier: Modifier = Modifier) {
    Panel(modifier) {
        PanelTitle(stringResource(R.string.tracklist))
        when {
            !tracks.isNullOrEmpty() -> {
                val discs = discs(tracks)
                discs.forEach { disc ->
                    if (discs.size > 1) Muted(stringResource(R.string.disc, disc.number))
                    disc.tracks.forEach { Track(it) }
                }
                Muted(lengthWords(tracks))
            }

            loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))

            else -> Muted(stringResource(R.string.tracklist_none))
        }
    }
}

@Composable
private fun Track(track: AlbumTrack) {
    Row(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        Text(
            track.position.toString(),
            Modifier.widthIn(min = 24.dp),
            color = AaruTheme.colors.muted,
            textAlign = TextAlign.End
        )
        Text(track.name, Modifier.weight(1f))
        track.lengthMs?.let { Text(clock(it), color = AaruTheme.colors.muted) }
    }
}

/** "4:05". */
internal fun clock(millis: Int): String {
    val seconds = (millis + HALF_A_SECOND) / A_SECOND
    return "${seconds / A_MINUTE}:${(seconds % A_MINUTE).toString().padStart(2, '0')}"
}

private const val A_SECOND = 1000
private const val HALF_A_SECOND = 500
private const val A_MINUTE = 60

/** "12 tracks, 53 minutes", or the count alone while a length is missing. */
@Composable
private fun lengthWords(tracks: List<AlbumTrack>): String = listOfNotNull(
    pluralStringResource(R.plurals.tracks, tracks.size, tracks.size),
    albumMinutes(tracks)?.let { pluralStringResource(R.plurals.minutes, it, it) }
).joinToString()

/** Whether anything in the user's country has it. */
internal val TitleWatch.hasAny: Boolean get() = streaming.isNotEmpty() || rent.isNotEmpty() || buy.isNotEmpty()

/** Where a film or show can be watched (CAT-014). Aaru plays nothing: the one link is TMDB's page of every way. */
@Composable
internal fun PlacesPanel(places: TitleWatch, onOpenPage: (String) -> Unit, modifier: Modifier = Modifier) {
    Panel(modifier) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            PanelTitle(stringResource(R.string.places))
            places.link?.let { link ->
                val spoken = stringResource(R.string.places_all_description)
                TextButton({ onOpenPage(link) }, Modifier.semantics { contentDescription = spoken }) {
                    Text(stringResource(R.string.places_all), Modifier.padding(end = AaruSpace.small))
                    Icon(painterResource(R.drawable.ic_open), contentDescription = null)
                }
            }
        }
        Services(stringResource(R.string.places_stream), places.streaming)
        Services(stringResource(R.string.places_rent), places.rent)
        Services(stringResource(R.string.places_buy), places.buy)
        Muted(stringResource(R.string.places_credit), small = true)
    }
}

@Composable
private fun Services(label: String, services: List<WatchProvider>) {
    if (services.isEmpty()) return
    Column(
        Modifier.semantics(mergeDescendants = true) { },
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
    ) {
        Muted(label)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
            verticalArrangement = Arrangement.spacedBy(AaruSpace.small)
        ) {
            services.forEach { service ->
                Row(
                    Modifier
                        .border(1.dp, AaruTheme.colors.lineStrong, CircleShape)
                        .padding(horizontal = AaruSpace.medium, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    service.logoUrl?.let { Logo(it) }
                    Text(service.name, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

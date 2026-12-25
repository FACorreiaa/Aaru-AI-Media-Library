package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import app.aaru.api.generated.models.Episode
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.BETWEEN
import app.aaru.design.Backdrop
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.SwitchRow
import app.aaru.design.episodeCode
import app.aaru.rules.episode
import app.aaru.rules.neighbour
import app.aaru.rules.ref

/** One episode up close, with the same tick as the map. Previous and next walk the map's order. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EpisodeSheet(
    room: TitleContent.Room,
    shown: EpisodeRef,
    onTick: (EpisodeRef) -> Unit,
    onShow: (EpisodeRef) -> Unit,
    onClose: () -> Unit
) {
    val episode = room.title?.episode(shown) ?: return
    ModalBottomSheet(
        onDismissRequest = onClose,
        // At half height the way to the next episode would be under the edge.
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = AaruTheme.colors.paper
    ) {
        EpisodeSheetContent(room, episode, onTick, onShow)
    }
}

@Composable
internal fun EpisodeSheetContent(
    room: TitleContent.Room,
    episode: Episode,
    onTick: (EpisodeRef) -> Unit,
    onShow: (EpisodeRef) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AaruSpace.xlarge)
            .padding(bottom = AaruSpace.large),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
    ) {
        episode.stillUrl?.let { Backdrop(it, Modifier.clip(MaterialTheme.shapes.large)) }
        Column {
            Muted(episodeCode(episode.ref))
            Text(
                episodeName(episode),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            factWords(room, episode).takeIf { it.isNotEmpty() }?.let { Muted(it) }
        }
        SwitchRow(
            stringResource(R.string.episode_watched),
            episode.ref in room.watched,
            enabled = room.canTick(episode) && !room.isTicking(episode.ref)
        ) { onTick(episode.ref) }
        episode.overview?.takeIf { it.isNotBlank() }?.let { Text(it) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val before = room.title?.neighbour(episode.ref, -1)
            val after = room.title?.neighbour(episode.ref, 1)
            IconButton({ before?.let(onShow) }, enabled = before != null) {
                Icon(painterResource(Design.drawable.ic_previous), stringResource(R.string.episode_previous))
            }
            IconButton({ after?.let(onShow) }, enabled = after != null) {
                Icon(painterResource(Design.drawable.ic_next), stringResource(R.string.episode_following))
            }
        }
    }
}

/** "Aired Mar 3, 2024 · 48 min". */
@Composable
private fun factWords(room: TitleContent.Room, episode: Episode): String {
    val locale = LocalLocale.current.platformLocale
    val airs = episode.airsAt?.let { at ->
        val day = day(at, room.now.zone, locale, episode.airTimeKnown, withTime = true)
        stringResource(if (room.hasAired(episode)) R.string.episode_aired else R.string.episode_airs, day)
    }
    val length = episode.runtimeMinutes?.let { stringResource(R.string.title_minutes, it) }
    return listOfNotNull(airs, length).joinToString(BETWEEN)
}

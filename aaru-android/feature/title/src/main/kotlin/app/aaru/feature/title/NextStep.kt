package app.aaru.feature.title

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.design.AaruSpace
import app.aaru.design.CompactButton
import app.aaru.design.CompactOutlineButton
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.episodeCode
import app.aaru.design.label
import app.aaru.rules.CaughtUp
import app.aaru.rules.MediaKind

/** The next episode to mark, for a show with one waiting; the status; and whether the user is level with it. */
@Composable
internal fun NextStep(room: TitleContent.Room, on: TitleCallbacks, modifier: Modifier = Modifier) {
    // An album's header is centred, and has this under it.
    val from = if (room.kind == MediaKind.Music) Alignment.CenterHorizontally else Alignment.Start
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium, from),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.small),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        room.next?.takeIf { room.ticksKnown }?.let { next ->
            val words = if (room.run == null) R.string.mark_watched else R.string.mark_rewatched
            CompactButton({ on.episodes.onTick(next) }, enabled = !room.isTicking(next)) {
                Text(stringResource(words, episodeCode(next)))
            }
        }
        StatusMenu(room.entry.status, room.kind, on.item.onStatus)
        room.caughtUp?.let { Muted(caughtUpWords(it, room)) }
    }
}

@Composable
private fun caughtUpWords(caughtUp: CaughtUp, room: TitleContent.Room): String {
    val next = caughtUp.next
    val airs = next?.airsAt ?: return stringResource(R.string.caught_up)
    val day = shortDay(airs, room.now.zone, LocalLocale.current.platformLocale, next.airTimeKnown)
    return stringResource(R.string.caught_up_next, day)
}

@Composable
private fun StatusMenu(status: LibraryStatus, kind: MediaKind, onStatus: (LibraryStatus) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val words = stringResource(status.label(kind))
    val spoken = stringResource(R.string.status_of, words)
    Box {
        CompactOutlineButton({ open = true }, Modifier.semantics { contentDescription = spoken }) {
            Text(words)
            Icon(painterResource(Design.drawable.ic_expand), contentDescription = null)
        }
        DropdownMenu(open, { open = false }) {
            statuses.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label(kind))) },
                    onClick = {
                        open = false
                        onStatus(option)
                    },
                    modifier = Modifier.semantics { selected = option == status },
                    trailingIcon = {
                        if (option == status) Icon(painterResource(Design.drawable.ic_check), contentDescription = null)
                    }
                )
            }
        }
    }
}

package app.aaru.shelf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.ArtChip
import app.aaru.design.BETWEEN
import app.aaru.design.Backdrop
import app.aaru.design.CompactButton
import app.aaru.design.CompactOutlineButton
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.episodeCode
import app.aaru.rules.MediaKind
import app.aaru.rules.badge
import app.aaru.rules.canMark
import app.aaru.rules.episode
import app.aaru.rules.hasAired
import app.aaru.rules.kind
import java.time.ZonedDateTime

/** One airing up close (CAL-003): when and where, what it is about, its mark, and the way to its show. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AiringSheet(
    entry: CalendarEntry,
    now: ZonedDateTime,
    pending: Boolean,
    onMark: (Boolean) -> Unit,
    onShow: () -> Unit,
    onClose: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = AaruTheme.colors.paper
    ) {
        AiringSheetContent(entry, now, pending, onMark, onShow)
    }
}

@Composable
public fun AiringSheetContent(
    entry: CalendarEntry,
    now: ZonedDateTime,
    pending: Boolean,
    onMark: (Boolean) -> Unit,
    onShow: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AaruSpace.xlarge)
            .padding(bottom = AaruSpace.xlarge),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
    ) {
        (entry.stillUrl ?: entry.title.backdropUrl)?.let { Backdrop(it, Modifier.clip(MaterialTheme.shapes.large)) }
        Row(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            Poster(entry.title.posterUrl, entry.title.kind ?: MediaKind.Show, Modifier.width(72.dp))
            Column(verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
                Muted(entry.title.title + BETWEEN + episodeCode(entry.episode))
                Text(
                    entry.episodeName ?: stringResource(R.string.airing_unnamed, entry.number),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                entry.badge?.let { AiringBadgeChip(it) }
            }
        }
        Muted(whenWords(entry, now), lines = 4)
        entry.episodeOverview?.takeIf { it.isNotBlank() }?.let { Text(it) }
        Actions(entry, now, pending, onMark, onShow)
    }
}

@Composable
private fun Actions(
    entry: CalendarEntry,
    now: ZonedDateTime,
    pending: Boolean,
    onMark: (Boolean) -> Unit,
    onShow: () -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
        CompactButton({ onMark(!entry.watched) }, enabled = !pending && entry.canMark(now.toInstant())) {
            Icon(
                painterResource(if (entry.watched) Design.drawable.ic_check_circle else Design.drawable.ic_circle),
                contentDescription = null,
                Modifier.padding(end = AaruSpace.small)
            )
            Text(
                stringResource(
                    when {
                        entry.watched -> R.string.airing_watched
                        entry.hasAired(now.toInstant()) -> R.string.airing_mark
                        else -> R.string.airing_not_yet
                    }
                )
            )
        }
        CompactOutlineButton(
            onShow,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = AaruTheme.colors.ink),
            border = BorderStroke(1.dp, AaruTheme.colors.lineStrong)
        ) { Text(stringResource(R.string.airing_show)) }
    }
}

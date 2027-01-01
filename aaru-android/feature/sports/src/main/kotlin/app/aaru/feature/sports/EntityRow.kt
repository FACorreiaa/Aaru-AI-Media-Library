package app.aaru.feature.sports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportEntity
import app.aaru.data.sports.MarksMade
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.R as Design
import app.aaru.design.SectionTitle
import app.aaru.rules.ref

/** What to start with. */
internal fun LazyListScope.picks(picks: List<SportEntity>, on: EntityTaps) {
    if (picks.isEmpty()) return
    item("picks") { SectionTitle(stringResource(R.string.sports_start), Modifier.padding(AaruSpace.large)) }
    entities(picks, on)
}

internal fun LazyListScope.entities(found: List<SportEntity>, on: EntityTaps) =
    items(found, key = { "entity-${it.kind}-${it.id}" }, contentType = { "entity" }) { EntityRow(it, on) }

/** One league, team or player: its page, and whether it is followed. */
@Composable
private fun EntityRow(entity: SportEntity, on: EntityTaps) {
    val name = @Composable { inside: Modifier ->
        EntityName(
            entity,
            inside
                .clickable(
                    onClickLabel = stringResource(R.string.sports_opens_page),
                    role = Role.Button
                ) { on.to.onEntity(entity.ref, entity.name) }
                .heightIn(min = 56.dp)
                .padding(start = AaruSpace.large, top = AaruSpace.small, bottom = AaruSpace.small)
        )
    }
    if (LocalDensity.current.fontScale > LARGE_TEXT) {
        Column(Modifier.fillMaxWidth()) {
            name(Modifier.fillMaxWidth())
            FollowChip(entity, on.marks, on.taps, Modifier.padding(horizontal = AaruSpace.large))
        }
    } else {
        Row(
            Modifier.fillMaxWidth().padding(end = AaruSpace.large),
            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
            verticalAlignment = Alignment.CenterVertically
        ) {
            name(Modifier.weight(1f))
            FollowChip(entity, on.marks, on.taps)
        }
    }
}

/** Follow, or Following, which a tap takes back. */
@Composable
internal fun FollowChip(entity: SportEntity, marks: MarksMade, taps: SportTaps, modifier: Modifier = Modifier) {
    val follows = marks.follows(entity)
    val writing = entity.ref in marks.following
    val says = stringResource(R.string.sports_follow_this, entity.name)
    val busy = stringResource(Design.string.working)
    FilterChip(
        selected = follows,
        onClick = { taps.onFollow(entity.ref, !follows) },
        label = {
            Text(stringResource(if (follows) R.string.sports_following else R.string.sports_follow), maxLines = 1)
        },
        modifier = modifier.semantics {
            contentDescription = says
            if (writing) stateDescription = busy
        },
        enabled = !writing,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AaruTheme.colors.ink,
            selectedLabelColor = AaruTheme.colors.paper
        )
    )
}

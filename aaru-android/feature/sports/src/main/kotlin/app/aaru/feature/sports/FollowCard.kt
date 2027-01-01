package app.aaru.feature.sports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEvent
import app.aaru.api.generated.models.SportFavorite
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import app.aaru.design.card
import app.aaru.rules.ref

/** One follow: what is live, else what is next, and the last result. */
@Composable
internal fun FollowCard(
    favorite: SportFavorite,
    state: SportsState,
    on: SportsCallbacks,
    modifier: Modifier = Modifier
) = Column(modifier.fillMaxWidth().card().padding(bottom = AaruSpace.small)) {
    val entity = favorite.entity
    Row(verticalAlignment = Alignment.CenterVertically) {
        EntityName(
            entity,
            Modifier
                .weight(1f)
                .clickable(
                    onClickLabel = stringResource(R.string.sports_opens_page),
                    role = Role.Button
                ) { on.to.onEntity(entity.ref, entity.name) }
                .padding(start = AaruSpace.medium, top = AaruSpace.medium, bottom = AaruSpace.small)
        )
        if (favorite.live.isNotEmpty()) LiveChip()
        More(entity) { on.taps.onFollow(entity.ref, false) }
    }
    val row = @Composable { event: SportEvent ->
        EventRow(event, RowLook(state.now, showsDay = true), state.marks.stars(event), { on.to.onEvent(event.id) })
    }
    val next = favorite.next
    val last = favorite.last
    when {
        favorite.live.isNotEmpty() -> favorite.live.forEach { row(it) }

        next != null -> {
            Label(stringResource(R.string.sports_next))
            row(next)
        }

        favorite.pending -> QuietLine(
            stringResource(R.string.sports_fetching),
            Modifier.padding(AaruSpace.medium),
            true
        )

        last == null -> QuietLine(stringResource(R.string.sports_no_fixtures), Modifier.padding(AaruSpace.medium))
    }
    if (last != null) {
        Label(stringResource(R.string.sports_last))
        row(last)
    }
}

@Composable
private fun Label(text: String) =
    Muted(text, Modifier.padding(start = AaruSpace.medium, top = AaruSpace.small), small = true, lines = 1)

@Composable
private fun LiveChip() = Row(
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
    verticalAlignment = Alignment.CenterVertically
) {
    LiveDot()
    Text(
        stringResource(R.string.sports_live_chip),
        color = AaruTheme.colors.accent,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
    )
}

@Composable
private fun More(entity: SportEntity, onUnfollow: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) {
        Icon(painterResource(Design.drawable.ic_more), stringResource(R.string.sports_more_for, entity.name))
    }
    DropdownMenu(open, { open = false }) {
        DropdownMenuItem(
            { Text(stringResource(R.string.sports_unfollow, entity.name)) },
            onClick = {
                open = false
                onUnfollow()
            }
        )
    }
}

/** Its sport's symbol, its name and what it is. */
@Composable
internal fun EntityName(entity: SportEntity, modifier: Modifier = Modifier) = Row(
    modifier,
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) {
    SportSymbol(entity.sport, 40.dp)
    Column(Modifier.weight(1f)) {
        Text(entity.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Muted(entityWords(entity), small = true)
    }
}

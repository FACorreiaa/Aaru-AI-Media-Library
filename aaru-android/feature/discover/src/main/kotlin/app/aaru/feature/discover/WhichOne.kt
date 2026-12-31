package app.aaru.feature.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Face
import app.aaru.design.Muted
import app.aaru.design.R as Design

/** Who the typed name may be, then everything with the name in it: festivals, and bills that name no act. */
internal fun LazyListScope.whichOne(picks: Picks, on: ArtistCallbacks) {
    val performers = picks.performers
    if (performers == null) {
        item("looking") { ConcertsLoading(rows = 3, stringResource(R.string.concerts_looking)) }
        return
    }
    item("which") {
        Column {
            Muted(stringResource(R.string.concerts_which), Modifier.semantics { heading() })
            performers.forEach { performer ->
                PickRow({ on.onPick(performer) }) {
                    Face(performer.name, performer.imageUrl, Modifier.size(FACE))
                    Text(performer.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            PickRow({ on.onPickAll(picks.name) }) {
                Box(Modifier.size(FACE), Alignment.Center) {
                    Icon(
                        painterResource(Design.drawable.ic_search),
                        contentDescription = null,
                        tint = AaruTheme.colors.muted
                    )
                }
                Muted(stringResource(R.string.concerts_pick_all, picks.name))
            }
        }
    }
}

@Composable
private fun PickRow(onClick: () -> Unit, content: @Composable () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 56.dp)
        .padding(vertical = AaruSpace.small),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium),
    verticalAlignment = Alignment.CenterVertically
) { content() }

private val FACE = 40.dp

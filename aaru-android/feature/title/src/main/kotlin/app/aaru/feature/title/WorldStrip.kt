package app.aaru.feature.title

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.World
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.R as Design
import java.util.UUID

/** The World of [title] once there is a map of it, read again each time the page is come back to. */
@Composable
internal fun rememberWorld(title: UUID?): World? {
    if (title == null) return null
    val model = hiltViewModel<WorldViewModel, WorldViewModel.Factory>(key = "world $title") { it.create(title) }
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    return state.ready
}

/** The larger story a title is part of and how far the user is in it, over its Related. It opens the map. */
@Composable
internal fun WorldStrip(world: World, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val name = world.name.orEmpty()
    val says = stringResource(R.string.world_strip, name, worldCount(world.finished, world.total))
    val shape = MaterialTheme.shapes.extraLarge
    val colors = AaruTheme.colors
    Panel(
        modifier
            // The one lit edge in this part of the page.
            .border(1.dp, Brush.verticalGradient(listOf(colors.accent, colors.line)), shape)
            .clip(shape)
            .clickable(onClickLabel = stringResource(R.string.world_open), role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = says }
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted(stringResource(R.string.world), Modifier.weight(1f))
            Icon(painterResource(Design.drawable.ic_next), contentDescription = null, tint = colors.muted)
        }
        Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        WorldProgress(world.finished, world.total, world.kinds)
    }
}

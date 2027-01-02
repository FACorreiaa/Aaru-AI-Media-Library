package app.aaru.feature.title

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldState
import app.aaru.design.AaruMotion
import app.aaru.design.AaruSpace
import app.aaru.design.LoadFailed
import app.aaru.design.MainButton
import app.aaru.design.Muted
import app.aaru.design.OutlineButton
import app.aaru.design.OwlMessage
import app.aaru.design.PageBar
import app.aaru.design.SectionTitle
import app.aaru.design.ToastHost
import app.aaru.design.numeral
import app.aaru.rules.missing
import app.aaru.shelf.Behind

/** One World, whole: its name, how far the user is, the map, a picture of their path, and "Add the rest". */
@Composable
internal fun WorldScreen(
    page: WorldPage,
    toasts: SnackbarHostState,
    on: WorldCallbacks,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier,
        topBar = { PageBar(stringResource(R.string.world), on.onBack) },
        snackbarHost = { ToastHost(toasts) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Column(
            Modifier
                .padding(inside)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            val world = page.ready
            when {
                world != null -> Whole(page, world, on)

                page.problem != null && !page.loading ->
                    LoadFailed(stringResource(R.string.world_failed), words(page.problem), on.onRetry)

                page.loading -> Mapping()

                page.world?.state == WorldState.building -> LoadFailed(
                    stringResource(R.string.world_building),
                    stringResource(R.string.world_building_body),
                    on.onRetry
                )

                else -> OwlMessage(stringResource(R.string.world_none), stringResource(R.string.world_none_body))
            }
        }
    }
}

@Composable
private fun Mapping() = Column(
    Modifier
        .fillMaxWidth()
        .padding(AaruSpace.section),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)
) {
    CircularProgressIndicator()
    Muted(stringResource(R.string.world_mapping))
}

@Composable
private fun Whole(page: WorldPage, world: World, on: WorldCallbacks) {
    val inset = Modifier.padding(horizontal = AaruSpace.large)
    Column(
        Modifier.padding(vertical = AaruSpace.medium),
        verticalArrangement = Arrangement.spacedBy(AaruSpace.large)
    ) {
        Column(inset.widthIn(max = WIDEST), verticalArrangement = Arrangement.spacedBy(AaruSpace.small)) {
            page.problem?.takeIf { !page.loading }?.let { Behind(it) }
            SectionTitle(world.name.orEmpty())
            WorldProgress(world.finished, world.total, world.kinds)
            if (world.truncated) Muted(stringResource(R.string.world_truncated), lines = Int.MAX_VALUE)
            if (world.partial) Muted(stringResource(R.string.world_partial), lines = Int.MAX_VALUE)
        }
        Box(Modifier.fadesInOnce()) {
            WorldMap(world, on.onOpen, around = PaddingValues(horizontal = AaruSpace.large))
        }
        Column(inset.widthIn(max = WIDEST), verticalArrangement = Arrangement.spacedBy(AaruSpace.medium)) {
            WorldLegend()
            MainButton(stringResource(R.string.world_share), { on.onShare(world) })
            if (world.missing > 0) {
                OutlineButton(
                    stringResource(R.string.world_add, numeral(world.missing)),
                    on.onPlan,
                    working = page.planning
                )
                Muted(stringResource(R.string.world_add_body), small = true)
            }
            Muted(stringResource(R.string.graph_credit), small = true)
        }
    }
}

/** The map arrives once and then holds still, also when it is come back to. */
@Composable
private fun Modifier.fadesInOnce(): Modifier {
    var arrived by rememberSaveable { mutableStateOf(false) }
    val shown = remember { Animatable(if (arrived) 1f else 0f) }
    LaunchedEffect(Unit) {
        arrived = true
        shown.animateTo(1f, tween(AaruMotion.slow, easing = AaruMotion.ease))
    }
    return graphicsLayer { alpha = shown.value }
}

private val WIDEST = 480.dp

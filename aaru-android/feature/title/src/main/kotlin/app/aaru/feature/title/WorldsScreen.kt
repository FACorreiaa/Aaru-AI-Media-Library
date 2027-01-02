package app.aaru.feature.title

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.api.generated.models.WorldSummary
import app.aaru.design.AaruSpace
import app.aaru.design.Filling
import app.aaru.design.LoadFailed
import app.aaru.design.Loading
import app.aaru.design.Muted
import app.aaru.design.OwlMessage
import app.aaru.design.PageBar
import app.aaru.design.Poster
import app.aaru.design.R as Design
import app.aaru.design.Refreshes
import app.aaru.design.card
import app.aaru.design.whole
import app.aaru.rules.MediaKind
import app.aaru.rules.kind
import app.aaru.shelf.Behind
import java.util.UUID

/** Every World the user has a title in. [onOpen] is given one of their titles in it, which leads to its map. */
@Composable
public fun WorldsRoute(onBack: () -> Unit, onOpen: (UUID) -> Unit, modifier: Modifier = Modifier) {
    val model = hiltViewModel<WorldsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { model.refresh() }
    WorldsScreen(state, model::refresh, onOpen, onBack, modifier)
}

/** Those with something left first, as the server orders them. */
@Composable
internal fun WorldsScreen(
    page: WorldsPage,
    onRefresh: () -> Unit,
    onOpen: (UUID) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val worlds = page.worlds
    Scaffold(
        modifier,
        topBar = { PageBar(stringResource(R.string.worlds), onBack) },
        contentWindowInsets = WindowInsets()
    ) { inside ->
        Box(Modifier.padding(inside).fillMaxSize()) {
            Refreshes(page.loading, onRefresh) {
                when {
                    worlds == null && page.problem != null && !page.loading -> Filling {
                        LoadFailed(stringResource(R.string.worlds_failed), words(page.problem), onRefresh)
                    }

                    worlds == null -> Loading()

                    worlds.isEmpty() -> Filling {
                        OwlMessage(stringResource(R.string.worlds_none), stringResource(R.string.worlds_none_body))
                    }

                    else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyVerticalGrid(
                            GridCells.Adaptive(NARROWEST),
                            Modifier.widthIn(max = WIDEST),
                            contentPadding = PaddingValues(AaruSpace.large),
                            verticalArrangement = Arrangement.spacedBy(AaruSpace.medium),
                            horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
                        ) {
                            page.problem?.takeIf { !page.loading }?.let { whole("behind") { Behind(it) } }
                            items(worlds, key = { it.id.toString() }) { world -> WorldRow(world, onOpen) }
                        }
                    }
                }
            }
        }
    }
}

/** One World: a poster, its name, how far the user is, and what comes next. */
@Composable
private fun WorldRow(world: WorldSummary, onOpen: (UUID) -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.extraLarge)
        .clickable(onClickLabel = stringResource(R.string.world_open)) { onOpen(world.titleId) }
        .semantics(mergeDescendants = true) { }
        .card()
        .padding(AaruSpace.large),
    horizontalArrangement = Arrangement.spacedBy(AaruSpace.medium)
) {
    Poster(
        world.posterUrl,
        world.kinds.firstNotNullOfOrNull { it.kind } ?: MediaKind.Film,
        Modifier.width(POSTER),
        MaterialTheme.shapes.small
    )
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AaruSpace.xsmall)) {
        Text(
            world.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        WorldProgress(world.finished, world.total, world.kinds)
        val next = world.startHere?.title
        when {
            world.finished >= world.total -> Row(
                horizontalArrangement = Arrangement.spacedBy(AaruSpace.xsmall),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FinishedMark()
                Muted(stringResource(Design.string.status_finished), small = true)
            }

            next != null -> Muted(stringResource(R.string.worlds_next, next), small = true)
        }
    }
}

private val POSTER = 56.dp
private val NARROWEST = 300.dp
private val WIDEST = 1100.dp

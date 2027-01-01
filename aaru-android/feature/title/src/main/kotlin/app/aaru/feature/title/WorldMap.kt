package app.aaru.feature.title

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldLane
import app.aaru.api.generated.models.WorldLaneKind
import app.aaru.api.generated.models.WorldTitle
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.design.Poster
import app.aaru.design.Tag
import app.aaru.design.icon
import app.aaru.design.label
import app.aaru.rules.GraphPoint
import app.aaru.rules.TreeRowHeight
import app.aaru.rules.WorldPlan
import app.aaru.rules.WorldSizes
import app.aaru.rules.finished
import app.aaru.rules.isFinished
import app.aaru.rules.kind
import app.aaru.rules.year
import app.aaru.shelf.CardName
import app.aaru.shelf.R as Shelf
import kotlin.math.roundToInt

/**
 * A World drawn (GRAPH-007): a row for each kind, its titles along a rail, and a rung where the story crossed into
 * another kind. The server places everything. It scrolls sideways when it is wider than the page, and is read lane by
 * lane: the lines are decoration.
 */
@Composable
internal fun WorldMap(
    world: World,
    onOpen: (WorldTitle, WorldLaneKind) -> Unit,
    modifier: Modifier = Modifier,
    around: PaddingValues = PaddingValues()
) {
    val plan = remember(world) { mutableStateOf<WorldPlan?>(null) }
    val colors = AaruTheme.colors
    Box(modifier.horizontalScroll(rememberScrollState()).padding(around)) {
        Layout(
            content = {
                // A lane's name, then its titles: also the order they are read in.
                world.lanes.forEach { lane ->
                    LaneName(lane)
                    lane.titles.forEach { title -> WorldTile(title, lane.kind, title.key == world.startHere, onOpen) }
                }
            },
            modifier = Modifier.drawBehind { plan.value?.let { drawLines(it, colors.accent, colors.lineStrong) } }
        ) { measurables, _ ->
            val parts = measurables.map { it.measure(Constraints()) }.iterator()
            val lanes = world.lanes.map { lane -> parts.next() to lane.titles.map { parts.next() } }
            val tile = lanes.first().second.first().width.toFloat()
            val rows = lanes.map { (name, tiles) ->
                TreeRowHeight(name.height + LABEL_GAP.toPx(), tiles.maxOf { it.height }.toFloat())
            }
            val sizes = WorldSizes(
                tile = tile,
                gap = GAP.toPx(),
                laneGap = LANE_GAP.toPx(),
                middle = tile * HALF_A_POSTER,
                inset = tile * (1 - SIDE) / 2,
                clear = CLEAR.toPx()
            )
            val made = WorldPlan(world, rows, sizes)
            plan.value = made
            // A lane's name can be wider than its titles.
            val width = lanes.maxOf { (name) -> name.width }.toFloat().coerceAtLeast(made.width)
            layout(width.roundToInt(), made.height.roundToInt()) {
                lanes.forEachIndexed { lane, (name, tiles) ->
                    place(name, made.label(lane))
                    tiles.forEachIndexed { at, card -> place(card, made.tile(lane, at)) }
                }
            }
        }
    }
}

private fun Placeable.PlacementScope.place(part: Placeable, at: GraphPoint) =
    part.place(at.x.roundToInt(), at.y.roundToInt())

/** "Books 3 of 6". */
@Composable
private fun LaneName(lane: WorldLane) {
    val kind = lane.kind.kind ?: return
    Row(
        Modifier.semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(AaruSpace.small),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(kind.icon), contentDescription = null, Modifier.size(20.dp), AaruTheme.colors.accent)
        Text(stringResource(kind.label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Muted(worldCount(lane.finished, lane.titles.size), small = true)
    }
}

/**
 * One title of the map, which opens its page. A finished one is ticked, the one to go to is ringed, one that is not in
 * the library is quieter unless it is the next step, and a side story is smaller and keeps its column.
 */
@Composable
private fun WorldTile(
    title: WorldTitle,
    lane: WorldLaneKind,
    startsHere: Boolean,
    onOpen: (WorldTitle, WorldLaneKind) -> Unit
) {
    val kind = lane.kind ?: return
    val says = spoken(title, lane, startsHere)
    val shape = MaterialTheme.shapes.small
    val steps = startsHere || title.next
    Column(
        Modifier
            .width(relatedCardWidth())
            .clip(shape)
            .clickable(onClickLabel = stringResource(Shelf.string.library_open_title)) { onOpen(title, lane) }
            .semantics(mergeDescendants = true) { contentDescription = says }
    ) {
        Box(Modifier.aspectRatio(POSTER).clearAndSetSemantics { }, contentAlignment = Alignment.BottomCenter) {
            // Around the cover only, so the chip is on a square one too.
            Box(Modifier.fillMaxWidth(if (title.side) SIDE else 1f)) {
                Poster(
                    title.posterUrl,
                    kind,
                    Modifier
                        .then(if (startsHere) Modifier.border(3.dp, AaruTheme.colors.accent, shape) else Modifier)
                        .alpha(if (title.libraryItemId == null && !steps) AaruAlpha.half else 1f),
                    shape
                )
                if (title.isFinished) FinishedMark(Modifier.align(Alignment.BottomEnd).padding(AaruSpace.xsmall))
                if (steps) {
                    Tag(
                        stringResource(if (startsHere) R.string.related_start else R.string.world_next),
                        Modifier.align(Alignment.TopStart).padding(AaruSpace.xsmall),
                        strong = true
                    )
                }
            }
        }
        Column(Modifier.clearAndSetSemantics { }.padding(top = AaruSpace.xsmall)) {
            val isLarge = LocalDensity.current.fontScale > LARGE_TEXT
            CardName(title.ref.title.orEmpty(), lines = if (isLarge) LARGE_LINES else 2)
            title.year?.let { Muted(it, small = true) }
        }
    }
}

/** "Dune Messiah, 1969, not in your library, next in this row". */
@Composable
private fun spoken(title: WorldTitle, lane: WorldLaneKind, startsHere: Boolean): String = listOfNotNull(
    title.ref.title,
    title.year,
    if (title.side) stringResource(R.string.world_side_story) else null,
    title.status?.let { stringResource(it.label(lane.kind)) } ?: stringResource(R.string.tree_not_yours),
    when {
        startsHere -> stringResource(R.string.world_start_here)
        title.next -> stringResource(R.string.world_next_here)
        else -> null
    }
).joinToString()

private val GAP = 24.dp
private val LANE_GAP = 32.dp
private val LABEL_GAP = 8.dp
private val CLEAR = 6.dp
private const val POSTER = 2f / 3f

/** Halfway down a 2:3 poster, in its widths. */
private const val HALF_A_POSTER = 0.75f

/** A side story's poster, in a whole one's width. */
private const val SIDE = 0.8f
private const val LARGE_TEXT = 1.5f
private const val LARGE_LINES = 4

package app.aaru.feature.title

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationNode
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.rules.GraphPlan
import app.aaru.rules.GraphSizes
import app.aaru.rules.centre
import app.aaru.rules.isStep
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/**
 * A relation graph drawn as the server placed it (GRAPH-002, GRAPH-004). It scrolls both ways, two fingers zoom it,
 * and it opens on its centre. With [onCentre] every other title can become that.
 */
@Composable
internal fun GraphCanvas(
    graph: RelationGraph,
    onOpen: (RelationNode) -> Unit,
    modifier: Modifier = Modifier,
    onCentre: ((RelationNode) -> Unit)? = null
) {
    val across = rememberScrollState()
    val down = rememberScrollState()
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    // Each graph has its own: the places of the one before mean nothing in this one.
    val plan = remember(graph) { mutableStateOf<GraphPlan?>(null) }
    OpensOnCentre(graph, plan, zoom, across, down)
    Box(
        modifier
            .fillMaxSize()
            .pinches { change ->
                val next = (zoom * change).coerceIn(SMALLEST, LARGEST)
                across.keepsMiddle(next / zoom)
                down.keepsMiddle(next / zoom)
                zoom = next
            }
            .horizontalScroll(across)
            .verticalScroll(down)
    ) {
        Cards(graph, plan, Modifier.zoomed(zoom).padding(AaruSpace.large)) { node ->
            GraphCard(node, node.key == graph.startHere, onOpen, onCentre)
        }
    }
}

/** Once for each graph: a read that only brought it up to date leaves the user where they are. */
@Composable
private fun OpensOnCentre(
    graph: RelationGraph,
    plan: MutableState<GraphPlan?>,
    zoom: Float,
    across: ScrollState,
    down: ScrollState
) {
    val centre = graph.centre
    var shown by rememberSaveable { mutableStateOf<String?>(null) }
    val card = with(LocalDensity.current) { relatedCardWidth().toPx() }
    LaunchedEffect(centre?.key, graph.order) {
        val now = "${centre?.key} ${graph.order}"
        if (centre == null || shown == now) return@LaunchedEffect
        val at = snapshotFlow { plan.value }.filterNotNull().first().at(centre)
        across.scrollTo(((at.x + card / 2) * zoom - across.viewportSize / 2).roundToInt())
        down.scrollTo((at.y * zoom).roundToInt())
        shown = now
    }
}

@Composable
private fun GraphCard(
    node: RelationNode,
    startsHere: Boolean,
    onOpen: (RelationNode) -> Unit,
    onCentre: ((RelationNode) -> Unit)?
) {
    val colors = AaruTheme.colors
    val here = stringResource(R.string.graph_centre_here)
    Column(
        // The lines pass behind it.
        Modifier.background(colors.paper)
    ) {
        RelatedCard(
            node,
            startsHere,
            { onOpen(node) },
            if (node.centre) Modifier.semantics { stateDescription = here } else Modifier,
            if (node.centre) Modifier.border(3.dp, colors.accent, MaterialTheme.shapes.medium) else Modifier
        )
        if (onCentre != null && !node.centre) {
            val says = stringResource(R.string.graph_centre_on, node.ref.title.orEmpty())
            TextButton(
                { onCentre(node) },
                Modifier.semantics { contentDescription = says },
                // Its words begin where the card's do.
                contentPadding = PaddingValues(end = AaruSpace.large)
            ) {
                Text(stringResource(R.string.graph_centre))
            }
        }
    }
}

/** Each title's card in its place, over the lines between them. [plan] is told where that is. */
@Composable
private fun Cards(
    graph: RelationGraph,
    plan: MutableState<GraphPlan?>,
    modifier: Modifier,
    card: @Composable (RelationNode) -> Unit
) {
    val words = lineLabels(graph)
    val colors = AaruTheme.colors
    val widest = words.values.maxOfOrNull { it.size.width } ?: 0
    Layout(
        content = { graph.nodes.forEach { node -> Box { card(node) } } },
        modifier = modifier.drawBehind {
            plan.value?.lines?.forEach { line ->
                drawLine(line, if (line.relation.isStep) colors.accent else colors.muted)
                words[line.relation]?.let { drawLabel(it, line, colors.paper) }
            }
        }
    ) { measurables, _ ->
        val cards = measurables.map { it.measure(Constraints()) }
        val width = cards.maxOfOrNull { it.width } ?: 0
        val sizes = GraphSizes(
            card = width.toFloat(),
            // Room to say what a line is, where any says it.
            columnGap = maxOf(COLUMN_GAP.toPx(), widest + AaruSpace.medium.toPx()),
            laneGap = LANE_GAP.toPx() + (words.values.maxOfOrNull { it.size.height } ?: 0),
            anchor = width * HALF_A_POSTER
        )
        val made = GraphPlan(graph, cards.map { it.height.toFloat() }, sizes)
        plan.value = made
        layout(made.width.roundToInt(), made.height.roundToInt()) {
            graph.nodes.zip(cards).forEach { (node, card) -> place(card, made, node) }
        }
    }
}

private fun Placeable.PlacementScope.place(card: Placeable, plan: GraphPlan, node: RelationNode) =
    plan.at(node).let { card.place(it.x.roundToInt(), it.y.roundToInt()) }

/** Two fingers zoom by what is given to [onZoom]. One finger is left to the scrolling. */
private fun Modifier.pinches(onZoom: (Float) -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.count { it.pressed } > 1) {
                onZoom(event.calculateZoom())
                event.changes.forEach { it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}

/** What is in the middle of the window stays there while everything grows by [change]. */
private fun ScrollState.keepsMiddle(change: Float) {
    dispatchRawDelta((value + viewportSize / 2f) * (change - 1))
}

/** Drawn [zoom] times as large, and taking that much room. */
private fun Modifier.zoomed(zoom: Float): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    layout((content.width * zoom).roundToInt(), (content.height * zoom).roundToInt()) {
        content.placeWithLayer(0, 0) {
            scaleX = zoom
            scaleY = zoom
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

private val COLUMN_GAP = 40.dp
private val LANE_GAP = 16.dp

/** Halfway down a 2:3 poster, in its widths. */
private const val HALF_A_POSTER = 0.75f
private const val SMALLEST = 0.5f
private const val LARGEST = 2f

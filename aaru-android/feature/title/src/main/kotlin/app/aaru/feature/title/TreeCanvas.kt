package app.aaru.feature.title

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.aaru.api.generated.models.TitleTree
import app.aaru.api.generated.models.TreeBranch
import app.aaru.api.generated.models.TreeBranchKind
import app.aaru.api.generated.models.TreeNode
import app.aaru.design.AaruAlpha
import app.aaru.design.AaruMotion
import app.aaru.design.AaruTheme
import app.aaru.design.Muted
import app.aaru.rules.GraphPoint
import app.aaru.rules.TreeLine
import app.aaru.rules.TreePlan
import app.aaru.rules.TreeRowHeight
import app.aaru.rules.TreeSizes
import kotlin.math.roundToInt

/**
 * The tree drawn the way a game draws its skills: the title, a trunk down from it, and a row for each branch. It
 * scrolls sideways when it is wider than the page. [arrives]: the lines and then the tiles come in, once.
 */
@Composable
internal fun TreeCanvas(
    tree: TitleTree,
    onOpen: (TreeNode) -> Unit,
    modifier: Modifier = Modifier,
    arrives: Boolean = false
) {
    val colors = AaruTheme.colors
    val plan = remember(tree) { mutableStateOf<TreePlan?>(null) }
    Box(modifier.horizontalScroll(rememberScrollState())) {
        Box(
            Modifier
                .matchParentSize()
                .arriving(arrives, 0)
                .drawBehind {
                    val stroke = Stroke(2.dp.toPx())
                    val (lit, quiet) = plan.value?.lines.orEmpty().partition { it.lit }
                    // One path, or the trunk would be darker where more than one row's line runs down it.
                    drawPath(path(quiet), colors.muted.copy(alpha = AaruAlpha.half), style = stroke)
                    drawPath(path(lit), colors.accent, style = stroke)
                }
        )
        Layout(contents = contents(tree, onOpen, arrives)) { (roots, labels, tiles), _ ->
            val root = roots.single().measure(Constraints())
            val names = labels.map { it.measure(Constraints()) }
            val rows = rows(tree, tiles)
            val heights = names.zip(rows).mapIndexed { row, (name, cards) ->
                val highest = cards.maxOf { it.height }
                TreeRowHeight(
                    name.height + LABEL_GAP.toPx(),
                    maxOf(
                        highest,
                        if (row ==
                            0
                        ) {
                            root.height
                        } else {
                            0
                        }
                    ).toFloat()
                )
            }
            val sizes = TreeSizes(
                tile = root.width.toFloat(),
                gap = GAP.toPx(),
                trunk = TRUNK.toPx(),
                rowGap = ROW_GAP.toPx(),
                middle = root.width * HALF_A_POSTER
            )
            val made = TreePlan(tree, heights, sizes)
            plan.value = made
            // A long name can be wider than its row.
            val width = names.indices.maxOf { made.label(it).x + names[it].width }.coerceAtLeast(made.width)
            layout(width.roundToInt(), made.height.roundToInt()) {
                place(root, made.root)
                names.forEachIndexed { row, name -> place(name, made.label(row)) }
                rows.forEachIndexed { row, cards ->
                    cards.forEachIndexed { at, card -> place(card, made.tile(row, at)) }
                }
            }
        }
    }
}

private fun path(lines: List<TreeLine>) = Path().apply {
    for (line in lines) line.points.forEachIndexed { at, (x, y) -> if (at == 0) moveTo(x, y) else lineTo(x, y) }
}

/** The title, each row's label, and every row's tiles one after another. */
private fun contents(tree: TitleTree, onOpen: (TreeNode) -> Unit, arrives: Boolean): List<@Composable () -> Unit> =
    listOf(
        { TreeTile(tree.root, {}, Modifier.arriving(arrives, 1)) },
        {
            tree.branches.forEach { branch ->
                Muted(branchWords(branch), Modifier.arriving(arrives, 1).semantics { heading() }, small = true)
            }
        },
        {
            tree.branches.flatMap { branch -> branch.nodes.map { branch.kind to it } }
                .forEachIndexed { at, (branch, node) ->
                    // A row above it that a choice hides does not load its posters again.
                    key(branch, node.key) { TreeTile(node, onOpen, Modifier.arriving(arrives, at + 2)) }
                }
        }
    )

private fun rows(tree: TitleTree, tiles: List<Measurable>): List<List<Placeable>> {
    val left = tiles.iterator()
    return tree.branches.map { branch -> branch.nodes.map { left.next().measure(Constraints()) } }
}

private fun Placeable.PlacementScope.place(part: Placeable, at: GraphPoint) =
    part.place(at.x.roundToInt(), at.y.roundToInt())

/** It fades in and rises a little, a beat after the part before it. The phone's own setting turns that off. */
@Composable
private fun Modifier.arriving(arrives: Boolean, place: Int): Modifier {
    if (!arrives) return this
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(AaruMotion.base, place * BEAT_MILLIS, AaruMotion.ease)) }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1 - shown.value) * RISE.toPx()
    }
}

/** "Director · Denis Villeneuve", "Series". */
@Composable
internal fun branchWords(branch: TreeBranch): String {
    val role = stringResource(
        when (branch.kind) {
            TreeBranchKind.adaptation -> R.string.tree_adaptations
            TreeBranchKind.secondActor -> R.string.tree_also_starring
            else -> personWords(branch.kind)
        }
    )
    return listOfNotNull(role, branch.label).joinToString(" · ")
}

/** What a person did, which is what a choice says: the row has the name, so three fit one line. */
internal fun personWords(kind: TreeBranchKind): Int = when (kind) {
    TreeBranchKind.director -> R.string.tree_director
    TreeBranchKind.creator -> R.string.tree_creator
    TreeBranchKind.studio -> R.string.tree_studio
    TreeBranchKind.author -> R.string.tree_author
    TreeBranchKind.artist -> R.string.tree_artist
    TreeBranchKind.leadActor -> R.string.tree_lead
    TreeBranchKind.secondActor -> R.string.tree_second
    TreeBranchKind.series, TreeBranchKind.adaptation, TreeBranchKind.unknown -> R.string.tree_series
}

private val GAP = 24.dp
private val TRUNK = 44.dp
private val ROW_GAP = 12.dp
private val LABEL_GAP = 4.dp
private val RISE = 6.dp
private const val BEAT_MILLIS = 40

/** Halfway down a 2:3 poster, in its widths. */
private const val HALF_A_POSTER = 0.75f

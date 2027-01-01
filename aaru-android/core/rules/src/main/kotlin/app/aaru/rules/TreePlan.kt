package app.aaru.rules

import app.aaru.api.generated.models.TitleTree

/** A line of the tree, straight or turning at right angles. [lit]: it leads to a title the user finished. */
public data class TreeLine(val points: List<GraphPoint>, val lit: Boolean)

/**
 * What the tree's tiles measure, all in one unit.
 *
 * @property gap between two tiles of a row, [trunk] between the title on screen and every row.
 * @property middle how far down a tile a line meets it.
 */
public data class TreeSizes(val tile: Float, val gap: Float, val trunk: Float, val rowGap: Float, val middle: Float)

/** How high one row's label is, and the highest of its tiles. */
public data class TreeRowHeight(val label: Float, val tiles: Float)

/**
 * Where a title tree's tiles and lines go: the title on the left, a trunk down from it, and each branch a row to its
 * right. A row is as high as its highest tile, so larger text covers nothing.
 *
 * @param rows the heights of each branch's row. The first has the title itself in it too.
 */
public class TreePlan(private val tree: TitleTree, rows: List<TreeRowHeight>, private val sizes: TreeSizes) {
    /** Where each row begins, and after them where another would. */
    private val tops = rows.runningFold(0f) { top, row -> top + row.label + row.tiles + sizes.rowGap }
    private val tiles = tops.zip(rows) { top, row -> top + row.label }
    private val first = sizes.tile + sizes.trunk

    public val width: Float = first + tree.branches.maxOf { it.nodes.size } * (sizes.tile + sizes.gap) - sizes.gap
    public val height: Float = tops.last() - sizes.rowGap

    public val root: GraphPoint = GraphPoint(0f, tiles.first())

    public fun label(row: Int): GraphPoint = GraphPoint(first, tops[row])

    public fun tile(row: Int, place: Int): GraphPoint = GraphPoint(first + place * (sizes.tile + sizes.gap), tiles[row])

    /** One into each tile: from the title, or down the trunk, for a row's first, and from its neighbour for the rest. */
    public val lines: List<TreeLine>
        get() = tree.branches.flatMapIndexed { row, branch ->
            val y = tiles[row] + sizes.middle
            branch.nodes.mapIndexed { place, node ->
                val end = tile(row, place).x
                val before = when {
                    place > 0 -> listOf(GraphPoint(end - sizes.gap, y))
                    row == 0 -> listOf(GraphPoint(sizes.tile, y))
                    else -> (sizes.tile + sizes.trunk / 2).let { x -> listOf(GraphPoint(x, middle), GraphPoint(x, y)) }
                }
                TreeLine(before + GraphPoint(end, y), node.isLit)
            }
        }

    private val middle = tiles.first() + sizes.middle
}

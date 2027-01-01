package app.aaru.rules

import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationNode

/** A place on the graph, from its top left. */
public data class GraphPoint(val x: Float, val y: Float)

/**
 * An edge drawn: level from [start] to [bend], then curving to [end], or straight down when both are in one
 * column. It passes behind the cards. [label] is the middle of the gap before the later card, where there is room
 * to say what the [relation] is.
 */
public data class GraphLine(
    val start: GraphPoint,
    val bend: GraphPoint,
    val end: GraphPoint,
    val label: GraphPoint,
    val relation: Relation
)

/** What the graph's cards measure, all in one unit. [anchor] is how far down a card a line meets it. */
public data class GraphSizes(val card: Float, val columnGap: Float, val laneGap: Float, val anchor: Float)

/**
 * Where the cards and lines of a relation graph go. The server placed the titles: `rank` is the column, `lane` the
 * row, 0 the main chain. A lane is as high as its highest card, so no text size makes one cover another.
 *
 * @param heights how high each of the graph's nodes is, in their order.
 */
public class GraphPlan(private val graph: RelationGraph, heights: List<Float>, private val sizes: GraphSizes) {
    private val tops: List<Float>
    private val byKey = graph.nodes.associateBy { it.key }

    public val width: Float
    public val height: Float

    init {
        val lanes = graph.nodes.zip(heights).groupBy({ (node) -> node.lane }, { (_, height) -> height })
        val last = lanes.keys.maxOrNull() ?: 0
        // Each lane's top, and then where the next one would begin.
        val edges = (0..last).runningFold(0f) { top, lane ->
            top + (lanes[lane]?.max()?.plus(sizes.laneGap) ?: 0f)
        }
        tops = edges
        height = (edges.last() - sizes.laneGap).coerceAtLeast(0f)
        width = (graph.nodes.maxOfOrNull { it.rank } ?: 0) * (sizes.card + sizes.columnGap) + sizes.card
    }

    public fun at(node: RelationNode): GraphPoint =
        GraphPoint(node.rank * (sizes.card + sizes.columnGap), tops[node.lane])

    public val lines: List<GraphLine>
        get() = graph.edges.mapNotNull { edge ->
            val from = byKey[edge.from]
            val to = byKey[edge.to]
            if (from == null || to == null || from == to) null else line(from, to, edge.relation)
        }

    private fun line(from: RelationNode, to: RelationNode, relation: Relation): GraphLine {
        val (first, second) = listOf(from, to).sortedWith(compareBy({ it.rank }, { it.lane }))
        val start = at(first)
        val end = at(second)
        if (first.rank == second.rank) {
            val middle = start.x + sizes.card / 2
            val top = GraphPoint(middle, start.y)
            return GraphLine(top, top, end.copy(x = middle), GraphPoint(middle, end.y - sizes.laneGap / 2), relation)
        }
        val leaves = GraphPoint(start.x + sizes.card, start.y + sizes.anchor)
        val meets = GraphPoint(end.x, end.y + sizes.anchor)
        val label = GraphPoint(end.x - sizes.columnGap / 2, (leaves.y + meets.y) / 2)
        return GraphLine(leaves, leaves.copy(x = end.x - sizes.columnGap), meets, label, relation)
    }
}

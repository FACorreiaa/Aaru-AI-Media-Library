package app.aaru.rules

import app.aaru.api.generated.models.World

/** Between two neighbours of a lane. [walked]: the user finished both, so it is part of their path. */
public data class WorldRail(val from: GraphPoint, val to: GraphPoint, val walked: Boolean)

/** From a title down to the lane that a story crossed into. */
public data class WorldRung(val from: GraphPoint, val to: GraphPoint)

/**
 * What the map's tiles measure, all in one unit.
 *
 * @property gap between two tiles of a lane, and [laneGap] between two lanes.
 * @property middle how far down a tile a rail meets it.
 * @property inset how much narrower a side story's poster is on each side of its tile.
 * @property clear how far above a lane's label a rung stops, so it never runs through it.
 */
public data class WorldSizes(
    val tile: Float,
    val gap: Float,
    val laneGap: Float,
    val middle: Float,
    val inset: Float,
    val clear: Float
)

/**
 * Where a World's tiles and lines go: a row for each lane, and in it a column for each title, in the server's order.
 * A row is as high as its highest tile, so larger text covers nothing.
 *
 * @param rows the heights of each lane's row.
 */
public class WorldPlan(private val world: World, rows: List<TreeRowHeight>, private val sizes: WorldSizes) {
    /** Where each row begins, and after them where another would. */
    private val tops = rows.runningFold(0f) { top, row -> top + row.label + row.tiles + sizes.laneGap }
    private val tiles = tops.zip(rows) { top, row -> top + row.label }
    private val column = sizes.tile + sizes.gap

    public val width: Float = (world.lanes.maxOfOrNull { it.titles.size } ?: 0) * column - sizes.gap
    public val height: Float = tops.last() - sizes.laneGap

    public fun label(lane: Int): GraphPoint = GraphPoint(0f, tops[lane])

    public fun tile(lane: Int, place: Int): GraphPoint = GraphPoint(place * column, tiles[lane])

    public val rails: List<WorldRail>
        get() = world.lanes.flatMapIndexed { lane, (_, titles) ->
            val y = tiles[lane] + sizes.middle
            titles.zipWithNext().mapIndexed { place, (before, after) ->
                WorldRail(
                    GraphPoint(place * column + sizes.tile - inset(before.side), y),
                    GraphPoint((place + 1) * column + inset(after.side), y),
                    walked = before.isFinished && after.isFinished
                )
            }
        }

    /** One for each link between two lanes, always from the upper one down. A link inside a lane is its rail. */
    public val rungs: List<WorldRung>
        get() {
            val places = world.lanes
                .flatMapIndexed { lane, (_, titles) ->
                    titles.mapIndexed { place, title -> title.key to (lane to place) }
                }
                .toMap()
            return world.links.mapNotNull { link ->
                val ends = listOfNotNull(places[link.from], places[link.to]).sortedBy { (lane) -> lane }
                if (ends.size == 2 && ends[0].first != ends[1].first) rung(ends[0], ends[1]) else null
            }
        }

    private fun rung(upper: Pair<Int, Int>, lower: Pair<Int, Int>) = WorldRung(
        GraphPoint(upper.second * column + sizes.tile / 2, tops[upper.first + 1] - sizes.laneGap),
        GraphPoint(lower.second * column + sizes.tile / 2, tops[lower.first] - sizes.clear)
    )

    private fun inset(side: Boolean) = if (side) sizes.inset else 0f
}

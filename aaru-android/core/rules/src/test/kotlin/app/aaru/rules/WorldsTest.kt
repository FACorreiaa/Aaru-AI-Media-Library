package app.aaru.rules

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationEdge
import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldLane
import app.aaru.api.generated.models.WorldLaneKind
import app.aaru.api.generated.models.WorldState
import app.aaru.api.generated.models.WorldSummary
import app.aaru.api.generated.models.WorldTitle
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as the iPhone app's `WorldMapTests`; its words are in `WorldScreenTest`. */
class WorldsTest {
    private fun title(key: String, type: MediaType, status: LibraryStatus? = null, side: Boolean = false) = WorldTitle(
        key,
        MediaRef(type, title = key),
        side,
        next = false,
        libraryItemId = status?.let { UUID(0, 1) },
        status = status
    )

    private val dune = World(
        state = WorldState.ready,
        total = 5,
        finished = 3,
        kinds = listOf(WorldLaneKind.book, WorldLaneKind.film, WorldLaneKind.show),
        lanes = listOf(
            WorldLane(
                WorldLaneKind.book,
                listOf(
                    title("b1", MediaType.book, LibraryStatus.finished),
                    title("b2", MediaType.book, LibraryStatus.finished)
                )
            ),
            WorldLane(
                WorldLaneKind.film,
                listOf(
                    title("f1", MediaType.movie, LibraryStatus.finished),
                    title("f2", MediaType.movie, LibraryStatus.inProgress)
                )
            ),
            WorldLane(WorldLaneKind.show, listOf(title("s1", MediaType.show, side = true)))
        ),
        links = listOf(
            RelationEdge("b1", "b2", Relation.sequel),
            RelationEdge("b1", "f1", Relation.adaptation),
            RelationEdge("f1", "f2", Relation.sequel),
            RelationEdge("s1", "f2", Relation.spinOff)
        ),
        truncated = false,
        partial = false
    )

    private val rows = listOf(TreeRowHeight(10f, 100f), TreeRowHeight(10f, 140f), TreeRowHeight(10f, 90f))
    private val sizes = WorldSizes(tile = 50f, gap = 20f, laneGap = 30f, middle = 40f, inset = 5f, clear = 4f)
    private val plan = WorldPlan(dune, rows, sizes)

    @Test
    fun `a World is ready only once built with two titles`() {
        assertTrue(dune.isReady)
        assertFalse(dune.copy(state = WorldState.building).isReady)
        assertFalse(dune.copy(state = WorldState.unknown).isReady)
        assertFalse(dune.copy(total = 1).isReady)
        assertFalse(dune.copy(lanes = emptyList()).isReady)
    }

    @Test
    fun `it counts what is finished in each lane, and what is missing`() {
        assertEquals(listOf(2, 1, 0), dune.lanes.map { it.finished })
        assertEquals(1, dune.missing)
        assertEquals(0.25f, worldShare(1, 4))
        assertEquals(0f, worldShare(0, 0))
        assertEquals(1f, worldShare(9, 4))
    }

    @Test
    fun `tiles sit in a row for each lane, as far down as the lanes above are high`() {
        assertEquals(GraphPoint(0f, 10f), plan.tile(0, 0))
        assertEquals(GraphPoint(70f, 10f), plan.tile(0, 1))
        assertEquals(GraphPoint(0f, 140f), plan.label(1))
        assertEquals(GraphPoint(0f, 150f), plan.tile(1, 0))
        assertEquals(GraphPoint(0f, 330f), plan.tile(2, 0))
        assertEquals(120f, plan.width)
        assertEquals(420f, plan.height)
    }

    @Test
    fun `a rail joins neighbours, lit between two finished titles`() {
        assertEquals(
            listOf(
                WorldRail(GraphPoint(50f, 50f), GraphPoint(70f, 50f), walked = true),
                WorldRail(GraphPoint(50f, 190f), GraphPoint(70f, 190f), walked = false)
            ),
            plan.rails
        )
        val side = dune.copy(
            lanes = dune.lanes.map { lane ->
                lane.copy(titles = lane.titles.map { it.copy(side = true) })
            }
        )
        val (from, to) = WorldPlan(side, rows, sizes).rails.first()
        assertEquals("it reaches a side story's smaller poster", 45f to 75f, from.x to to.x)
    }

    @Test
    fun `a rung joins two lanes from the upper one down, whichever way the link points`() {
        assertEquals(
            listOf(
                // Out from under the first row, to just above the second one's label.
                WorldRung(GraphPoint(25f, 110f), GraphPoint(25f, 136f)),
                WorldRung(GraphPoint(95f, 290f), GraphPoint(25f, 316f))
            ),
            plan.rungs
        )
        val astray = dune.copy(links = listOf(RelationEdge("b1", "gone", Relation.sequel)))
        assertTrue(WorldPlan(astray, rows, sizes).rungs.isEmpty())
    }

    @Test
    fun `a lane this app does not know is left out with its links, and the count stays`() {
        val game = WorldLane(WorldLaneKind.unknown, listOf(title("g", MediaType.unknown)))
        val odd = WorldLane(WorldLaneKind.manga, listOf(title("m", MediaType.unknown)))
        val known = dune.copy(
            total = 7,
            lanes = dune.lanes + game + odd,
            links = dune.links + RelationEdge("b1", "g", Relation.adaptation)
        ).known()
        assertEquals(dune.copy(total = 7), known)
        val summary = WorldSummary(
            UUID(0, 1),
            "Dune",
            7,
            3,
            listOf(WorldLaneKind.book, WorldLaneKind.unknown),
            titleId = UUID(0, 2)
        )
        assertEquals(listOf(WorldLaneKind.book), summary.known().kinds)
    }

    @Test
    fun `a title opens its catalog page as a search would find it, and anime is its lane's`() {
        val show = title("s1", MediaType.show).copy(releaseDate = "2024-11-17")
        assertEquals("2024", show.year)
        assertEquals(MediaKind.Show, show.hit(WorldLaneKind.show).kind)
        assertEquals(MediaKind.Anime, show.hit(WorldLaneKind.anime).kind)
        assertEquals("2024-11-17", show.hit(WorldLaneKind.show).releaseDate)
        assertNull(title("b1", MediaType.book).year)
        val kinds = listOf(
            MediaKind.Book,
            MediaKind.Manga,
            MediaKind.Film,
            MediaKind.Show,
            MediaKind.Anime,
            MediaKind.Music,
            null
        )
        assertEquals(kinds, WorldLaneKind.entries.map { it.kind })
    }
}

package app.aaru.rules

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.Relation
import app.aaru.api.generated.models.RelationEdge
import app.aaru.api.generated.models.RelationGraph
import app.aaru.api.generated.models.RelationNode
import app.aaru.api.generated.models.RelationOrder
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelationsTest {
    private fun node(key: String, rank: Int = 0, lane: Int = 0, centre: Boolean = false) = RelationNode(
        key,
        MediaRef(MediaType.movie, ids = ExternalIds(tmdb = key), title = key),
        rank,
        lane,
        mainChain = lane == 0,
        centre = centre
    )

    private fun graph(nodes: List<RelationNode>, vararg edges: Triple<String, String, Relation>) = RelationGraph(
        nodes,
        edges.map { (from, to, relation) -> RelationEdge(from, to, relation) },
        RelationOrder.release,
        storyOrderAvailable = false,
        partial = false
    )

    private val trilogy = graph(
        listOf(
            node("one"),
            node("book", lane = 1),
            node("two", rank = 1, centre = true),
            node("three", rank = 2),
            node("far", rank = 2, lane = 1)
        ),
        Triple("one", "two", Relation.sequel),
        Triple("two", "three", Relation.sequel),
        Triple("book", "two", Relation.adaptation),
        Triple("three", "far", Relation.adaptation)
    )

    private fun RelationGraph.groups() = related().map { (group, nodes) -> group to nodes.map { it.key } }

    @Test
    fun `each edge is read from the title on screen, and a title two steps away is left out`() = assertEquals(
        listOf(
            RelatedGroup.Before to listOf("one"),
            RelatedGroup.After to listOf("three"),
            RelatedGroup.BasedOn to listOf("book")
        ),
        trilogy.groups()
    )

    @Test
    fun `every relation has its group from either end, also one this app does not know`() {
        fun groups(relation: Relation) = listOf("me" to "it", "it" to "me").map { (from, to) ->
            graph(listOf(node("me", centre = true), node("it")), Triple(from, to, relation)).related().single().group
        }
        val expected = mapOf(
            Relation.sequel to listOf(RelatedGroup.After, RelatedGroup.Before),
            Relation.prequel to listOf(RelatedGroup.Before, RelatedGroup.After),
            Relation.adaptation to listOf(RelatedGroup.Adaptations, RelatedGroup.BasedOn),
            Relation.source to listOf(RelatedGroup.BasedOn, RelatedGroup.Adaptations),
            Relation.sideStory to listOf(RelatedGroup.SideStories, RelatedGroup.MainStory),
            Relation.parent to listOf(RelatedGroup.MainStory, RelatedGroup.SideStories),
            Relation.spinOff to listOf(RelatedGroup.SpinOffs, RelatedGroup.SpinOffs),
            Relation.alternative to listOf(RelatedGroup.Alternatives, RelatedGroup.Alternatives),
            Relation.summary to listOf(RelatedGroup.Summaries, RelatedGroup.Summaries),
            Relation.other to listOf(RelatedGroup.Other, RelatedGroup.Other),
            Relation.unknown to listOf(RelatedGroup.Other, RelatedGroup.Other)
        )
        assertEquals(expected, Relation.entries.associateWith(::groups))
    }

    @Test
    fun `a title joined twice stands once, and a group keeps the server's order`() = assertEquals(
        listOf(RelatedGroup.SideStories to listOf("a", "b")),
        graph(
            listOf(node("me", centre = true), node("a", lane = 1), node("b", lane = 2)),
            Triple("me", "b", Relation.sideStory),
            Triple("me", "a", Relation.sideStory),
            Triple("me", "a", Relation.other)
        ).groups()
    )

    @Test
    fun `an edge to nowhere, and a graph without its centre, relate nothing`() {
        val alone = node("me", centre = true)
        assertTrue(graph(listOf(alone), Triple("me", "gone", Relation.sequel)).related().isEmpty())
        assertTrue(trilogy.copy(nodes = trilogy.nodes.map { it.copy(centre = false) }).related().isEmpty())
    }

    @Test
    fun `a title of a kind this app does not know is left out, and so are its edges`() {
        val podcast = node("one").let { it.copy(ref = it.ref.copy(type = MediaType.unknown)) }
        val known = trilogy.copy(nodes = trilogy.nodes.map { if (it.key == "one") podcast else it }).known()
        assertEquals(listOf("book", "two", "three", "far"), known.nodes.map { it.key })
        assertEquals(listOf("two", "book", "three"), known.edges.map { it.from })
        assertEquals(trilogy, trilogy.known())
    }

    @Test
    fun `a chain is more than one title, and only its steps go unnamed`() {
        assertTrue(trilogy.hasChain)
        assertFalse(graph(listOf(node("me"), node("side", lane = 1))).hasChain)
        assertEquals(setOf(Relation.prequel, Relation.sequel), Relation.entries.filterTo(mutableSetOf()) { it.isStep })
    }

    @Test
    fun `a title carries its year and its page`() {
        val item = UUID(0, 1)
        val ova = node("x").copy(releaseDate = "2013-12-09", isAnime = true, posterUrl = "p", libraryItemId = item)
        assertEquals("2013", ova.year)
        assertEquals("2014", node("x").let { it.copy(ref = it.ref.copy(year = 2014)) }.year)
        assertNull(node("x").year)
        assertEquals(MediaKind.Anime, ova.kind)
        with(ova.hit) {
            assertEquals(listOf("x", "x", "p", "2013-12-09"), listOf(title, ids.tmdb, posterUrl, releaseDate))
            assertEquals(MediaKind.Anime, kind)
            assertEquals("$item", libraryItemId)
        }
        val bare = RelationNode("y", MediaRef(MediaType.book), 0, 0, mainChain = false, centre = false)
        assertEquals("" to ExternalIds(), bare.hit.run { title to ids })
    }

    private val sizes = GraphSizes(card = 100f, columnGap = 40f, laneGap = 20f, anchor = 75f)

    @Test
    fun `a lane is as high as its highest card`() {
        val plan = GraphPlan(trilogy, listOf(200f, 180f, 260f, 210f, 190f), sizes)
        assertEquals(380f to 470f, plan.width to plan.height)
        assertEquals(GraphPoint(140f, 0f), plan.at(trilogy.nodes[2]))
        assertEquals(GraphPoint(280f, 280f), plan.at(trilogy.nodes[4]))
    }

    @Test
    fun `a line leaves the earlier title, and bends only in the gap before the later one`() {
        val plan = GraphPlan(trilogy, List(5) { 200f }, sizes)
        val (first, _, book) = plan.lines
        val down = plan.lines.last()
        assertEquals(
            GraphLine(
                GraphPoint(100f, 75f),
                GraphPoint(100f, 75f),
                GraphPoint(140f, 75f),
                GraphPoint(120f, 75f),
                Relation.sequel
            ),
            first
        )
        assertEquals(GraphPoint(100f, 295f) to GraphPoint(140f, 75f), book.start to book.end)
        assertEquals(GraphPoint(120f, 185f), book.label)
        // In one column: from behind the upper card down to the lower one, named right above it.
        assertEquals(GraphPoint(330f, 0f) to GraphPoint(330f, 220f), down.start to down.end)
        assertEquals(GraphPoint(330f, 210f), down.label)
    }

    @Test
    fun `a line over a column runs level past it, whichever end the edge was written from`() {
        val nodes = trilogy.nodes
        val long = GraphPlan(graph(nodes, Triple("three", "one", Relation.other)), List(5) { 200f }, sizes)
        val line = long.lines.single()
        assertEquals(listOf(100f, 240f, 280f, 260f), listOf(line.start, line.bend, line.end, line.label).map { it.x })
    }

    @Test
    fun `an empty lane takes no room, and lines to nowhere are not drawn`() {
        val me = node("me", centre = true)
        val sparse = graph(
            listOf(me, node("it", lane = 2)),
            Triple("me", "gone", Relation.sequel),
            Triple("gone", "me", Relation.sequel),
            Triple("me", "me", Relation.other)
        )
        val plan = GraphPlan(sparse, listOf(200f, 100f), sizes)
        assertEquals(320f, plan.height)
        assertTrue(plan.lines.isEmpty())
        assertEquals(0f, GraphPlan(graph(emptyList()), emptyList(), sizes).height)
    }
}

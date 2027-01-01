package app.aaru.rules

import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaRef
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleTree
import app.aaru.api.generated.models.TreeBranch
import app.aaru.api.generated.models.TreeBranchKind
import app.aaru.api.generated.models.TreeBranchKind.adaptation
import app.aaru.api.generated.models.TreeBranchKind.director
import app.aaru.api.generated.models.TreeBranchKind.leadActor
import app.aaru.api.generated.models.TreeBranchKind.secondActor
import app.aaru.api.generated.models.TreeBranchKind.series
import app.aaru.api.generated.models.TreeBranchKind.studio
import app.aaru.api.generated.models.TreeNode
import app.aaru.api.generated.models.TreePick
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as the iPhone app's `TitleTreeTests`. */
class TitleTreesTest {
    private fun node(key: String, pick: TreePick = TreePick.next) = TreeNode(key, MediaRef(MediaType.movie), pick)

    private fun tree(vararg sizes: Pair<TreeBranchKind, Int>, finished: Set<String> = emptySet()) = TitleTree(
        root = node("root", TreePick.root),
        branches = sizes.map { (kind, count) ->
            TreeBranch(
                kind,
                List(count) { place ->
                    val key = "$kind-$place"
                    node(key).copy(status = LibraryStatus.finished.takeIf { key in finished })
                }
            )
        },
        partial = false
    )

    @Test
    fun `a film with its cast offers each person, and everybody only where there is room`() {
        val film = tree(director to 3, leadActor to 2, secondActor to 1, series to 2)
        assertEquals(listOf(null, director, leadActor, secondActor), film.people(phone = false))
        assertEquals(listOf(director, leadActor, secondActor), film.people(phone = true))
    }

    @Test
    fun `one person or none is no choice`() {
        assertTrue(tree(director to 3, series to 2).people(phone = false).isEmpty())
        assertTrue(tree(series to 2, adaptation to 1).people(phone = true).isEmpty())
    }

    @Test
    fun `a choice holds while it is offered`() {
        val film = tree(director to 3, leadActor to 2)
        assertEquals(leadActor, film.person(leadActor, phone = true))
        assertEquals(director, film.person(null, phone = true))
        assertNull(film.person(null, phone = false))
        assertNull("from another title's tree", film.person(studio, phone = false))
        assertNull(tree(series to 1).person(null, phone = true))
    }

    @Test
    fun `a choice leaves the series and the adaptations`() {
        val film = tree(director to 3, leadActor to 2, secondActor to 1, series to 2, adaptation to 1)
        assertEquals(listOf(leadActor, series, adaptation), film.showing(leadActor).branches.map { it.kind })
        assertEquals(film, film.showing(null))
    }

    @Test
    fun `a branch with nothing to show is left out`() {
        val strange = node("x").copy(ref = MediaRef(MediaType.unknown))
        val film = tree(director to 0, TreeBranchKind.unknown to 2, series to 2)
        assertEquals(listOf(series), film.known().branches.map { it.kind })
        assertTrue(film.copy(branches = listOf(TreeBranch(series, listOf(strange)))).known().branches.isEmpty())
        assertTrue("no title to start from", film.copy(root = strange).known().branches.isEmpty())
    }

    private val sizes = TreeSizes(tile = 70f, gap = 20f, trunk = 40f, rowGap = 10f, middle = 50f)
    private val rows = listOf(TreeRowHeight(20f, 150f), TreeRowHeight(20f, 200f))

    @Test
    fun `the title stands beside the first row, and the next one under the highest tile of it`() {
        val plan = TreePlan(tree(director to 3, series to 2), rows, sizes)
        assertEquals(GraphPoint(0f, 20f), plan.root)
        assertEquals(GraphPoint(110f, 20f), plan.tile(0, 0))
        assertEquals(GraphPoint(110f, 180f), plan.label(1))
        assertEquals(GraphPoint(200f, 200f), plan.tile(1, 1))
        // To the edge of the longest row, and no gap after the last.
        assertEquals(360f to 400f, plan.width to plan.height)
    }

    @Test
    fun `every tile is joined to the one before it, and a later row by the trunk`() {
        val lines = TreePlan(tree(director to 3, series to 2), rows, sizes).lines
        assertEquals(listOf(2, 2, 2, 3, 2), lines.map { it.points.size })
        assertEquals(listOf(GraphPoint(70f, 70f), GraphPoint(110f, 70f)), lines[0].points)
        assertEquals(listOf(GraphPoint(180f, 70f), GraphPoint(200f, 70f)), lines[1].points)
        assertEquals(listOf(GraphPoint(90f, 70f), GraphPoint(90f, 250f), GraphPoint(110f, 250f)), lines[3].points)
    }

    @Test
    fun `a line to a finished title is lit`() {
        val lines = TreePlan(tree(director to 2, finished = setOf("director-1")), rows.take(1), sizes).lines
        assertEquals(listOf(false, true), lines.map { it.lit })
    }

    @Test
    fun `a title carries its year and its page`() {
        val dune = TreeNode(
            "dune",
            MediaRef(MediaType.movie, ids = ExternalIds(tmdb = "1"), title = "Dune", year = 2020),
            TreePick.bestKnown,
            releaseDate = "2021-10-22",
            libraryItemId = UUID(0, 1)
        )
        assertEquals("2021", dune.year)
        assertEquals("2020", dune.copy(releaseDate = null).year)
        assertEquals(MediaKind.Film, dune.kind)
        assertFalse(dune.isRoot || dune.isLit)
        with(dune.hit) {
            assertEquals(listOf("Dune", "1", "${UUID(0, 1)}"), listOf(title, ids.tmdb, libraryItemId))
        }
        assertEquals("" to ExternalIds(), node("bare").hit.run { title to ids })
    }
}

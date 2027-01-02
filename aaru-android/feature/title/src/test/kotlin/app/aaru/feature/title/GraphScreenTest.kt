package app.aaru.feature.title

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import app.aaru.api.generated.models.RelationOrder
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.design.AskedFrom
import app.aaru.design.LocalAskAaru
import app.aaru.rules.MediaKind
import app.aaru.rules.related
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class GraphScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val list = Asked(GraphOf.List(duneTitle))
    private var shown by mutableStateOf(drawn)
    private var planning by mutableStateOf(false)
    private val on = GraphCallbacks(
        onRetry = { did += "again" },
        onOpen = { did += "open ${it.key}" },
        onOrder = { did += "$it" },
        onCentre = { did += "centre ${it.key}" },
        onPlan = { did += "plan" }
    )

    private fun open(state: GraphState) {
        shown = state
        compose.setContent { AaruTheme { Surface { GraphScreen(shown, planning, SnackbarHostState(), on) } } }
        compose.waitForIdle()
    }

    private fun card(title: String) = compose.onNode(hasText(title) and hasText("Film", substring = true))

    /** A title's card. The bar has the centre's name too. */
    private fun tile(title: String) = compose.onNode(hasText(title) and hasClickAction())

    @Test
    fun `a title opens, and the graph can be centred on any other`() {
        open(drawn)
        compose.onNode(hasText("Dune: Part One") and hasStateDescription("The centre of the graph")).assertIsDisplayed()
        compose.onNodeWithContentDescription("Centre the graph on Dune: Part One").assertDoesNotExist()
        card("Dune: Part Two").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Centre the graph on Dune: Prophecy").performScrollTo().performClick()
        assertEquals(listOf("open Dune: Part Two", "centre Dune: Prophecy"), did)
    }

    @Test
    fun `the story's order is offered only where there is one, and the chain waits while it is planned`() {
        open(drawn)
        compose.onNodeWithText("Story order").performClick()
        compose.onNodeWithText("Add the chain").performClick()
        assertEquals(listOf("story", "plan"), did)
        planning = true
        compose.onNodeWithText("Add the chain").assertIsNotEnabled()
        shown = drawn.copy(graph = duneGraph.copy(storyOrderAvailable = false, partial = true))
        compose.onNodeWithText("Story order").assertDoesNotExist()
        compose.onNodeWithText("Some related titles are still being found.").assertIsDisplayed()
        compose.onNodeWithText("Relations from AniList, TMDB and Wikidata.").assertIsDisplayed()
    }

    @Test
    fun `it opens on its centre, and a read that changes nothing else leaves the user where they are`() {
        val far = List(12) { node("Part $it", it) }
        val long = duneGraph.copy(nodes = far.map { it.copy(centre = it.key == "Part 9") }, edges = emptyList())
        open(drawn.copy(graph = long))
        tile("Part 9").assertIsDisplayed()
        tile("Part 0").assertIsNotDisplayed()
        tile("Part 0").performScrollTo()
        shown = drawn.copy(graph = long.copy(startHere = "Part 1"))
        tile("Part 0").assertIsDisplayed()
        shown = drawn.copy(graph = long.copy(nodes = far.map { it.copy(centre = it.key == "Part 11") }))
        tile("Part 11").assertIsDisplayed()
    }

    @Test
    fun `another graph is placed anew, also one with more rows`() {
        open(drawn.copy(asked = list, graph = duneGraph.copy(nodes = duneGraph.nodes.take(1), edges = emptyList())))
        val rows = List(9) { node("Row $it", 0, lane = it).copy(centre = it == 8) }
        shown = drawn.copy(graph = duneGraph.copy(nodes = rows, edges = emptyList()))
        tile("Row 8").assertIsDisplayed()
        tile("Row 0").assertIsNotDisplayed()
    }

    @Test
    fun `two fingers make it smaller, and larger again`() {
        open(drawn)
        // Smaller first: what a card has past the edge of the screen does not count as its width.
        fun width() = tile("Dune: Prophecy").fetchSemanticsNode().boundsInRoot.width
        fun pinch(from: Float, to: Float) {
            tile("Dune: Prophecy").performTouchInput {
                pinch(Offset(0f, 50f), Offset(0f, 50f), Offset(from, 50f), Offset(to, 50f))
            }
            compose.waitForIdle()
        }
        val whole = width()
        pinch(from = 100f, to = 50f)
        assertEquals(whole / 2, width(), whole / 20)
        pinch(from = 50f, to = 100f)
        assertEquals(whole, width(), whole / 20)
    }

    @Test
    fun `a list has its order and nothing to add, and one that is alone still shows`() {
        val state = drawn.copy(asked = list, graph = duneGraph.copy(storyOrderAvailable = false))
        open(state)
        compose.onNodeWithText("In order").assertIsDisplayed()
        listOf("Add the chain", "Centre", "Relations from AniList, TMDB and Wikidata.")
            .forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        val alone = duneGraph.copy(nodes = duneGraph.nodes.take(1), edges = emptyList())
        shown = state.copy(graph = alone)
        compose.onNodeWithText("Dune: Part One").assertIsDisplayed()
        shown = drawn.copy(graph = alone)
        compose.onNodeWithText("Nothing related yet").assertIsDisplayed()
    }

    @Test
    fun `a graph that did not load says so, and one from before stays`() {
        open(GraphState(drawn.asked, loading = false, problem = CallResult.Offline))
        compose.onNodeWithText("The graph didn't load").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("again"), did)
        shown = drawn.copy(problem = CallResult.Offline)
        compose.onNodeWithText("Offline. Showing the last load.").assertIsDisplayed()
        compose.onNode(hasText("Dune: Part One") and hasStateDescription("The centre of the graph")).assertIsDisplayed()
    }

    private val related = Related.Titles(duneGraph.related(), duneGraph.startHere, "Dune: Part One", duneTitle)
    private val onRelated = RelatedCallbacks(
        onOpen = { did += "open ${it.key}" },
        onGraph = { did += "graph" },
        onRetry = { did += "again" }
    )

    @Test
    fun `a page groups its related titles, with where the user is with each and where to start`() {
        val on = TitleCallbacks(ways = WaysOn(related = onRelated))
        val room = room(arrival).copy(related = related)
        var ask: ((AskedFrom) -> Unit)? by mutableStateOf(null)
        compose.setContent {
            CompositionLocalProvider(LocalAskAaru provides ask) {
                AaruTheme { TitleScreen(room, SnackbarHostState(), on) }
            }
        }
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Based on"))
        listOf("After", "Based on", "Spin-offs").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Dune: Part Three").assertDoesNotExist()
        compose.onNode(
            hasText("Start here") and hasText("Dune: Part Two") and hasText("2024 · Film") and hasText("Plan to watch")
        ).performClick()
        compose.onNodeWithText("Graph").performClick()
        assertEquals(listOf("open Dune: Part Two", "graph"), did)
        compose.onNodeWithText("Ask Aaru for more").assertDoesNotExist()
        val asks = mutableListOf<AskedFrom>()
        ask = { asks += it }
        compose.onNodeWithText("Ask Aaru for more").performClick()
        val asked = asks.single()
        assertEquals(AskedFrom("title", duneTitle), asked.copy(question = null))
        assertTrue(asked.question.orEmpty().startsWith("What else is set in the same world as “Dune: Part One”?"))
    }

    @Test
    fun `a title not in the library has them too, and says when they did not load`() {
        var page by mutableStateOf(CatalogPage(severanceHit, MediaKind.Show, severanceTitle))
        compose.setContent {
            AaruTheme { CatalogScreen(page, SnackbarHostState(), CatalogCallbacks(related = onRelated)) }
        }
        compose.onNodeWithText("Related").assertDoesNotExist()
        page = page.copy(related = related)
        compose.onNodeWithText("Spin-offs").performScrollTo().assertIsDisplayed()
        page = page.copy(related = Related.Failed(loading = false))
        compose.onNodeWithText("Related titles didn't load.").assertExists()
        compose.onNodeWithText("Graph").assertDoesNotExist()
        compose.onNodeWithText("Try again").performScrollTo().performClick()
        assertEquals(listOf("again"), did)
    }
}

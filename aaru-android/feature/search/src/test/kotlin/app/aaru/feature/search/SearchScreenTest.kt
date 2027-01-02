package app.aaru.feature.search

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.design.AskedFrom
import app.aaru.design.LocalAskAaru
import app.aaru.rules.MediaKind
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
class SearchScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val asked = Query("dune")
    private val found = SearchState(asked, hits, answered = asked)

    private val focus = FocusRequester()

    private val asks = mutableListOf<AskedFrom>()
    private var ask: ((AskedFrom) -> Unit)? by mutableStateOf(null)

    private fun show(state: SearchState, on: SearchCallbacks = SearchCallbacks()) = compose.setContent {
        CompositionLocalProvider(LocalAskAaru provides ask) {
            AaruTheme { SearchScreen(state, TextFieldState(state.query.text), focus, SnackbarHostState(), on) }
        }
    }

    private fun capture(name: String, state: SearchState) {
        show(state)
        compose.onRoot().captureRoboImage("src/test/screenshots/search-$name.png")
    }

    @Test
    fun `a tap adds as planned, holding chooses`() {
        val added = mutableListOf<Pair<String, LibraryStatus>>()
        show(found, SearchCallbacks(onAdd = { hit, status -> added += hit.title.title to status }))
        compose.onNodeWithContentDescription("Add Dune: Prophecy: Plan to watch").performClick()
        compose.onNodeWithContentDescription("Add Dune Messiah: Plan to read").performTouchInput { longClick() }
        compose.onNodeWithText("Dropped").assertDoesNotExist()
        compose.onNodeWithText("Read").performClick()
        assertEquals(
            listOf("Dune: Prophecy" to LibraryStatus.wishlist, "Dune Messiah" to LibraryStatus.finished),
            added
        )
        compose.onNodeWithContentDescription("In your library").assertExists()
    }

    @Test
    fun `a result opens, in the library or not, and Add beside it does not open it`() {
        val opened = mutableListOf<Hit>()
        val added = mutableListOf<Hit>()
        show(found, SearchCallbacks(onAdd = { hit, _ -> added += hit }, onOpen = { opened += it }))
        compose.onNodeWithText("Dune").performClick()
        compose.onNodeWithText("Dune: Prophecy").performClick()
        assertEquals(hits.take(2), opened)
        compose.onNodeWithContentDescription("Add Dune: Prophecy: Plan to watch").performClick()
        assertEquals(listOf(hits[1]), added)
        assertEquals(2, opened.size)
    }

    @Test
    fun `better results show at the top, above what was found before`() {
        val old = (1..20).map { Hit(catalogHit("Old $it", MediaType.movie, "$it", 2000), MediaKind.Film, null, false) }
        var state by mutableStateOf(SearchState(asked, old, answered = asked))
        compose.setContent {
            AaruTheme { SearchScreen(state, TextFieldState("dune"), focus, SnackbarHostState(), SearchCallbacks()) }
        }
        compose.onNodeWithText("Old 1").assertIsDisplayed()
        state = state.copy(hits = hits + old)
        compose.onNodeWithText("Dune").assertIsDisplayed()
    }

    @Test
    fun `books are searched on their own`() {
        val kinds = mutableListOf<MediaKind?>()
        show(found, SearchCallbacks(onKind = { kinds += it }))
        compose.onNodeWithText("Search Books for “dune”").performClick()
        assertEquals(listOf<MediaKind?>(MediaKind.Book), kinds)
    }

    @Test
    fun `an old failure goes while it searches again`() {
        show(SearchState(asked, answered = Query("dun"), problem = CallResult.Offline))
        compose.onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test
    fun `holding also offers a list`() {
        val chosen = mutableListOf<Hit>()
        show(found, SearchCallbacks(lists = ListCallbacks(onChoose = { chosen += it })))
        compose.onNodeWithContentDescription("Add Dune Messiah: Plan to read").performTouchInput { longClick() }
        compose.onNodeWithText("Add to a list…").performClick()
        assertEquals(listOf(hits[2]), chosen)
    }

    private val forList = found.copy(hits = listOf(hits[0], hits[1].copy(onList = true), hits[2]), into = Into("Sand"))

    @Test
    fun `for a list, what counts is what is on it`() {
        val added = mutableListOf<Hit>()
        show(forList, SearchCallbacks(lists = ListCallbacks(onAdd = { added += it })))
        compose.onNodeWithContentDescription("In your library").assertDoesNotExist()
        compose.onNodeWithContentDescription("On this list").assertExists()
        compose.onNodeWithContentDescription("Add Dune to Sand").performClick()
        assertEquals(listOf(hits[0]), added)
    }

    private val forRow = found.copy(row = SearchPurpose.Import(UUID(0, 9), 3, "Dune", 2021))

    @Test
    fun `for an import's row a tap says it is this one`() {
        val matched = mutableListOf<Hit>()
        show(forRow, SearchCallbacks(onOpen = { matched += it }))
        compose.onNodeWithText("“Dune (2021)” in your import. Choose the title it means.").assertExists()
        compose.onNodeWithContentDescription("In your library").assertDoesNotExist()
        compose.onNodeWithText("Dune: Prophecy").performClick()
        assertEquals(listOf(hits[1]), matched)
    }

    @Test
    fun `results for an import's row`() = capture("for-a-row", forRow)

    @Test
    fun `results for a list`() = capture("for-a-list", forList)

    @Test
    fun `results, light`() = capture("results-light", found)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `results, dark, text at 200 percent`() = capture("results-dark-large-text", found)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `results on a tablet`() = capture("results-tablet-dark", found)

    @Test
    fun `nothing found`() {
        val query = Query("zzyzx", MediaKind.Book)
        capture("nothing", SearchState(query, answered = query))
    }

    private val askRow get() = compose.onNodeWithText("Ask Aaru: “dune”")

    @Test
    fun `what was typed is offered to Aaru as it is, while there is somebody to ask`() {
        show(found)
        askRow.assertDoesNotExist()
        ask = { asks += it }
        askRow.performClick()
        assertEquals(listOf(AskedFrom("search", question = "dune")), asks)
    }

    @Test
    fun `it is offered once wherever a search ends, and never while a title is picked for something else`() {
        ask = { asks += it }
        var state by mutableStateOf(found)
        compose.setContent {
            CompositionLocalProvider(LocalAskAaru provides ask) {
                AaruTheme { SearchScreen(state, TextFieldState("dune"), focus, SnackbarHostState(), SearchCallbacks()) }
            }
        }
        val books = Query("dune", MediaKind.Book)
        listOf(
            "under what one kind has" to found.copy(query = books, answered = books),
            "nothing in any" to SearchState(asked, answered = asked),
            "nothing in one kind" to SearchState(books, answered = books),
            "a failure" to SearchState(books, answered = books, problem = CallResult.Offline)
        ).forEach { (where, shown) ->
            state = shown
            compose.waitForIdle()
            assertEquals(where, 1, compose.onAllNodesWithText("Ask Aaru: “dune”").fetchSemanticsNodes().size)
        }
        val one = Query("d")
        listOf(forList, forRow, SearchState(asked), SearchState(one, answered = one)).forEach {
            state = it
            compose.waitForIdle()
            compose.onNodeWithText("Ask Aaru", substring = true).assertDoesNotExist()
        }
    }

    @Test
    fun `results, with Aaru to ask`() {
        ask = {}
        capture("ask-light", found)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-night-xhdpi", fontScale = 2f)
    fun `nothing found, with Aaru to ask, small phone, text at 200 percent`() {
        ask = {}
        val query = Query("the order to watch Dune in", MediaKind.Film)
        capture("nothing-ask-small-dark-large-text", SearchState(query, answered = query))
    }

    @Test
    fun `it could not be reached`() =
        capture("offline", SearchState(asked, answered = asked, problem = CallResult.Offline))
}

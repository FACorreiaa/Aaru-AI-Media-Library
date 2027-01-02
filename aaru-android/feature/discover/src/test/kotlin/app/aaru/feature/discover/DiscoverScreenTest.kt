package app.aaru.feature.discover

import android.view.View
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.design.AskedFrom
import app.aaru.design.LocalAskAaru
import app.aaru.rules.MediaKind
import app.aaru.rules.Season
import app.aaru.rules.SeasonOfYear
import app.aaru.shelf.CatalogTaps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class DiscoverScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var section by mutableStateOf(DiscoverSection.Today)
    private var shown by mutableStateOf(state())

    private var ask: ((AskedFrom) -> Unit)? by mutableStateOf(null)

    private val on = DiscoverCallbacks(
        onSection = { section = it },
        onSearch = { did += "search" },
        cards = CatalogTaps(
            { did += "open $it" },
            { did += "show ${it.title}" },
            { card, status -> did += "add ${card.hit.title} $status" },
            { did += "list ${it.title}" }
        ),
        today = TodayCallbacks({ did += "read the rows" }, { did += "kind $it" }) { did += "seasons" },
        onAir = OnAirCallbacks({ did += "read the guide" }) { did += "watch $it" },
        seasons = SeasonCallbacks(
            { did += "$it" },
            { did += "step $it" },
            { did += "more" },
            { did += "read the season" }
        )
    )

    private fun open(from: DiscoverSection = DiscoverSection.Today, state: DiscoverState = state()) {
        section = from
        shown = state
        compose.setContent {
            CompositionLocalProvider(LocalAskAaru provides ask) {
                AaruTheme { DiscoverScreen(section, shown, SnackbarHostState(), on) }
            }
        }
    }

    private fun scrollTo(text: String) =
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text, substring = true))

    @Test
    fun `a card opens the library's page or the catalog's, and is added in place`() {
        open()
        compose.onNodeWithText("Severance").performClick()
        compose.onNodeWithText("Pluribus").performClick()
        compose.onNodeWithContentDescription("Add Pluribus: Plan to watch").performClick()
        assertEquals(listOf("open $inLibrary", "show Pluribus", "add Pluribus wishlist"), did)
    }

    @Test
    fun `the kind menu narrows Today, and offers Sports only where the server has it`() {
        open()
        compose.onNodeWithText("All media").performClick()
        compose.onNodeWithText("Sports").assertDoesNotExist()
        compose.onNodeWithText("Anime").performClick()
        shown = shown.copy(kind = MediaKind.Anime, hasSports = true)
        compose.onNodeWithText("Chainsaw Man").assertIsDisplayed()
        compose.onNodeWithText("Severance").assertDoesNotExist()
        compose.onNodeWithText("Anime").performClick()
        compose.onNodeWithText("Sports").performClick()
        assertEquals(listOf("kind Anime", "kind Sports"), did)
    }

    @Test
    fun `a row with a view of its own leads there, and the providers are named`() {
        open()
        compose.onNodeWithText("All seasons").performClick()
        assertEquals(listOf("seasons"), did)
        scrollTo("Rows from TMDB and AniList")
        compose.onNodeWithText("Rows from TMDB and AniList").assertIsDisplayed()
        scrollTo("On the air")
        compose.onNodeWithText("By channel").performClick()
        compose.onNodeWithText("Apple TV").assertIsDisplayed()
    }

    @Test
    fun `the filter turns the rows into what matches, and leads to search when nothing does`() {
        open()
        compose.onNodeWithText("Filter Explore").performTextInput("chain")
        compose.onNodeWithText("Chainsaw Man").assertIsDisplayed()
        compose.onNodeWithText("Severance").assertDoesNotExist()
        compose.onNodeWithText("On the air").assertDoesNotExist()
        compose.onNodeWithText("chain").performTextInput("x")
        compose.onNodeWithText("Search finds every title.").assertIsDisplayed()
        compose.onAllNodesWithText("Search").onFirst().performClick()
        compose.onNodeWithText("Ask Aaru", substring = true).assertDoesNotExist()
        ask = { did += "ask ${it.question} from ${it.screen}" }
        compose.onNodeWithText("Ask Aaru: “chainx”").performClick()
        assertEquals(listOf("search", "ask chainx from discover"), did)
    }

    @Test
    fun `the keyboard covers nothing that cannot be scrolled to`() {
        lateinit var window: View
        compose.setContent {
            window = LocalView.current
            AaruTheme { DiscoverScreen(section, shown, SnackbarHostState(), on) }
        }
        compose.onNodeWithText("Filter Explore").performTextInput("zzzz")
        val keyboard = window.height * 2 / 3
        compose.runOnIdle {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboard))
                .build()
            ViewCompat.dispatchApplyWindowInsets(window, insets)
        }
        val button = compose.onNodeWithText("Search").performScrollTo().fetchSemanticsNode().boundsInRoot
        assertTrue("$button ends under the keyboard", button.bottom <= window.height - keyboard)
    }

    @Test
    fun `a failure is told from nothing there, and from rows of before`() {
        open(state = state(today = RowsState(null, loading = false, CallResult.Offline)))
        compose.onNodeWithText("Couldn't load Explore").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("read the rows"), did)
        shown = state(today = RowsState(emptyList(), loading = false))
        compose.onNodeWithText("Nothing to discover right now").assertIsDisplayed()
        shown = state(today = RowsState(rows.take(1), loading = false, CallResult.Offline))
        compose.onNodeWithText("Offline. Showing the last load.").assertIsDisplayed()
        compose.onNodeWithText("Severance").assertIsDisplayed()
    }

    @Test
    fun `a channel says how many it has, when each airs where the user is, and where else it streams`() {
        open(DiscoverSection.OnAir)
        compose.onNodeWithText("2 shows").assertIsDisplayed()
        compose.onNodeWithText("S3 E5 · Thu 9:00", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Also on Hulu and Max").assertIsDisplayed()
        compose.onNodeWithText("S1 E9 · Sat, Jan 2").assertIsDisplayed()
        scrollTo("1 show")
        scrollTo("Rows from TMDB, TVmaze, and JustWatch")
    }

    @Test
    fun `holding a show offers where to watch it`() {
        open(DiscoverSection.OnAir)
        compose.onNodeWithText("Severance").performTouchInput { longClick() }
        compose.onNodeWithText("Where to watch").performClick()
        assertEquals(listOf("watch https://www.themoviedb.org/tv/1/watch"), did)
    }

    @Test
    fun `a guide that did not come and one with nothing in it can both be asked for again`() {
        open(DiscoverSection.OnAir, state(onAir = OnAirState(zone, problem = CallResult.Offline)))
        compose.onNodeWithText("Couldn't load On air").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        shown = state(onAir = OnAirState(zone, emptyList()))
        compose.onNodeWithText("Nothing on air right now").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("read the guide", "read the guide"), did)
    }

    @Test
    fun `a season says its months and how many it has, and steps by button and by swipe`() {
        open(DiscoverSection.Seasons)
        compose.onNodeWithText("Fall 2026").assertIsDisplayed()
        compose.onNodeWithText("Oct – Dec · 84 anime").assertIsDisplayed()
        compose.onNodeWithContentDescription("Previous season, Summer 2026").performClick()
        compose.onNodeWithContentDescription("Next season, Winter 2027").performClick()
        compose.onNodeWithText("Fall 2026").performTouchInput { swipe(center, center - Offset(400f, 0f)) }
        compose.onNodeWithText("New shows").performClick()
        scrollTo("Show more")
        compose.onNodeWithText("Show more").performClick()
        assertEquals(listOf("step -1", "step 1", "step 1", "NewShows", "more"), did)
    }

    @Test
    fun `a season that loads, is empty, does not answer or failed says which`() {
        fun show(listing: Listing) {
            shown = state(seasons = seasons(listing))
        }
        open(DiscoverSection.Seasons, state(seasons = seasons(Listing(loading = true))))
        compose.onNodeWithContentDescription("Loading Fall 2026").assertIsDisplayed()
        show(Listing(listOf(page(total = 0))))
        compose.onNodeWithText("Nothing listed for Fall 2026 yet").assertIsDisplayed()
        show(Listing(listOf(page(total = null, unavailable = true))))
        compose.onNodeWithText("This season's list isn't answering").assertIsDisplayed()
        show(Listing(problem = CallResult.Offline))
        compose.onNodeWithText("Fall 2026 could not be loaded").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("read the season"), did)
    }

    @Test
    fun `there is no step past the last season`() {
        val last = SeasonsState(SeasonOfYear(Season.Fall, 2027), today)
        open(DiscoverSection.Seasons, state(seasons = last))
        compose.onNodeWithContentDescription("Next season, Winter 2028").assertIsNotEnabled()
    }
}

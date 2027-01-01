package app.aaru.feature.discover

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.ListenRank
import app.aaru.rules.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp-420dpi")
class ListensScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var shown by mutableStateOf(listened())
    private val on = ListensCallbacks(
        onOpen = { did += "open $it" },
        onRecent = { did += "recent" },
        onMore = { did += "more" },
        onTop = { did += "top" },
        choose = ChooseCallbacks({ did += "$it" }, { did += "$it" })
    )

    private fun open(state: ListensState = listened()) {
        shown = state
        compose.setContent { AaruTheme { ListensPane(shown, listenedLibrary, listenedNow, on) } }
    }

    /** One row, read as a whole. */
    private fun row(vararg says: String) =
        compose.onNode(says.map { hasText(it, substring = true) }.reduce(SemanticsMatcher::and))

    @Test
    fun `what was played stands under its days, with its artist, album and time`() {
        open()
        listOf("Today", "Yesterday", "Mon, Oct 19", "Oct 19, 2025").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        row("Nude", "Radiohead · In Rainbows", "2:05").assertIsDisplayed()
        row("Reckoner (live)", "Radiohead · youtube.com", "10:10").assertIsDisplayed()
    }

    @Test
    fun `a row opens its album only when that is in the library`() {
        open()
        row("Royals").assertHasNoClickAction()
        row("Nude").assertHasClickAction().performClick()
        assertEquals(listOf("open ${inRainbows.id}"), did)
    }

    @Test
    fun `older listens are asked for at the end, and one that did not come says so`() {
        open()
        compose.onNodeWithText("Show more").performClick()
        assertEquals(listOf("more"), did)
        shown = shown.copy(recent = shown.recent.copy(loadingMore = true))
        compose.onNodeWithText("Loading…").assertIsNotEnabled()
        shown = shown.copy(recent = shown.recent.copy(loadingMore = false, noMore = true))
        compose.onNodeWithText("Older listens could not be loaded.").assertIsDisplayed()
        shown = shown.copy(recent = shown.recent.copy(next = null))
        compose.onNodeWithText("Show more").assertDoesNotExist()
    }

    @Test
    fun `nothing played, still loading, not loaded and not updated each say so`() {
        open(ListensState())
        compose.onNodeWithContentDescription("Loading your listens").assertIsDisplayed()
        shown = listened(emptyList())
        compose.onNodeWithText("No listens yet").assertIsDisplayed()
        shown = ListensState(RecentState(loading = false, problem = CallResult.Offline))
        compose.onNodeWithText("Your listens did not load").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("recent"), did)
        shown = listened().run { copy(recent = recent.copy(problem = CallResult.Refused(null))) }
        row("Nude").assertIsDisplayed()
        compose.onNodeWithText("Your listens did not load").assertDoesNotExist()
    }

    /** On a screen the log does not fit on: a list that fits is always at its start. */
    @Test
    @Config(qualifiers = "w411dp-h400dp-420dpi")
    fun `what comes to stand above the first row is in view, and not hidden over it`() {
        open()
        shown = listened().run { copy(recent = recent.copy(problem = CallResult.Offline)) }
        compose.onNodeWithText("Offline. Showing the last load.").assertIsDisplayed()
        shown = listened(listOf(listen("L9", "Idioteque", "2026-12-31T09:00:00Z", album = "Kid A", ref = null)) + log)
        compose.onNodeWithText("Thu, Dec 31").assertIsDisplayed()
        row("Idioteque").assertIsDisplayed()
    }

    @Test
    fun `the top list ranks artists, tracks or albums over a chosen time`() {
        open()
        compose.onNodeWithText("Top").performClick()
        compose.onNodeWithText("Nude").assertDoesNotExist()
        row("1", "Radiohead", "1,204 plays").assertHasNoClickAction()
        row("3", "Sigur Rós", "1 play").assertIsDisplayed()
        listOf("Tracks", "Albums", "7 days", "This year", "All time").forEach {
            compose.onNodeWithText(it).performClick()
        }
        assertEquals(listOf("Tracks", "Albums", "Week", "Year", "All"), did)
        did.clear()
        shown = shown.copy(top = TopState(ListenRank.Albums, rows = topAlbums, loading = false))
        row("2", "Pure Heroine", "Lorde").assertHasNoClickAction()
        row("1", "In Rainbows", "Radiohead", "310 plays").performClick()
        assertEquals(listOf("open ${inRainbows.id}"), did)
    }

    @Test
    fun `a top list with nothing in it, and one that did not load, keep what it goes by`() {
        open(listened(rows = emptyList()))
        compose.onNodeWithText("Top").performClick()
        compose.onNodeWithText("Nothing played then.").assertIsDisplayed()
        shown = shown.copy(top = TopState())
        compose.onNodeWithContentDescription("Loading what you played most").assertIsDisplayed()
        shown = shown.copy(top = TopState(loading = false, problem = CallResult.Offline))
        compose.onNodeWithText("The top list did not load").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("30 days").assertIsDisplayed()
        assertEquals(listOf("top"), did)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun `where there is room both stand side by side`() {
        open()
        row("Nude").assertIsDisplayed()
        row("1,204 plays").assertIsDisplayed()
    }

    @Test
    fun `music switches between albums, concerts and listens, and has no concerts where the server has none`() {
        fun views(selected: MusicView, concerts: Boolean = true) = MusicViews(
            selected,
            { did += "$it" },
            if (concerts) ({ Text("On tour") }) else null
        ) { ListensPane(shown, listenedLibrary, listenedNow, on) }
        var music by mutableStateOf(views(MusicView.Albums))
        compose.setContent {
            AaruTheme { KindScreen(page(MediaKind.Music), SnackbarHostState(), KindCallbacks(), music = music) }
        }
        compose.onNodeWithText("In Rainbows").assertIsDisplayed()
        compose.onNodeWithText("Concerts").performClick()
        compose.onNodeWithText("Listens").performClick()
        assertEquals(listOf("Concerts", "Listens"), did)
        music = views(MusicView.Concerts)
        compose.onNodeWithText("On tour").assertIsDisplayed()
        compose.onNodeWithText("In Rainbows").assertDoesNotExist()
        music = views(MusicView.Listens, concerts = false)
        row("Nude").assertIsDisplayed()
        compose.onNodeWithText("Concerts").assertDoesNotExist()
    }
}

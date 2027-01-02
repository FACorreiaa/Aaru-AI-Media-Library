package app.aaru.feature.library

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ShowProgress
import app.aaru.data.CallResult
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.design.AaruTheme
import app.aaru.design.ToastTone
import app.aaru.design.positionWords
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import app.aaru.rules.NowItem
import app.aaru.rules.Position
import app.aaru.shelf.Said
import app.aaru.shelf.ShelfTitle
import app.aaru.shelf.TitleSheet
import app.aaru.shelf.TitleSheetContent
import app.aaru.shelf.toast
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class LibraryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(screen: @Composable () -> Unit) = compose.setContent { AaruTheme(content = screen) }

    private fun library(on: LibraryCallbacks, pending: Set<UUID> = emptySet()) = show {
        val state = libraryState(Shelf(everything), LibraryFilter(), rows = false, pending = pending)
        LibraryScreen(state, TextFieldState(), SnackbarHostState(), on)
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    fun `a card takes the next step, and waits while one is on its way`() {
        val steps = mutableListOf<Pair<String, NowWrite>>()
        val titles = TitleCallbacks(onStep = { item, step -> steps += item.entry.title.title to step })
        library(LibraryCallbacks(titles = titles), pending = setOf(dark.id))
        tap("Mark S1 · E4 watched")
        assertEquals(listOf("Severance" to NowWrite.Tick(EpisodeRef(1, 4))), steps)
        compose.onAllNodesWithText("Mark S1 · E2 watched").onFirst().assertIsNotEnabled()
    }

    @Test
    fun `the title just changed goes first, where it is seen`() {
        val others = (1..4).map {
            severance.copy(id = UUID(9, it.toLong()), progress = ShowProgress(8, 9, EpisodeRef(1, 9)))
        }
        var shelf by mutableStateOf(Shelf(others))
        show {
            val state = libraryState(shelf, LibraryFilter(), rows = false, pending = emptySet())
            LibraryScreen(state, TextFieldState(), SnackbarHostState(), LibraryCallbacks())
        }
        compose.onAllNodesWithText("Mark S1 · E9 watched").onFirst().assertIsDisplayed()
        shelf = Shelf(listOf(severance) + others)
        compose.onNodeWithText("Mark S1 · E4 watched").assertIsDisplayed()
    }

    @Test
    fun `a book asks for its page, numbers only`() {
        val steps = mutableListOf<NowWrite>()
        library(LibraryCallbacks(titles = TitleCallbacks(onStep = { _, step -> steps += step })))
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.5f) }
        compose.onNodeWithText("Update page").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        val field = compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
        field.performTextReplacement("12a")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        field.performTextReplacement("120")
        tap("Save")
        assertEquals(listOf<NowWrite>(NowWrite.Page(120)), steps)
        compose.onNodeWithText("Save").assertDoesNotExist()
    }

    @Test
    fun `the backlog's line and a group's page name what they open`() {
        val opened = mutableListOf<Pair<NowGroup, Boolean>>()
        library(LibraryCallbacks(LibraryPlaces(onGroup = { group, _, backlog -> opened += group to backlog })))
        tap("1 in your backlog")
        assertEquals(listOf(NowGroup.Watching to true), opened)
    }

    @Test
    fun `the lists are one tap away, and so is putting a title on one`() {
        val did = mutableListOf<String>()
        val titles = TitleCallbacks(onList = { did += it.title.title })
        library(LibraryCallbacks(LibraryPlaces(views = OtherViews(onLists = { did += "lists" })), titles = titles))
        tap("Titles")
        tap("Lists")
        compose.onAllNodesWithText("Severance").onFirst().performTouchInput { longClick() }
        tap("Add to a list…")
        assertEquals(listOf("lists", "Severance"), did)
    }

    @Test
    fun `the View menu leads to the lists, the Worlds and the history`() {
        val did = mutableListOf<String>()
        val views = OtherViews(
            onLists = { did += "lists" },
            onWorlds = { did += "worlds" },
            onHistory = { did += "history" }
        )
        library(LibraryCallbacks(LibraryPlaces(views = views)))
        listOf("Lists", "Worlds", "History").forEach { view ->
            tap("Titles")
            tap(view)
        }
        assertEquals(listOf("lists", "worlds", "history"), did)
    }

    @Test
    fun `the kind menu narrows the titles, and has no Sports`() {
        val kinds = mutableListOf<MediaKind?>()
        library(LibraryCallbacks(filter = FilterCallbacks(onKind = { kinds += it })))
        tap("All media")
        compose.onNodeWithText("Sports").assertDoesNotExist()
        tap("TV")
        assertEquals(listOf<MediaKind?>(MediaKind.Show), kinds)
    }

    @Test
    fun `removing asks first`() {
        val removed = mutableListOf<String>()
        val title = ShelfTitle(arrival, MediaKind.Film)
        show { TitleSheet(title, false, {}, {}, { removed += arrival.title.title }, {}) }
        tap("Remove from library…")
        assertEquals(emptyList<String>(), removed)
        tap("Remove")
        assertEquals(listOf("Arrival"), removed)
    }

    @Test
    fun `a book is not offered as watched`() {
        show { TitleSheetContent(ShelfTitle(dune, MediaKind.Book), false, {}, {}, {}) }
        compose.onNodeWithText("Mark watched").assertDoesNotExist()
        compose.onNodeWithText("43%", substring = true).assertExists()
    }

    @Test
    fun `the backlog opens, and a row finishes a title`() {
        val steps = mutableListOf<NowWrite>()
        val on = NowGroupCallbacks(onStep = { _, step -> steps += step })
        show {
            NowGroupScreen(
                NowVisit(NowGroup.Watching),
                NowGroupState(everything, showsRows = true),
                SnackbarHostState(),
                on
            )
        }
        compose.onNodeWithText("Frieren", substring = true).assertDoesNotExist()
        tap("Show 1")
        compose.onNodeWithText("Frieren", substring = true).assertExists()
        compose.onNodeWithContentDescription("Mark S1 · E4 watched: Severance").performClick()
        assertEquals(listOf<NowWrite>(NowWrite.Tick(EpisodeRef(1, 4))), steps)
    }

    private fun watching(rows: Boolean?) = show {
        val state = NowGroupState(everything, showsRows = rows)
        NowGroupScreen(NowVisit(NowGroup.Watching), state, SnackbarHostState(), NowGroupCallbacks())
    }

    @Test
    fun `a group opens as rows on a phone`() {
        watching(rows = null)
        compose.onNodeWithContentDescription("Show as posters").assertExists()
    }

    @Test
    fun `a group opens as cards on a phone where the user chose them`() {
        watching(rows = false)
        compose.onNodeWithContentDescription("Show as rows").assertExists()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun `a group opens as cards on a tablet`() {
        watching(rows = null)
        compose.onNodeWithContentDescription("Show as rows").assertExists()
    }

    @Test
    fun `one episode is not episodes`() {
        val said = mutableListOf<String>()
        compose.setContent { said += listOf(1, 9).map { positionWords(Position.Episodes(1, it)) } }
        compose.runOnIdle { assertEquals(listOf("1 of 1 episode", "1 of 9 episodes"), said.take(2)) }
    }

    @Test
    fun `each write is said in the words of what it was on`() {
        val words = RuntimeEnvironment.getApplication().resources
        val undo = UUID(0, 1)

        fun said(said: Said) = said.toast(words).message
        val show = NowItem(severance, MediaKind.Show)
        val tick = Said.Stepped(show, NowWrite.Tick(EpisodeRef(1, 4)), undo).toast(words)
        assertEquals("Marked S1 · E4 of Severance watched" to "Undo", tick.message to tick.actionLabel)
        assertEquals("On page 12 of Dune", said(Said.Stepped(NowItem(dune, MediaKind.Book), NowWrite.Page(12), undo)))
        assertEquals("Marked Dune read", said(Said.Stepped(NowItem(dune, MediaKind.Book), NowWrite.Finish, undo)))
        assertEquals("Caught up on 6 aired episodes", said(Said.Marked(MarkedWatched(severance, 6, undo))))
        assertEquals("Marked 1 episode of Dark", said(Said.Marked(MarkedWatched(dark, 1, undo))))
        assertEquals("Already caught up", said(Said.Marked(MarkedWatched(severance, 0, null))))
        val film = arrival.copy(status = LibraryStatus.finished)
        assertEquals("Marked Arrival watched", said(Said.Marked(MarkedWatched(film, 0, undo))))
        val applied = Said.Applied("Add 2 titles", undo).toast(words)
        assertEquals("Applied: Add 2 titles" to "Undo", applied.message to applied.actionLabel)
        val failed = Said.Failed(CallResult.Refused(null)).toast(words)
        assertEquals("That change was not saved. Try again." to ToastTone.Problem, failed.message to failed.tone)
        assertNull(failed.actionLabel)
    }
}

package app.aaru.feature.imports

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.TraktConnection
import app.aaru.data.CallResult
import app.aaru.data.imports.ImportsIndex
import app.aaru.design.AaruTheme
import app.aaru.rules.ImportSource
import app.aaru.shelf.NameSaving
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
class ImportScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val toasts = SnackbarHostState()
    private val discard = PlanCallbacks(onDiscard = { did += "discard" })
    private val undo = PlanCallbacks(onUndoListens = { did += "undo" })

    private fun show(screen: @Composable () -> Unit) = compose.setContent { AaruTheme(content = screen) }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    private fun tap(text: String) {
        scrollTo(text)
        compose.onNodeWithText(text).performClick()
    }

    private fun import(state: ImportState, on: ImportCallbacks = ImportCallbacks()) =
        show { ImportScreen(state, toasts, on) }

    @Test
    fun `each source leads somewhere, and only one at a time`() {
        var state by mutableStateOf(ImportsState(ImportsIndex(listOf(planned, imported)), TraktConnection(false)))
        val on = ImportsCallbacks(
            onOpen = { did += "open ${it.filename}" },
            onSource = { did += it.name },
            trakt = TraktCallbacks(onConnect = { did += "connect" })
        )
        show { ImportsScreen(state, toasts, on) }
        tap("ratings.csv")
        tap("Connect Trakt")
        tap("Goodreads")
        tap("goodreads_library_export.csv")
        assertEquals(listOf("open ratings.csv", "connect", "Goodreads", "open goodreads_library_export.csv"), did)
        did.clear()
        state = state.copy(doing = Doing.Starting(ImportSource.Goodreads))
        tap("Kindle highlights")
        assertEquals(emptyList<String>(), did)
    }

    @Test
    fun `an import that began shows at the top of a page that was open already`() {
        var state by mutableStateOf(ImportsState())
        show { ImportsScreen(state, toasts, ImportsCallbacks()) }
        compose.onNodeWithText("Connect Trakt").assertIsNotEnabled()
        state = ImportsState(ImportsIndex(listOf(running)), TraktConnection(true, "ann"))
        compose.onNodeWithText("Under way").assertIsDisplayed()
        compose.onNodeWithText("IMDb · Matching titles… 41%").assertIsDisplayed()
        compose.onNodeWithText("Connected as ann").assertIsDisplayed()
    }

    @Test
    fun `the username is sent without its spaces, and why it was refused is said`() {
        var asking by mutableStateOf(Asking(ImportSource.AniList))
        show { UsernameDialog(asking, { did += it }, {}) }
        compose.onNodeWithText("Import from AniList").assertExists()
        compose.onNodeWithText("Import").assertIsNotEnabled()
        compose.onNodeWithText("Username").performTextInput(" ann ")
        compose.onNodeWithText("Import").performClick()
        assertEquals(listOf("ann"), did)
        asking = asking.copy(saving = NameSaving(problem = CallResult.Refused("AniList has no user ann.")))
        compose.onNodeWithText("AniList has no user ann.").assertIsDisplayed()
    }

    @Test
    fun `a plan is approved, discarded once asked, and its rows are ticked, changed and found`() {
        val on = ImportCallbacks(
            plan = PlanCallbacks(onApprove = { did += "approve" }, onDiscard = { did += "discard" }),
            rows = RowCallbacks(
                onLeaveOut = { row, leftOut -> did += "${row.index} $leftOut" },
                onFind = { did += "find ${it.index}" },
                onMatchAll = { did += "match all" }
            )
        )
        import(ImportState(plan), on)
        compose.onNodeWithText("Approve and import").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.onNodeWithText("Cancel").performClick()
        tap("Match all")
        scrollTo("Will be filled in (1)")
        compose.onNodeWithContentDescription("Find The Lost Reel of Nowhere (1931)").performClick()
        compose.onNodeWithContentDescription("Add Fight Club!! (2009)").assertIsOn().performClick()
        compose.onNodeWithContentDescription("Add The Prestige (1996)").assertIsOff().performClick()
        compose.onNodeWithContentDescription("Change the guess for Fight Club!!").performClick()
        assertEquals(listOf("approve", "match all", "find 1", "2 true", "3 false", "find 2"), did)
        compose.onNodeWithText("Arrival (2016)").assertDoesNotExist()
    }

    @Test
    fun `nothing is approved when every row is left out`() {
        import(ImportState(plan.copy(rows = listOf(prestige))))
        compose.onNodeWithText("Approve and import").assertIsNotEnabled()
    }

    @Test
    fun `an import that waits can be canceled, and one at work cannot`() {
        var detail by mutableStateOf(ImportDetail(queued, emptyList()))
        show { ImportScreen(ImportState(detail), toasts, ImportCallbacks(plan = discard)) }
        compose.onNodeWithText("Starts in a few seconds.").assertExists()
        compose.onNodeWithText("2,001 entries").assertExists()
        compose.onNodeWithText("Cancel this import").performClick()
        assertEquals(listOf("discard"), did)
        detail = ImportDetail(running, emptyList())
        compose.onNodeWithText("Cancel this import").assertDoesNotExist()
        compose.onNodeWithText("840 of 2,001").assertExists()
    }

    @Test
    fun `a failed import says why and can be removed`() {
        import(ImportState(ImportDetail(failed, emptyList())), ImportCallbacks(plan = discard))
        compose.onNodeWithText("Trakt did not answer.").assertIsDisplayed()
        compose.onNodeWithText("Remove this import").performClick()
        assertEquals(listOf("discard"), did)
        compose.onNodeWithText("The plan").assertDoesNotExist()
    }

    @Test
    fun `listens have their own counts and their own undo`() {
        var detail by mutableStateOf(ImportDetail(listens, emptyList()))
        show { ImportScreen(ImportState(detail), toasts, ImportCallbacks(plan = undo)) }
        compose.onNodeWithText("Add 18,204 listens").assertIsEnabled()
        compose.onNodeWithText("Left out").assertExists()
        detail = detail.copy(job = listens.copy(state = imported.state))
        compose.onNodeWithText("Undo this import").performClick()
        assertEquals(listOf("undo"), did)
        compose.onNodeWithText("See it in History").assertDoesNotExist()
        detail = ImportDetail(listens.copy(stats = listens.stats.copy(created = 0)), emptyList())
        compose.onNodeWithText("Add 0 listens").assertIsNotEnabled()
    }

    @Test
    fun `CAT takes a link, or shows by name`() {
        val link = TextFieldState()
        val on = CatCallbacks(onLink = { did += it }, onShows = { did += it })
        show { CatScreen(null, toasts, on, link = link, shows = TextFieldState("Severance\nThe Bear")) }
        compose.onNodeWithText("Import from link").assertIsNotEnabled()
        compose.onNodeWithText("Import list").performClick()
        compose.onNodeWithText("Your CAT iCal link").performTextInput("https://example.com/a.ics")
        compose.onNodeWithText("Import from link").performClick()
        assertEquals(listOf("Severance\nThe Bear", "https://example.com/a.ics"), did)
    }

    @Test
    fun `Stremio's code is approved in the browser, and asked for again when it failed`() {
        var state by mutableStateOf(StremioState(code))
        show { StremioScreen(state, toasts, {}, onApprove = { did += it }, onRetry = { did += "retry" }) }
        compose.onNodeWithContentDescription("Your code: A B C D").assertIsDisplayed()
        compose.onNodeWithText("Approve on stremio.com").performClick()
        state = StremioState(problem = CallResult.Refused("The code expired."))
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf(code.page, "retry"), did)
    }
}

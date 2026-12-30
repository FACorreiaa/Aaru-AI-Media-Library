package app.aaru.feature.home

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.design.AaruTheme
import app.aaru.shelf.CaptureLeads
import app.aaru.shelf.CaptureViewModel
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1400dp-420dpi")
class RequestScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val shown = mutableStateOf(RequestsState())

    private fun home(state: RequestsState, sides: Sides = Sides()) {
        shown.value = state
        val on = HomeCallbacks(HomePlaces(beyond = BeyondHome(onHistory = { did += "history" })))
        compose.setContent {
            AaruTheme {
                HomeScreen(
                    homeState(everything, entries, emptySet(), now, sides = sides),
                    SnackbarHostState(),
                    on,
                    requests = shown.value,
                    onAnswer = { plan, approved -> did += "${plan.agentName} $approved" }
                )
            }
        }
    }

    private fun tap(words: String) = compose.onNodeWithText(words).performClick()

    @Test
    fun `a request says who asks and what would change, and takes a yes or a no`() {
        home(RequestsState(listOf(catchUp)))
        compose.onNodeWithText("Waiting for you").assertIsDisplayed()
        compose.onNodeWithText("Claude asks").assertIsDisplayed()
        compose.onNodeWithText("Add 2 titles, mark 1 episode").assertIsDisplayed()
        compose.onNodeWithText("1 episode · 2 titles added · nothing changes until you approve").assertIsDisplayed()
        compose.onNodeWithText("Added One Piece to Plan to read").assertIsDisplayed()
        compose.onNodeWithText("Marked S2 · E3 of Severance watched").assertIsDisplayed()
        tap("Approve")
        tap("Not this")
        assertEquals(listOf("Claude true", "Claude false"), did)
        shown.value = RequestsState(listOf(catchUp), setOf(catchUp.id))
        compose.onNodeWithText("Approve").assertIsNotEnabled()
        compose.onNodeWithText("Not this").assertIsNotEnabled()
    }

    @Test
    fun `one change is not said twice`() {
        home(RequestsState(listOf(removal)))
        compose.onNodeWithText(
            "3 items updated · 1 title removed · nothing changes until you approve"
        ).assertIsDisplayed()
        compose.onNodeWithText("Removed Berserk").assertDoesNotExist()
    }

    @Test
    fun `an answered one says what became of it, and only an applied one leads to History`() {
        home(RequestsState(listOf(catchUp.ended(Status.applied))))
        compose.onNodeWithText("Approve").assertDoesNotExist()
        compose.onNodeWithText("Applied. You can undo it from History.").assertIsDisplayed()
        tap("Open History")
        assertEquals(listOf("history"), did)
        mapOf(
            Status.denied to "You said no. Nothing changed.",
            Status.stale to "Your library changed since, so nothing was applied.",
            Status.expired to "Expired. Nothing changed."
        ).forEach { (status, words) ->
            shown.value = RequestsState(listOf(catchUp.ended(status)))
            compose.onNodeWithText(words).assertIsDisplayed()
            compose.onNodeWithText("Open History").assertDoesNotExist()
            compose.onNodeWithText("Not this").assertDoesNotExist()
        }
    }

    @Test
    fun `captures come before requests, under one heading`() {
        home(RequestsState(listOf(catchUp)), Sides(waiting = listOf(found)))
        compose.onNodeWithText("Waiting for you").assertIsDisplayed()
        val capture = compose.onNodeWithText("Add 7 · 2 need a pick").fetchSemanticsNode().positionInRoot.y
        assertEquals(true, capture < compose.onNodeWithText("Claude asks").fetchSemanticsNode().positionInRoot.y)
    }

    @Test
    fun `a capture's review opens with the composer out of view`() {
        val model = CaptureViewModel(FakeCaptures(), FakePictures(), FakeSharing(AISharing.State.allowed))
        val opened = mutableListOf<UUID>()
        compose.setContent { AaruTheme { CaptureLeads(model) { opened += it } } }
        model.words.setTextAndPlaceCursorAtEnd("Dune")
        model.send()
        compose.waitForIdle()
        assertEquals(listOf(UUID(8, 1)), opened)
    }
}

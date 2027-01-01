package app.aaru.feature.assistant

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.design.AaruTheme
import app.aaru.shelf.CatalogTaps
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1400dp-420dpi")
class TurnPartsTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var state by mutableStateOf(CardState())
    private val on = PartCallbacks(
        titles = CatalogTaps(onHit = { did += "hit ${it.title}" }),
        onAnswer = { plan, approved -> did += "${plan.summary} $approved" },
        onUndo = { did += "undo $it" },
        onImport = { did += "import $it" },
        onHistory = { did += "history" },
        onPage = { did += it }
    )

    private fun show(shown: CardState) {
        state = shown
        compose.setContent { AaruTheme { AssistantCard(state, CardCallbacks(parts = on)) } }
    }

    private fun tap(words: String) = compose.onNodeWithText(words).performScrollTo().performClick()

    @Test
    fun `a searched turn shows its pages and its plan, and has nothing to undo`() {
        show(cardWith(searched))
        tap("Dune: Part Three dated for December 2026")
        compose.onNodeWithText("example.com").assertIsDisplayed()
        tap("example.org")
        compose.onNodeWithText("Not a page").assertDoesNotExist()
        tap("Dune")
        tap("Approve")
        compose.onNodeWithText("Undo").assertDoesNotExist()
        val pages = listOf("https://www.example.com/dune-part-three", "https://example.org/news")
        assertEquals(pages + "hit Dune" + "Add 2 titles true", did)
    }

    @Test
    fun `a plan waits while its answer is on its way, and once taken back is not applied any more`() {
        show(cardWith(searched).copy(pending = setOf(plan(Status.pending).id)))
        compose.onNodeWithText("Approve").performScrollTo().assertIsNotEnabled()
        val turn = state.chat.turns.single().copy(decided = plan(Status.applied))
        state = CardState(state.chat.copy(turns = listOf(turn)))
        tap("Open History")
        state = CardState(state.chat.copy(undone = setOf(action)))
        compose.onNodeWithText("Open History").assertDoesNotExist()
        compose.onNodeWithText("Undone").performScrollTo().assertIsDisplayed()
        assertEquals(listOf("history"), did)
    }

    @Test
    fun `a change says what it was and is taken back once`() {
        show(cardWith(ChatComponentsFrame(actionId = action, actionSummary = "Added Dune to Plan to watch")))
        compose.onNodeWithText("Added Dune to Plan to watch").assertIsDisplayed()
        tap("Undo")
        state = state.copy(pending = setOf(action))
        compose.onNodeWithText("Undo").assertIsNotEnabled()
        state = state.copy(chat = state.chat.copy(undone = setOf(action)), pending = emptySet())
        compose.onNodeWithText("Undo").assertDoesNotExist()
        compose.onNodeWithText("Undone").assertIsDisplayed()
        assertEquals(listOf("undo $action"), did)
    }

    @Test
    fun `a roadmap shows its steps and leads to its review, until that is deleted`() {
        show(cardWith(ChatComponentsFrame(roadmap = secretWars, importId = action)))
        compose.onNodeWithText("4 titles in 2 steps · nothing is added until you review").assertExists()
        compose.onNodeWithText("2. Incursions").assertExists()
        compose.onNode(hasText("Loki") and hasText("Show · 2021") and hasText("Both seasons")).assertExists()
        compose.onNode(hasText("What If...?") and hasText("Optional")).assertExists()
        compose.onNode(hasText("Secret Wars") and hasText("Side by side")).assertExists()
        assertEquals(1, compose.onAllNodesWithText("Side by side").fetchSemanticsNodes().size)
        compose.onNodeWithText("Review the import").assertDoesNotExist()
        tap("Review and save")
        assertEquals(listOf("import $action"), did)
        state = cardWith(ChatComponentsFrame(roadmap = secretWars))
        compose.onNodeWithText("The review for this list was deleted.").assertExists()
        compose.onNodeWithText("Review and save").assertDoesNotExist()
    }
}

package app.aaru.feature.assistant

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.api.ChatReply.State
import app.aaru.data.assistant.AssistantState
import app.aaru.design.AaruTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class AssistantCardTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private var state by mutableStateOf(CardState(AssistantState(isOn = true)))
    private val on = CardCallbacks(
        onSend = { did.add("send $it") },
        onNewChat = { did += "new" },
        onClose = { did += "close" },
        onAllow = { did += "allow" },
        onNotNow = { did += "not now" },
        onReview = { did += "review" }
    )

    private fun show(modifier: Modifier = Modifier) =
        compose.setContent { AaruTheme { AssistantCard(state, on, modifier) } }

    private fun shows(vararg replies: ChatReply) {
        val turns = replies.mapIndexed { at, reply -> asked("question $at", reply, at.toLong()) }
        state = state.copy(chat = AssistantState(true, turns))
    }

    private val field get() = compose.onNode(hasSetTextAction())
    private val send get() = compose.onNodeWithContentDescription("Send")

    @Test
    fun `it opens ready to type, sends what was typed, and empties the field`() {
        show()
        compose.onNodeWithText(
            "Ask about your library, what's airing, or anything you're tracking."
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("New chat").assertDoesNotExist()
        field.assertIsFocused()
        send.assertIsNotEnabled()
        field.performTextInput("what is on tonight?")
        send.performClick()
        send.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Close").performClick()
        assertEquals(listOf("send what is on tonight?", "close"), did)
    }

    @Test
    fun `while an answer comes its status shows, and the next question waits`() {
        show()
        shows(ChatReply())
        compose.onNodeWithText("Aaru is thinking…").assertIsDisplayed()
        field.performTextInput("next")
        send.assertIsNotEnabled()
        shows(ChatReply(status = "Checking your library"))
        compose.onNodeWithText("Aaru is thinking…").assertDoesNotExist()
        compose.onNodeWithText("Checking your library").assertIsDisplayed()
        shows(ChatReply("Two **episodes**", state = State.Answered))
        compose.onNodeWithText("Two episodes").assertIsDisplayed()
        send.assertIsEnabled()
        compose.onNodeWithContentDescription("New chat").performClick()
        assertEquals(listOf("new"), did)
    }

    @Test
    fun `an answer that did not come says why`() {
        show()
        val why = mapOf(
            ChatProblem.Said("Aaru is resting.") to "Aaru is resting.",
            ChatProblem.Unreachable to "Aaru could not reach the server. Check your connection and try again.",
            ChatProblem.CutOff to "That answer was cut off. Ask again.",
            ChatProblem.Busy to "Aaru is still finishing the last answer. Try again in a moment.",
            ChatProblem.FilesGone to "Those files are no longer here. Attach them again."
        )
        why.forEach { (problem, words) ->
            shows(ChatReply(state = State.Failed, problem = problem))
            compose.onNodeWithText(words).assertIsDisplayed()
        }
    }

    @Test
    fun `a question that is too long stays to be cut down`() {
        show()
        field.performTextInput("a".repeat(4001))
        compose.onNodeWithText("That's too long for Aaru. Try something shorter.").assertExists()
        send.assertIsNotEnabled()
    }

    @Test
    fun `without AI sharing the card asks, or beside an old chat says it is off`() {
        state = state.copy(needsSharing = true)
        show()
        compose.onNodeWithText("Allow").performScrollTo().performClick()
        compose.onNodeWithText("Not now").performScrollTo().performClick()
        field.assertDoesNotExist()
        shows(ChatReply("Old words", state = State.Answered))
        compose.onNodeWithText("Old words").assertIsDisplayed()
        field.assertDoesNotExist()
        compose.onNodeWithText("Review").performClick()
        assertEquals(listOf("allow", "not now", "review"), did)
    }

    @Test
    fun `the last line stays in view as it is written, until the user scrolls up`() {
        fun lines(count: Int) = List(count) { "line $it" }.joinToString("\n\n")
        show(Modifier.height(400.dp))
        shows(ChatReply("first answer", state = State.Answered), ChatReply(lines(40), "Writing"))
        compose.onNodeWithText("Writing").assertIsDisplayed()
        shows(ChatReply("first answer", state = State.Answered), ChatReply(lines(80), "Still writing"))
        compose.onNodeWithText("Still writing").assertIsDisplayed()
        compose.onNodeWithText("first answer").performScrollTo().assertIsDisplayed()
        shows(ChatReply("first answer", state = State.Answered), ChatReply(lines(120), "Nearly there"))
        compose.onNodeWithText("first answer").assertIsDisplayed()
        compose.onNodeWithText("Nearly there").assertIsNotDisplayed()
        shows(
            ChatReply("first answer", state = State.Answered),
            ChatReply(lines(120), state = State.Answered),
            ChatReply(status = "On the next one")
        )
        compose.onNodeWithText("On the next one").assertIsDisplayed()
    }
}

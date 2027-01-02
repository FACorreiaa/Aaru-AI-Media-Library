package app.aaru.feature.assistant

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.aaru.data.CallResult
import app.aaru.data.assistant.AssistantState
import app.aaru.data.assistant.ChatWork
import app.aaru.data.assistant.ChatsProblem
import app.aaru.data.assistant.ChatsProblem.What
import app.aaru.data.assistant.ChatsState
import app.aaru.data.assistant.StoredChat
import app.aaru.design.AaruTheme
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The chats from before, in the card and in Your data. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class ChatsTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val on = ChatsCallbacks(
        onList = { did += "list $it" },
        onRefresh = { did += "refresh" },
        onMore = { did += "more" },
        onOpen = { did += "open $it" },
        onDelete = { did += "delete $it" }
    )
    private var state by mutableStateOf(ChatsState(before))

    private fun card() = compose.setContent {
        AaruTheme {
            AssistantCard(
                CardState(AssistantState(isOn = true)),
                CardCallbacks(chats = on),
                chats = CardChats(isListed = true, state, now)
            )
        }
    }

    private fun page() = compose.setContent { AaruTheme { ChatsScreen(state, now, { did += "back" }, on) } }

    private fun says(words: String) = compose.onNodeWithText(words).assertIsDisplayed()

    @Test
    fun `the card shows them in place of its chat, and a tap opens one`() {
        card()
        says("Your chats")
        says("5 minutes ago")
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        says("A chat with Aaru")
        compose.onNodeWithText("Where do I start with Dune?").performClick()
        compose.onNodeWithContentDescription("Back to chat").performClick()
        assertEquals(listOf("open ${UUID(0, 1)}", "list false"), did)
    }

    @Test
    fun `one is deleted only after the user says so again`() {
        card()
        val delete = compose.onNodeWithContentDescription("Delete the chat: Where do I start with Dune?")
        delete.performClick()
        says("This removes what you and Aaru said in it. Changes Aaru made to your library stay.")
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), did)
        delete.performClick()
        compose.onNodeWithText("Delete chat").performClick()
        compose.onNodeWithText("Delete this chat?").assertDoesNotExist()
        assertEquals(listOf("delete ${UUID(0, 1)}"), did)
    }

    @Test
    fun `while one is opened the others wait`() {
        state = state.copy(work = ChatWork.Opening(UUID(0, 1)))
        card()
        compose.onNodeWithContentDescription("Opening…").assertIsDisplayed()
        compose.onNodeWithText("A chat with Aaru").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Delete the chat: A chat with Aaru").assertIsNotEnabled()
    }

    @Test
    fun `there are more, none, or a reason why not`() {
        state = state.copy(next = "c1")
        card()
        compose.onNodeWithText("Show more").performClick()
        state = state.copy(isLoading = true)
        compose.onNodeWithText("Loading…").assertIsNotEnabled()
        state = ChatsState(emptyList())
        says("No chats yet.")
        state = ChatsState(before, problem = ChatsProblem(What.Delete, CallResult.Refused(null)))
        says("That chat was not deleted.")
        says("A chat with Aaru")
        state = ChatsState(problem = ChatsProblem(What.Load, CallResult.Refused(null)))
        says("Your chats could not be loaded.")
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("more", "refresh"), did)
    }

    @Test
    fun `the page in Your data shows the same ones`() {
        page()
        says("Chats with Aaru")
        compose.onNodeWithText("Where do I start with Dune?").performClick()
        state = ChatsState(emptyList())
        says("What you ask Aaru from the owl shows up here.")
        state = ChatsState(problem = ChatsProblem(What.Load, CallResult.Offline))
        says("Your chats didn't load")
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("open ${UUID(0, 1)}", "refresh", "back"), did)
    }

    private fun show(chat: CallResult<StoredChat>?) = compose.setContent {
        AaruTheme {
            StoredChatScreen(chat, StoredChatCallbacks({ did += "back" }, { did += "retry" }, { did += "import $it" }))
        }
    }

    private fun scrollTo(words: String) = compose.onNode(hasScrollAction()).performScrollToNode(hasText(words))

    @Test
    fun `a chat to read has its turns, and nothing in it changes the library`() {
        val withImport = stored.turns.first().let { turn ->
            turn.copy(reply = turn.reply.copy(parts = turn.reply.parts.copy(importId = action)))
        }
        show(CallResult.Done(stored.copy(turns = listOf(withImport) + stored.turns.drop(1))))
        says("Where do I start with Dune?")
        scrollTo("Review and save")
        compose.onNodeWithText("Review and save").performClick()
        assertEquals(listOf("import $action"), did)
        scrollTo("Two have a date.")
        scrollTo("This answer was stopped before it finished.")
        scrollTo("To carry on with this chat, open the owl and choose it under Chats.")
        compose.onNodeWithText("Approve").assertDoesNotExist()
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun `a chat that did not come says why`() {
        show(CallResult.Refused("That chat doesn't exist."))
        says("That chat doesn't exist.")
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), did)
    }
}

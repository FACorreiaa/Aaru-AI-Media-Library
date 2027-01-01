package app.aaru.feature.assistant

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import app.aaru.api.ChatReply
import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.data.assistant.AssistantState
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruButton
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The card in its sheet, over a page with an owl. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class AssistantHostTest {
    @get:Rule
    val compose = createComposeRule()

    private val assistant = FakeAssistant()
    private val card = model(assistant)
    private val did get() = assistant.did.filter { it != "look" }

    @Composable
    private fun Page(places: AssistantPlaces = AssistantPlaces()) = AaruTheme {
        AssistantHost(places, card, onList = {}) {
            Column {
                AskAaruButton("home")
                Text("The page")
            }
        }
    }

    private val owl get() = compose.onNodeWithContentDescription("Ask Aaru")
    private val close get() = compose.onNodeWithContentDescription("Close")

    @Test
    fun `Back closes the card and leaves the page`() {
        compose.setContent { Page() }
        owl.performClick()
        close.assertIsDisplayed()
        Espresso.pressBack()
        compose.waitForIdle()
        close.assertDoesNotExist()
        compose.onNodeWithText("The page").assertIsDisplayed()
        assertEquals(listOf("open", "close"), did)
    }

    @Test
    fun `turning the phone keeps the card open, and its answer coming`() {
        val phone = StateRestorationTester(compose)
        phone.setContent { Page() }
        owl.performClick()
        compose.waitForIdle()
        phone.emulateSavedInstanceStateRestore()
        close.assertIsDisplayed()
        assertEquals(listOf("open"), did)
        close.performClick()
        compose.waitForIdle()
        assertEquals(listOf("open", "close"), did)
    }

    @Test
    fun `there is no owl while the server has no assistant`() {
        assistant.state.value = AssistantState(isOn = false)
        compose.setContent { Page() }
        compose.onNodeWithText("The page").assertIsDisplayed()
        owl.assertDoesNotExist()
        assistant.state.value = AssistantState(isOn = true)
        owl.assertIsDisplayed()
    }

    @Test
    fun `an import opens once the card is closed`() {
        val reply = ChatReply("Here", parts = ChatComponentsFrame(importId = action), state = ChatReply.State.Answered)
        assistant.state.value = AssistantState(true, listOf(asked("the order?", reply)))
        compose.setContent { Page(AssistantPlaces(onImport = { assistant.did += "import $it" })) }
        owl.performClick()
        compose.onNodeWithText("Review the import").performClick()
        compose.waitForIdle()
        close.assertDoesNotExist()
        assertEquals(listOf("open", "close", "import $action"), did)
    }
}

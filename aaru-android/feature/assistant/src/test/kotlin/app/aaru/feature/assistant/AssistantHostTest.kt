package app.aaru.feature.assistant

import android.Manifest
import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import app.aaru.api.ChatReply
import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.data.assistant.AssistantState
import app.aaru.data.assistant.ChatFilesState
import app.aaru.design.AaruTheme
import app.aaru.design.AskAaruAbout
import app.aaru.design.AskAaruButton
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The card in its sheet, over a page with an owl. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class AssistantHostTest {
    @get:Rule
    val compose = createComposeRule()

    private val assistant = FakeAssistant()
    private val voice = FakeVoice()
    private val files = FakeFiles()
    private val card = model(assistant, voice = voice, files = files)
    private val before = FakeChats()
    private val chats = ChatsViewModel(before)
    private val did get() = assistant.did.filter { it != "look" }

    @Composable
    private fun Page(places: AssistantPlaces = AssistantPlaces()) = AaruTheme {
        AssistantHost(places, card, chats, onList = {}) {
            Column {
                AskAaruButton("home")
                AskAaruAbout("the order of Dune", "search")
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
    fun `a link from outside closes the card`() {
        val links = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        compose.setContent { Page(AssistantPlaces(interrupted = links)) }
        owl.performClick()
        close.assertIsDisplayed()
        links.tryEmit(Unit)
        compose.waitForIdle()
        close.assertDoesNotExist()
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

    @Test
    fun `a chat from before opens in the card, which comes back to its own chat the next time`() {
        compose.setContent { Page() }
        owl.performClick()
        compose.onNodeWithContentDescription("Chats").performClick()
        compose.onNodeWithText("Where do I start with Dune?").performClick()
        compose.waitForIdle()
        assertEquals(listOf("refresh", "open ${UUID(0, 1)}"), before.did)
        compose.onNodeWithText("Your chats").assertDoesNotExist()
        compose.onNodeWithContentDescription("Chats").performClick()
        compose.onNodeWithText("Your chats").assertIsDisplayed()
        close.performClick()
        compose.waitForIdle()
        owl.performClick()
        compose.onNodeWithText("Your chats").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    private fun allowMicrophone() {
        assistant.state.value = AssistantState(isOn = true, hasVoice = true)
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
    }

    @Test
    fun `holding the owl listens at once, and turning the phone does not listen again`() {
        allowMicrophone()
        val phone = StateRestorationTester(compose)
        phone.setContent { Page() }
        owl.performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(listOf("listen home"), voice.did)
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        phone.emulateSavedInstanceStateRestore()
        close.assertIsDisplayed()
        assertEquals(listOf("listen home"), voice.did)
    }

    @Test
    fun `holding the owl opens the card to type in where there is no voice`() {
        compose.setContent { Page() }
        owl.performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), voice.did)
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test
    fun `a tap on the microphone listens, and a tap on the owl does not`() {
        allowMicrophone()
        compose.setContent { Page() }
        owl.performClick()
        compose.waitForIdle()
        assertEquals(emptyList<String>(), voice.did)
        compose.onNodeWithContentDescription("Talk to Aaru").performClick()
        compose.waitForIdle()
        assertEquals(listOf("listen home"), voice.did)
    }

    @Test
    fun `the voice is told when the app goes out of sight`() {
        val app = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry.createUnsafe(this).apply {
                currentState = Lifecycle.State.RESUMED
            }
        }
        compose.setContent { CompositionLocalProvider(LocalLifecycleOwner provides app) { Page() } }
        compose.runOnIdle { app.lifecycle.currentState = Lifecycle.State.STARTED }
        assertEquals(emptyList<String>(), voice.did)
        compose.runOnIdle { app.lifecycle.currentState = Lifecycle.State.CREATED }
        assertEquals(listOf("leave"), voice.did)
    }

    @Test
    fun `what was typed in Search is asked as the card opens, and turning the phone does not ask again`() {
        val phone = StateRestorationTester(compose)
        phone.setContent { Page() }
        compose.onNodeWithText("Ask Aaru: “the order of Dune”").performClick()
        compose.waitForIdle()
        assertEquals(listOf("open", "ask the order of Dune"), did)
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        phone.emulateSavedInstanceStateRestore()
        close.assertIsDisplayed()
        assertEquals(listOf("open", "ask the order of Dune"), did)
    }

    @Test
    fun `beside a file left in the card it is put in the field`() {
        files.state.value = ChatFilesState(listOf(file("ratings.csv", "a Letterboxd export")))
        compose.setContent { Page() }
        compose.onNodeWithText("Ask Aaru: “the order of Dune”").performClick()
        compose.onNode(hasSetTextAction()).assertTextContains("the order of Dune")
        assertEquals(listOf("open"), did)
    }
}

package app.aaru.feature.home

import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.aaru.api.generated.models.ImportJob
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.shelf.AiSharingAsk
import app.aaru.shelf.CaptureCallbacks
import app.aaru.shelf.CaptureComposer
import app.aaru.shelf.CaptureProblem
import app.aaru.shelf.CaptureState
import app.aaru.shelf.SharingAsk
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class CaptureScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val words = TextFieldState()
    private val shown = mutableStateOf(CaptureState())
    private val on = CaptureCallbacks({ did += "pick" }, { did += "remove $it" }, { did += "send" })

    private fun composer(state: CaptureState = CaptureState()) {
        shown.value = state
        compose.setContent { AaruTheme { CaptureComposer(words, shown.value, on) } }
    }

    @Test
    fun `on the page of books it asks for books`() {
        compose.setContent { AaruTheme { CaptureComposer(words, CaptureState(), on, booksOnly = true) } }
        compose.onNodeWithText("Paste a chat or list, or ask for books").assertIsDisplayed()
        compose.onNodeWithText("“X-Men books in reading order”", substring = true).assertIsDisplayed()
    }

    @Test
    fun `it sends once there is something to send`() {
        composer()
        compose.onNodeWithText("Nothing is added until you approve what Aaru found.").assertIsDisplayed()
        compose.onNodeWithText("Send").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Capture").performTextInput("Dune")
        compose.onNodeWithText("Send").assertIsEnabled().performClick()
        shown.value = CaptureState(sending = true)
        compose.onNodeWithContentDescription("Add a screenshot").assertIsNotEnabled()
        assertEquals(listOf("send"), did)
    }

    @Test
    fun `the keyboard covers none of it, also once more lines are typed`() {
        lateinit var window: View
        compose.setContent {
            window = LocalView.current
            AaruTheme {
                Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(600.dp))
                    CaptureComposer(words, shown.value, on)
                    Spacer(Modifier.height(600.dp))
                }
            }
        }
        compose.onNodeWithContentDescription("Capture").performClick()
        compose.runOnIdle {
            val keyboard = Insets.of(0, 0, 0, window.height * 2 / 5)
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), keyboard).build()
            ViewCompat.dispatchApplyWindowInsets(window, insets)
        }
        compose.onNodeWithText("Send").assertIsDisplayed()
        compose.onNodeWithContentDescription("Capture").performTextInput("Dune\nBerserk\nSeverance")
        compose.onNodeWithText("Send").assertIsDisplayed()
    }

    @Test
    fun `pictures are shown and taken off, and there is no sixth`() {
        composer(CaptureState(pictures = List(4) { ByteArray(1) }))
        compose.onNodeWithContentDescription("Capture").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Add a screenshot").performClick()
        compose.onAllNodesWithContentDescription("Remove the picture").onFirst().performClick()
        compose.onNodeWithText("Send").performClick()
        shown.value = CaptureState(pictures = List(5) { ByteArray(1) })
        compose.onNodeWithContentDescription("Add a screenshot").assertIsNotEnabled()
        assertEquals(listOf("pick", "remove 0", "send"), did)
    }

    @Test
    fun `why it was not sent stands in the note's place`() {
        composer(CaptureState(problem = CaptureProblem.NotSent(CallResult.Refused("That's 30 captures today."))))
        compose.onNodeWithText("That's 30 captures today.").assertIsDisplayed()
        shown.value = CaptureState(problem = CaptureProblem.TooLong)
        compose.onNodeWithText("That's long. Paste the text instead.").assertIsDisplayed()
        shown.value = CaptureState(problem = CaptureProblem.Unreadable)
        compose.onNodeWithText("Aaru could not open that picture.").assertIsDisplayed()
    }

    @Test
    fun `the question in place takes Allow or Not now, and says why an answer was not saved`() {
        val ask = mutableStateOf(SharingAsk(problem = CallResult.Refused("Try later.")))
        compose.setContent { AaruTheme { AiSharingAsk(ask.value, { did += "allow" }, { did += "not now" }) } }
        compose.onNodeWithText("Let Aaru use AI with your data?").assertIsDisplayed()
        compose.onNodeWithText("Text and pictures you send to capture.").assertExists()
        compose.onNodeWithText("Try later.").assertExists()
        compose.onNodeWithText("Not now").performScrollTo().performClick()
        compose.onNodeWithText("Allow").performScrollTo().performClick()
        assertEquals(listOf("not now", "allow"), did)
        ask.value = SharingAsk(answering = true)
        compose.onNodeWithText("Not now").assertIsNotEnabled()
    }

    @Test
    fun `captures wait on Home, and open their review`() {
        val sides = Sides(waiting = listOf(found, capture(ImportJob.State.running, number = 2)))
        val on = HomeCallbacks(HomePlaces(onImport = { did += "import $it" }))
        compose.setContent {
            AaruTheme {
                HomeScreen(homeState(everything, entries, emptySet(), now, sides = sides), SnackbarHostState(), on)
            }
        }
        compose.onNodeWithText("Waiting for you").assertIsDisplayed()
        compose.onNodeWithText("Nothing changes until you approve").assertIsDisplayed()
        compose.onNodeWithText("Matching titles…").assertIsDisplayed()
        compose.onNodeWithText("Add 7 · 2 need a pick").performClick()
        assertEquals(listOf("import ${found.id}"), did)
    }
}

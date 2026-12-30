package app.aaru.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaru.api.generated.models.AISharing.State
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharingScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(SharingState())
    private val switch get() = compose.onNode(hasText("AI data sharing") and isToggleable())

    @Test
    fun `the page says what is sent, and its switch gives the answer`() {
        val asked = mutableListOf<Boolean>()
        compose.setContent { AaruTheme { SharingScreen(state, onBack = {}, onChange = { asked += it }) } }
        compose.onNodeWithText("Let Aaru use AI with your data?").assertExists()
        compose.onNodeWithText("Text and pictures you send to capture.").assertExists()
        switch.assertIsOff().assertIsNotEnabled()
        state = SharingState(State.allowed)
        switch.assertIsOn().performScrollTo().performClick()
        assertEquals(listOf(false), asked)
        state = SharingState(State.allowed, saving = false)
        switch.assertIsOff().assertIsNotEnabled()
        state = SharingState(State.allowed, problem = SharingProblem.NotSaved(CallResult.Offline))
        switch.assertIsOn()
        compose.onNodeWithText("Your answer was not saved. Aaru could not reach the server.").assertExists()
    }

    @Test
    fun `Your data says what is set, once it is known, and leads there`() {
        var opened = 0
        compose.setContent {
            AaruTheme { YourDataScreen(ExportState(), state, YourDataCallbacks(onSharing = { opened++ })) }
        }
        compose.onNodeWithText("On").assertDoesNotExist()
        compose.onNodeWithText("Off").assertDoesNotExist()
        state = SharingState(State.unanswered)
        compose.onNodeWithText("Off").assertExists()
        state = SharingState(State.allowed)
        compose.onNodeWithText("On").assertExists()
        compose.onNodeWithText("AI data sharing").performScrollTo().performClick()
        assertEquals(1, opened)
    }
}

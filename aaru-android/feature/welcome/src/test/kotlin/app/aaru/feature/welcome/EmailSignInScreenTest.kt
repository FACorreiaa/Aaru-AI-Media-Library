package app.aaru.feature.welcome

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import app.aaru.design.AaruTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmailSignInScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val asked = mutableListOf<String>()
    private var state by mutableStateOf(EmailSignInState())

    private fun show() = compose.setContent {
        AaruTheme {
            EmailSignInScreen(state, { asked += "send $it" }, { asked += "code $it" }, { asked += "over" }, {})
        }
    }

    private val field get() = compose.onNode(hasSetTextAction())

    @Test
    fun `an address can be sent once it looks like one`() {
        show()
        field.assertIsFocused()
        compose.onNodeWithText("Send code").assertIsNotEnabled()
        field.performTextInput("fern")
        field.performImeAction()
        field.performTextInput("@b.example ")
        compose.onNodeWithText("Send code").assertIsEnabled().performClick()
        assertEquals(listOf("send fern@b.example"), asked)
    }

    @Test
    fun `a code pasted as the email writes it is six digits`() {
        state = EmailSignInState(sentTo = "a@b.example")
        show()
        compose.onNodeWithText("Sign in").assertIsNotEnabled()
        field.performTextInput("Code: 123 456.")
        field.assertTextContains("123 456")
        field.performImeAction()
        assertEquals(listOf("code 123456"), asked)
    }

    @Test
    fun `starting over keeps the address typed`() {
        show()
        field.performTextInput("a@b.example")
        state = EmailSignInState(sentTo = "a@b.example")
        compose.onNodeWithText("Check your email").assertExists()
        state = EmailSignInState()
        field.assertTextContains("a@b.example")
    }
}

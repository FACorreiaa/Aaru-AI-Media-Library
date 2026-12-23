package app.aaru.feature.welcome

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.design.AaruTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each state at the widths, looks and text sizes it has to hold: `src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, screen: @Composable () -> Unit) {
        compose.setContent { AaruTheme(content = screen) }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun welcome(name: String, ended: Boolean = false) =
        capture("welcome-$name") { WelcomeScreen(ended, {}, {}) }

    private fun email(name: String, state: EmailSignInState) =
        capture("email-$name") { EmailSignInScreen(state, {}, {}, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light`() = welcome("phone-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, the session was ended`() = welcome("phone-dark-ended", ended = true)

    @Test
    @Config(qualifiers = "w360dp-h640dp-notnight-xhdpi")
    fun `small phone`() = welcome("small-phone")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi", fontScale = 2f)
    fun `phone, text at 200 percent`() = welcome("phone-large-text")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `tablet, dark`() = welcome("tablet-dark")

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-notnight-420dpi")
    fun `phone on its side`() = welcome("phone-landscape")

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-notnight-420dpi", fontScale = 2f)
    fun `phone on its side, text at 200 percent`() = welcome("phone-landscape-large-text", ended = true)

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `the address`() = email("address", EmailSignInState())

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `a refused code`() = email(
        "code-refused-dark",
        EmailSignInState("you@example.com", problem = SignInProblem.Refused(WRONG_CODE))
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi", fontScale = 2f)
    fun `offline, text at 200 percent`() =
        email("code-offline-large-text", EmailSignInState("you@example.com", problem = SignInProblem.Offline))

    private companion object {
        const val WRONG_CODE = "This code is wrong, expired, or already used."
    }
}

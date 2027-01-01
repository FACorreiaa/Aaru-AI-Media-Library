package app.aaru.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.aaru.design.AaruTheme
import app.aaru.design.AccountDoor
import app.aaru.design.LocalAccountDoor
import app.aaru.design.LocalAskAaru
import app.aaru.design.TabBar
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The shell at each width and look it has to hold, with the top every tab has: `src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AaruShellScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String) {
        compose.setContent {
            AaruTheme {
                CompositionLocalProvider(LocalAskAaru provides {}, LocalAccountDoor provides AccountDoor()) {
                    AaruShell(onSearch = {}, home = { TabBar("Tonight", "home") })
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/shell-$name.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light`() = capture("phone-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark`() = capture("phone-dark")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi", fontScale = 2f)
    fun `phone, text at 200 percent`() = capture("phone-large-text")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light`() = capture("tablet-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `a tab opens when it is tapped`() {
        compose.setContent {
            AaruTheme {
                AaruShell(
                    onSearch = {},
                    home = { TabName(AppTab.Home) },
                    discover = { TabName(AppTab.Discover) }
                )
            }
        }
        compose.onNodeWithText("Explore").performClick()
        // Its name is now the page as well as the tab.
        compose.onAllNodesWithText("Explore").assertCountEquals(2)
    }
}

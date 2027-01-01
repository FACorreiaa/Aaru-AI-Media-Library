package app.aaru.feature.sports

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SportsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val toasts = SnackbarHostState()

    /** The page comes after an empty first frame, so that it is drawn as it is once it is open. */
    private fun capture(name: String, content: @Composable () -> Unit) {
        var opened by mutableStateOf(false)
        compose.setContent { AaruTheme { Surface { if (opened) content() } } }
        compose.waitForIdle()
        opened = true
        compose.onRoot().captureRoboImage("src/test/screenshots/sports-$name.png")
    }

    private fun sports(name: String, state: SportsState) =
        capture(name) { SportsScreen(state, toasts, SportsCallbacks()) }

    private fun event(name: String, state: EventState) = capture(name) { EventScreen(state, toasts, EventCallbacks()) }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-notnight-420dpi")
    fun `phone, light, favorites`() = sports("phone-light", sportsState(schedule(premier)))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, all`() = sports("phone-dark-all", sportsState(view = SportsView.All))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, tables`() = sports("phone-dark-tables", sportsState(view = SportsView.Tables))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, nothing followed`() = sports("phone-light-none", sportsState(schedule(), nobody))

    @Test
    @Config(qualifiers = "w360dp-h1100dp-notnight-420dpi", fontScale = 2f)
    fun `small phone, all, text at 200 percent`() = sports("phone-large-text-all", sportsState(view = SportsView.All))

    @Test
    @Config(qualifiers = "w360dp-h1100dp-night-420dpi", fontScale = 2f)
    fun `small phone, tables, text at 200 percent`() =
        sports("phone-large-text-tables", sportsState(view = SportsView.Tables))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light, tables`() = sports("tablet-light-tables", sportsState(view = SportsView.Tables))

    @Test
    @Config(qualifiers = "w411dp-h1100dp-notnight-420dpi")
    fun `phone, light, a match`() =
        event("phone-light-match", EventState(kickedOff, came(derbyDetail), came(table), showsTable = true))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, a card`() = event("phone-dark-card", EventState(kickedOff, came(cardDetail)))

    @Test
    @Config(qualifiers = "w360dp-h1400dp-notnight-420dpi", fontScale = 2f)
    fun `small phone, a match, text at 200 percent`() =
        event("phone-large-text-match", EventState(kickedOff, came(derbyDetail)))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, a team`() = capture("phone-light-team") {
        EntityScreen("Arsenal", EntityState(kickedOff, came(arsenalPage)), toasts, EntityCallbacks())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, finding`() = capture("phone-dark-find") {
        FindScreen(FindState(picks = listOf(ufc, lakers, saka)), TextFieldState(), toasts, FindCallbacks())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, countries`() = capture("phone-light-countries") { CountryPicker(CountryState("PT")) { } }
}

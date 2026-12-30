package app.aaru.feature.discover

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each view at the widths, looks and text sizes it has to hold: `src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DiscoverScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(
        name: String,
        section: DiscoverSection = DiscoverSection.Today,
        state: DiscoverState = state(),
        typed: String? = null
    ) {
        compose.setContent {
            AaruTheme { Surface { DiscoverScreen(section, state, SnackbarHostState(), DiscoverCallbacks()) } }
        }
        typed?.let { compose.onNodeWithText("Filter Discover").performTextInput(it) }
        compose.onRoot().captureRoboImage("src/test/screenshots/discover-$name.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, today`() = capture("today-phone-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, today, offline`() =
        capture("today-phone-dark", state = state(today = state().today.copy(problem = CallResult.Offline)))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi", fontScale = 2f)
    fun `phone, today, text at 200 percent`() = capture("today-phone-large-text")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, filtered`() = capture("filtered-phone-light", typed = "a")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light, today`() = capture("today-tablet-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, on air`() = capture("on-air-phone-light", DiscoverSection.OnAir)

    @Test
    @Config(qualifiers = "w411dp-h1100dp-night-420dpi", fontScale = 2f)
    fun `phone, dark, on air, text at 200 percent`() = capture("on-air-phone-dark-large-text", DiscoverSection.OnAir)

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, a season`() = capture("season-phone-light", DiscoverSection.Seasons)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, a season on its way`() = capture(
        "season-phone-dark-loading",
        DiscoverSection.Seasons,
        state(seasons = seasons(Listing(loading = true)))
    )

    @Test
    @Config(qualifiers = "w360dp-h891dp-notnight-420dpi", fontScale = 2f)
    fun `small phone, a season, text at 200 percent`() = capture("season-phone-large-text", DiscoverSection.Seasons)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `tablet, dark, a season`() = capture("season-tablet-dark", DiscoverSection.Seasons)
}

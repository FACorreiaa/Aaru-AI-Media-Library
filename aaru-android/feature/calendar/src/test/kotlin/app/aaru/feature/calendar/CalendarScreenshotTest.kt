package app.aaru.feature.calendar

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.shelf.AiringSheetContent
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
class CalendarScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface { content() } } }
        compose.onRoot().captureRoboImage("src/test/screenshots/calendar-$name.png")
    }

    private fun capture(name: String, state: CalendarState) =
        capture(name) { CalendarScreen(state, SnackbarHostState(), CalendarCallbacks()) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, the week`() = capture("week-phone-light", state())

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, the week by channel, offline and filtered`() = capture(
        "week-phone-dark-channels",
        state(
            airings = loaded().copy(problem = CallResult.Offline, pendingShows = 3),
            filter = CalendarFilter(hidesWatched = true),
            byChannel = true
        )
    )

    @Test
    @Config(qualifiers = "w411dp-h1400dp-notnight-420dpi", fontScale = 2f)
    fun `phone, the week, text at 200 percent`() = capture("week-phone-large-text", state())

    @Test
    @Config(qualifiers = "w411dp-h1200dp-notnight-420dpi")
    fun `phone, light, the month`() = capture("month-phone-light", state(CalendarView.Month))

    @Test
    @Config(qualifiers = "w411dp-h1800dp-night-420dpi", fontScale = 2f)
    fun `phone, dark, the month, text at 200 percent`() =
        capture("month-phone-dark-large-text", state(CalendarView.Month))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, missed`() = capture("missed-phone-light", state(CalendarView.Missed))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light, the week`() = capture("week-tablet-light", state())

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `tablet, dark, the month`() = capture("month-tablet-dark", state(CalendarView.Month))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light, missed`() = capture("missed-tablet-light", state(CalendarView.Missed))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `nothing airs this week`() = capture("week-empty", state(airings = loaded(emptyList())))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `it did not load, text at 200 percent`() = capture("week-failed-dark-large-text", state(airings = offline))

    @Test
    @Config(qualifiers = "w411dp-h700dp-notnight-420dpi")
    fun `the filters`() = capture("filters") {
        Filters(CalendarLook(filter = CalendarFilter(kind = CalendarFilter.Kind.Shows)), CalendarCallbacks())
    }

    @Test
    @Config(qualifiers = "w411dp-h700dp-night-420dpi")
    fun `an episode up close, dark`() = capture("episode-dark") {
        AiringSheetContent(
            slowHorses.copy(episodeOverview = "A quiet morning at Slough House does not stay quiet for long."),
            now,
            pending = false,
            onMark = {},
            onShow = {}
        )
    }
}

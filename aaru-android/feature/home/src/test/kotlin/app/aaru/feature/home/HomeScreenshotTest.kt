package app.aaru.feature.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.ListSummary
import app.aaru.api.generated.models.UpNext
import app.aaru.data.CallResult
import app.aaru.data.home.HomeParts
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
class HomeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(
        name: String,
        parts: HomeParts = everything,
        to: String? = null,
        library: List<LibraryEntry> = entries,
        lists: List<ListSummary> = listOf(friday, bookClub),
        lastImport: ImportJob? = null
    ) {
        compose.setContent {
            AaruTheme {
                Surface {
                    HomeScreen(
                        homeState(parts, library, emptySet(), now, sides = Sides(lists, lastImport)),
                        SnackbarHostState(),
                        HomeCallbacks()
                    )
                }
            }
        }
        if (to != null) compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(to))
        compose.onRoot().captureRoboImage("src/test/screenshots/home-$name.png")
    }

    /** All of it at once, taller than any phone. */
    @Test
    @Config(qualifiers = "w411dp-h2900dp-notnight-420dpi")
    fun `phone, light, the whole page`() = capture("phone-light", lastImport = ratings)

    @Test
    @Config(qualifiers = "w411dp-h2900dp-night-420dpi")
    fun `phone, dark, offline, the whole page`() =
        capture("phone-dark-offline", everything.copy(problem = CallResult.Offline))

    @Test
    @Config(qualifiers = "w411dp-h4600dp-notnight-420dpi", fontScale = 2f)
    fun `phone, text at 200 percent, the whole page`() = capture("phone-large-text")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light`() = capture("tablet-light")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `tablet, dark, further down`() = capture("tablet-dark-discover", to = "In theaters")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `nothing in the library`() = capture(
        "blank",
        HomeParts(
            UpNext(emptyList(), emptyList(), LibraryCounts(0, 0, 0, 0, 0)),
            emptyList(),
            week,
            listOf(inTheaters)
        ),
        library = emptyList(),
        lists = emptyList()
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `it did not load, text at 200 percent`() =
        capture("failed-dark-large-text", HomeParts(problem = CallResult.Offline))
}

package app.aaru.feature.library

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.library.Shelf
import app.aaru.design.AaruTheme
import app.aaru.rules.MediaKind
import app.aaru.rules.NowGroup
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.ZonedDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each state at the widths, looks and text sizes it has to hold: `src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, screen: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface(content = screen) } }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun library(
        name: String,
        shelf: Shelf = Shelf(everything),
        filter: LibraryFilter = LibraryFilter(),
        rows: Boolean = false
    ) = capture("library-$name") {
        val state = libraryState(shelf, filter, rows, emptySet())
        LibraryScreen(state, TextFieldState(filter.words), SnackbarHostState(), LibraryCallbacks())
    }

    private fun watching(name: String, rows: Boolean = false) = capture("now-$name") {
        NowGroupScreen(
            NowVisit(NowGroup.Watching, atBacklog = false),
            NowGroupState(everything, mapOf(severance.id to severanceFacts), rows),
            SnackbarHostState(),
            NowGroupCallbacks(),
            now = ZonedDateTime.parse("2026-12-24T20:00:00-05:00[America/New_York]")
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light`() = library("phone-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, offline`() = library("phone-dark-offline", Shelf(everything, problem = CallResult.Offline))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi", fontScale = 2f)
    fun `phone, text at 200 percent`() = library("phone-large-text")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `the posters`() = library("phone-posters", filter = LibraryFilter(status = LibraryStatus.finished))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `posters, text at 200 percent`() =
        library("phone-posters-large-text", filter = LibraryFilter(status = LibraryStatus.finished))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `rows, narrowed by words`() = library("phone-rows", filter = LibraryFilter(words = "d"), rows = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light`() = library("tablet-light")

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-night-420dpi")
    fun `phone on its side`() = library("phone-landscape")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `nothing in the library`() = library("empty", Shelf(synced = true))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `it did not load, text at 200 percent`() =
        library("failed-dark-large-text", Shelf(problem = CallResult.Offline))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `nothing matches`() = library("no-match", filter = LibraryFilter(MediaKind.Film, words = "zz"))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `what can be done with a title`() =
        capture("title-sheet") { TitleSheetContent(ShelfTitle(severance, MediaKind.Show), false, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `the Watching page`() = watching("watching-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `the Watching page, rows`() = watching("watching-rows-dark", rows = true)

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi", fontScale = 2f)
    fun `the Watching page, text at 200 percent`() = watching("watching-large-text")
}

package app.aaru.feature.title

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each kind and state at the widths, looks and text sizes it has to hold: `src/test/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TitleScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val show = room(severance, severanceTitle).copy(places = places)

    private fun capture(name: String, scrollTo: String? = null, screen: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface(content = screen) } }
        if (scrollTo != null) {
            compose.onAllNodes(hasScrollToNodeAction()).onFirst()
                .performScrollToNode(hasText(scrollTo) or hasContentDescription(scrollTo))
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/title-$name.png")
    }

    private fun page(name: String, content: TitleContent, scrollTo: String? = null) =
        capture(name, scrollTo) { TitleScreen(content, SnackbarHostState(), TitleCallbacks()) }

    @Test
    @Config(qualifiers = PHONE)
    fun `a show`() = page("show-light", show)

    @Test
    @Config(qualifiers = PHONE)
    fun `its seasons`() = page("seasons-light", show, "Season 2, Episode 6, Part 6")

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `its seasons, dark`() = page("seasons-dark", show, "Season 2, Episode 6, Part 6")

    @Test
    @Config(qualifiers = PHONE_DARK, fontScale = 2f)
    fun `its seasons, text at 200 percent`() = page("seasons-dark-large-text", show, "3. Part 3")

    @Test
    @Config(qualifiers = PHONE, fontScale = 2f)
    fun `a show, text at 200 percent`() = page("show-large-text", show)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `a show on a tablet`() = page("show-tablet", show)

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-night-420dpi")
    fun `a show on a phone on its side`() = page("show-landscape", show)

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `a rewatch`() = page("rewatch-dark", room(dark, darkTitle), "Remove: Rewatch 1")

    @Test
    @Config(qualifiers = PHONE)
    fun `a book`() = page("book-light", room(dune))

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `a manga`() = page("manga-dark", room(berserk))

    @Test
    @Config(qualifiers = PHONE)
    fun `a film, not rated`() = page("film-light", room(arrival).copy(places = places))

    @Test
    @Config(qualifiers = PHONE)
    fun `an album`() = page("album-light", room(album, albumTitle))

    @Test
    @Config(qualifiers = PHONE)
    fun `its tracks`() = page("album-tracks", room(album, albumTitle), "3 tracks, 9 minutes")

    @Test
    @Config(qualifiers = PHONE)
    fun offline() =
        page("offline", room(severance, null).copy(failed = CallResult.Offline, behind = CallResult.Offline))

    @Test
    @Config(qualifiers = PHONE)
    fun `no longer in the library`() = page("gone", TitleContent.Gone)

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `an episode`() = capture("episode-dark") {
        EpisodeSheetContent(show, checkNotNull(severanceTitle.seasons)[1].episodes[3], {}, {})
    }

    private companion object {
        const val PHONE = "w411dp-h891dp-notnight-420dpi"
        const val PHONE_DARK = "w411dp-h891dp-night-420dpi"
    }
}

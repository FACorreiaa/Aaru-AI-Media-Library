package app.aaru.feature.discover

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import app.aaru.design.AaruTheme
import app.aaru.rules.MediaKind
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ListensScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /** The page comes after an empty first frame, as in [ConcertsScreenshotTest]. */
    private fun capture(name: String, state: ListensState = listened(), top: Boolean = false) {
        var opened by mutableStateOf(false)
        val music = MusicViews(MusicView.Listens, onSelect = {}, concerts = {}) {
            ListensPane(state, listenedLibrary, listenedNow, ListensCallbacks())
        }
        compose.setContent {
            AaruTheme {
                Surface {
                    if (opened) {
                        KindScreen(page(MediaKind.Music), SnackbarHostState(), KindCallbacks(), music = music)
                    }
                }
            }
        }
        compose.waitForIdle()
        opened = true
        // Not by touch, whose mark fades at its own pace and is at times still in the picture.
        if (top) compose.onNodeWithText("Top").performSemanticsAction(SemanticsActions.OnClick)
        compose.onRoot().captureRoboImage("src/test/screenshots/listens-$name.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, recent`() = capture("phone-light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, top`() = capture("phone-dark-top", top = true)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, nothing yet`() = capture("phone-dark-none", listened(emptyList()))

    @Test
    @Config(qualifiers = "w360dp-h1400dp-notnight-420dpi", fontScale = 2f)
    fun `small phone, recent, text at 200 percent`() = capture("phone-large-text")

    @Test
    @Config(qualifiers = "w360dp-h1100dp-night-420dpi", fontScale = 2f)
    fun `small phone, top, text at 200 percent`() = capture("phone-large-text-top", top = true)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light`() = capture("tablet-light")
}

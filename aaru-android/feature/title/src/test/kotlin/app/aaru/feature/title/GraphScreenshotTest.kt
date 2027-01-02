package app.aaru.feature.title

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.data.CallResult
import app.aaru.design.AaruSpace
import app.aaru.design.AaruTheme
import app.aaru.design.LocalAskAaru
import app.aaru.rules.related
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GraphScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, screen: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface(content = screen) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/graph-$name.png")
    }

    private fun graph(name: String, state: GraphState = drawn) =
        capture(name) { GraphScreen(state, planning = false, SnackbarHostState(), GraphCallbacks()) }

    private fun related(name: String, related: Related) = capture(name) {
        CompositionLocalProvider(LocalAskAaru provides {}) {
            RelatedPanel(related, RelatedCallbacks(), Modifier.padding(AaruSpace.large))
        }
    }

    private val titles = Related.Titles(duneGraph.related(), duneGraph.startHere, "Dune: Part One", duneTitle)

    @Test
    @Config(qualifiers = PHONE)
    fun `a title's graph`() = graph("phone-light")

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `a title's graph, dark`() = graph("phone-dark")

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `a title's graph, small phone, text at 200 percent`() = graph("small-dark-large-text")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `a list's graph on a tablet`() = graph(
        "list-tablet",
        drawn.copy(asked = Asked(GraphOf.List(duneTitle)), graph = duneGraph.copy(storyOrderAvailable = false))
    )

    @Test
    @Config(qualifiers = PHONE)
    fun `still being found, and the last read failed`() =
        graph("partial-offline", drawn.copy(graph = duneGraph.copy(partial = true), problem = CallResult.Offline))

    @Test
    @Config(qualifiers = PHONE)
    fun `the related titles`() = related("related-light", titles)

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `the related titles, small phone, text at 200 percent`() = related("related-small-dark-large-text", titles)

    @Test
    @Config(qualifiers = PHONE)
    fun `the related titles did not load`() = related("related-failed", Related.Failed(loading = false))

    private companion object {
        const val PHONE = "w411dp-h891dp-notnight-420dpi"
        const val PHONE_DARK = "w411dp-h891dp-night-420dpi"
        const val SMALL_DARK = "w360dp-h640dp-night-320dpi"
    }
}

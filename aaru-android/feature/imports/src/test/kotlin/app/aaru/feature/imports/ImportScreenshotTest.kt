package app.aaru.feature.imports

import android.view.View
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import app.aaru.api.generated.models.ImportDetail
import app.aaru.api.generated.models.TraktConnection
import app.aaru.data.CallResult
import app.aaru.data.imports.ImportsIndex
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
class ImportScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun capture(name: String, to: String? = null, screen: @Composable () -> Unit) {
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            AaruTheme { Surface(content = screen) }
        }
        if (to != null) compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(to))
        compose.runOnIdle { view.invalidate() }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val all = ImportsState(
        ImportsIndex(listOf(running, planned, imported, failed)),
        TraktConnection(true, "ann")
    )

    private fun imports(name: String, state: ImportsState = all, to: String? = null) =
        capture("imports-$name", to) { ImportsScreen(state, SnackbarHostState(), ImportsCallbacks()) }

    private fun import(name: String, detail: ImportDetail?, problem: CallResult.Failure? = null, to: String? = null) =
        capture("import-$name", to) {
            ImportScreen(ImportState(detail, problem), SnackbarHostState(), ImportCallbacks())
        }

    /** All of it at once, taller than any phone. */
    @Test
    @Config(qualifiers = "w411dp-h2900dp-notnight-420dpi")
    fun `every source, light`() = imports("light")

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `every source, dark, text at 200 percent`() = imports("dark-large-text")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `every source on a tablet`() = imports("tablet-dark", ImportsState(ImportsIndex(emptyList())))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `at work, light`() = import("working-light", ImportDetail(running, emptyList()))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `at work, dark, text at 200 percent`() = import("working-dark-large-text", ImportDetail(queued, emptyList()))

    @Test
    @Config(qualifiers = "w411dp-h1100dp-notnight-420dpi")
    fun `the plan, light`() = import("plan-light", plan)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `the plan's rows, dark, text at 200 percent`() =
        import("plan-dark-large-text", plan, to = "Will be filled in (1)")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `the result on a tablet`() = import("result-tablet-light", plan.copy(job = imported))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `listens, dark`() = import("listens-dark", ImportDetail(listens, emptyList()))

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `it could not be reached`() = import("offline", null, CallResult.Offline)

    private val shows = TextFieldState("Severance\nThe Bear")

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `CAT, light`() = capture("cat-light") { CatScreen(null, SnackbarHostState(), CatCallbacks(), shows = shows) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `CAT, dark, text at 200 percent`() =
        capture("cat-dark-large-text") { CatScreen(CatWay.Shows, SnackbarHostState(), CatCallbacks(), shows = shows) }

    private fun stremio(name: String, state: StremioState) =
        capture("stremio-$name") { StremioScreen(state, SnackbarHostState(), {}, {}, {}) }

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `Stremio's code, light`() = stremio("light", StremioState(code))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `Stremio's code, dark, text at 200 percent`() = stremio("dark-large-text", StremioState(code))
}

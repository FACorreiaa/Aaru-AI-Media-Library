package app.aaru.feature.title

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.api.generated.models.TitleTree
import app.aaru.design.AaruSpace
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
class TreeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /** The panel scrolls as its page does, and comes after an empty first frame, or its picture was at times blank. */
    private fun capture(name: String, content: @Composable () -> Unit) {
        var opened by mutableStateOf(false)
        compose.setContent { AaruTheme { if (opened) Surface(content = content) } }
        compose.waitForIdle()
        opened = true
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/tree-$name.png")
    }

    private fun panel(name: String, tree: TitleTree = duneTree) = capture(name) {
        Box(Modifier.verticalScroll(rememberScrollState())) { TreePanel(tree, {}, Modifier.padding(AaruSpace.large)) }
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `where a film leads`() = panel("phone-light")

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `where a film leads, dark`() = panel("phone-dark")

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `where a film leads, small phone, text at 200 percent`() = panel("small-dark-large-text")

    @Test
    @Config(qualifiers = "w1280dp-h1100dp-land-notnight-mdpi")
    fun `everybody's titles on a tablet`() = panel("tablet")

    @Test
    @Config(qualifiers = PHONE)
    fun `where an album leads, with square covers`() = panel("album-light", albumTree)

    @Test
    @Config(qualifiers = PHONE)
    fun `the sheet a finish opens`() = capture("sheet-light") { TreeSheetContent("Dune: Part One", duneTree, {}) }

    private companion object {
        const val PHONE = "w411dp-h891dp-notnight-420dpi"
        const val PHONE_DARK = "w411dp-h891dp-night-420dpi"
        const val SMALL_DARK = "w360dp-h1400dp-night-320dpi"
    }
}

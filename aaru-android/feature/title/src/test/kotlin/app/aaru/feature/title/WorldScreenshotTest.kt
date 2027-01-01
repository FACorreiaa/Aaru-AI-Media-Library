package app.aaru.feature.title

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.api.generated.models.World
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
class WorldScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /** The page comes after an empty first frame, or its picture was at times blank. */
    private fun capture(name: String, content: @Composable () -> Unit) {
        var opened by mutableStateOf(false)
        compose.setContent { AaruTheme { if (opened) Surface(content = content) } }
        compose.waitForIdle()
        opened = true
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/world-$name.png")
    }

    private fun map(name: String, world: World) =
        capture(name) { WorldScreen(WorldPage(world, loading = false), SnackbarHostState(), WorldCallbacks()) }

    private fun card(name: String, world: World) {
        var picture: ImageBitmap? = null
        compose.setContent { AaruTheme { rememberWorldCard().let { draw -> picture = draw(world) } } }
        compose.waitForIdle()
        checkNotNull(picture).asAndroidBitmap().captureRoboImage("src/test/screenshots/world-$name.png")
    }

    @Test
    @Config(qualifiers = TALL)
    fun `a World on a phone`() = map("map-light", duneWorld)

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `a World on a phone, dark`() = map("map-dark", duneWorld)

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `a World on a small phone, text at 200 percent`() = map("map-small-dark-large-text", duneWorld)

    @Test
    @Config(qualifiers = TABLET)
    fun `a World of every kind on a tablet`() = map("map-tablet", largeWorld)

    @Test
    @Config(qualifiers = PHONE)
    fun `the strip on a title's page`() =
        capture("strip-light") { WorldStrip(duneWorld, {}, Modifier.padding(AaruSpace.large)) }

    @Test
    @Config(qualifiers = PHONE)
    fun `the user's Worlds`() =
        capture("list-light") { WorldsScreen(WorldsPage(myWorlds, loading = false), {}, {}, {}) }

    @Test
    @Config(qualifiers = PHONE)
    fun `the picture to share`() = card("card-light", duneWorld)

    @Test
    @Config(qualifiers = SMALL_DARK, fontScale = 2f)
    fun `the picture of a World of every kind is as large on any phone`() = card("card-dark-six-kinds", largeWorld)

    private companion object {
        const val PHONE = "w411dp-h891dp-notnight-420dpi"
        const val PHONE_DARK = "w411dp-h891dp-night-420dpi"
        const val SMALL_DARK = "w360dp-h640dp-night-320dpi"
        const val TABLET = "w1280dp-h1800dp-notnight-mdpi"

        /** As high as the whole page, its foot included. */
        const val TALL = "w411dp-h1500dp-notnight-420dpi"
    }
}

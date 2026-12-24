package app.aaru.feature.title

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.MediaKind
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
class CatalogScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val show = CatalogPage(severanceHit, MediaKind.Show, severanceTitle)

    private fun show(page: CatalogPage, on: CatalogCallbacks = CatalogCallbacks()) =
        compose.setContent { AaruTheme { CatalogScreen(page, SnackbarHostState(), on) } }

    private fun capture(name: String, page: CatalogPage) {
        show(page)
        compose.onRoot().captureRoboImage("src/test/screenshots/catalog-$name.png")
    }

    @Test
    fun `one tap plans it, and the menu has every status but dropped`() {
        val added = mutableListOf<LibraryStatus>()
        show(show, CatalogCallbacks(onAdd = { added += it }))
        compose.onNodeWithText("2 seasons · 15 episodes").assertExists()
        compose.onNodeWithContentDescription("Add: Plan to watch").performClick()
        compose.onNodeWithText("Another status").performClick()
        compose.onNodeWithText("Dropped").assertDoesNotExist()
        compose.onNodeWithText("Watched").performClick()
        assertEquals(listOf(LibraryStatus.wishlist, LibraryStatus.finished), added)
    }

    @Test
    fun `nothing more is added while one is on its way`() {
        show(show.copy(adding = true))
        compose.onNodeWithContentDescription("Add: Plan to watch").assertIsNotEnabled()
        compose.onNodeWithText("Another status").assertIsNotEnabled()
    }

    @Test
    fun `a show, light`() = capture("show-light", show)

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `a show, dark, text at 200 percent`() = capture("show-dark-large-text", show)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `a show on a tablet`() = capture("show-tablet-dark", show)

    @Test
    fun `an album`() = capture("album-light", CatalogPage(albumHit, MediaKind.Music, albumTitle))

    @Test
    fun `it did not load`() = capture("offline", CatalogPage(manga, MediaKind.Manga, failed = CallResult.Offline))
}

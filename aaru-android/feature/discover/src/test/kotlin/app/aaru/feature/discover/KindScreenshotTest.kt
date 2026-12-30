package app.aaru.feature.discover

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.MediaKind
import app.aaru.shelf.CaptureCallbacks
import app.aaru.shelf.CaptureComposer
import app.aaru.shelf.CaptureState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KindScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val none = emptyList<LibraryEntry>()

    @Composable
    private fun Composer() = CaptureComposer(TextFieldState(), CaptureState(), CaptureCallbacks(), booksOnly = true)

    private fun capture(name: String, content: @Composable () -> Unit) {
        compose.setContent { AaruTheme { Surface { content() } } }
        compose.onRoot().captureRoboImage("src/test/screenshots/kind-$name.png")
    }

    private fun capture(name: String, state: KindState) =
        capture(name) { KindScreen(state, SnackbarHostState(), KindCallbacks(), composer = { Composer() }) }

    @Test
    @Config(qualifiers = "w411dp-h2000dp-notnight-420dpi")
    fun `phone, light, the whole page of books`() =
        capture("books-phone-light", page(MediaKind.Book, waiting = listOf(waits(1))))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, no book yet`() = capture("books-phone-dark-empty", page(MediaKind.Book, none))

    @Test
    @Config(qualifiers = "w360dp-h1400dp-notnight-420dpi", fontScale = 2f)
    fun `small phone, books, text at 200 percent`() = capture("books-phone-large-text", page(MediaKind.Book))

    @Test
    @Config(qualifiers = "w360dp-h1400dp-night-420dpi", fontScale = 2f)
    fun `small phone, no book yet, text at 200 percent`() =
        capture("books-phone-large-text-empty", page(MediaKind.Book, none))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light, books`() = capture("books-tablet-light", page(MediaKind.Book))

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, music, offline`() = capture(
        "music-phone-dark-offline",
        page(MediaKind.Music).run { copy(rows = rows.copy(problem = CallResult.Offline)) }
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, manga without any, and rows that did not load`() = capture(
        "manga-phone-light-failed",
        page(MediaKind.Manga, none, RowsState(null, loading = false, CallResult.Offline))
    )

    @Test
    @Config(qualifiers = "w360dp-h640dp-notnight-420dpi")
    fun `the import box in its sheet`() = capture("books-import-light") { ImportBooks({}) { Composer() } }
}

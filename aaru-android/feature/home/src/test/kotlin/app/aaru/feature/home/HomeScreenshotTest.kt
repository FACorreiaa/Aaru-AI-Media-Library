package app.aaru.feature.home

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.UpNext
import app.aaru.data.CallResult
import app.aaru.data.home.HomeParts
import app.aaru.design.AaruTheme
import app.aaru.shelf.AiSharingAsk
import app.aaru.shelf.CaptureCallbacks
import app.aaru.shelf.CaptureComposer
import app.aaru.shelf.CaptureProblem
import app.aaru.shelf.CaptureState
import app.aaru.shelf.SharingAsk
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.ByteArrayOutputStream
import java.util.UUID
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
        parts: HomeParts = onPhone,
        to: String? = null,
        library: List<LibraryEntry> = phoneShelf,
        sides: Sides = Sides(listOf(friday, bookClub)),
        composer: CaptureState = CaptureState()
    ) {
        compose.setContent {
            AaruTheme {
                Surface {
                    HomeScreen(
                        homeState(parts, library, emptySet(), now, sides = sides),
                        SnackbarHostState(),
                        HomeCallbacks()
                    ) { CaptureComposer(TextFieldState(), composer, CaptureCallbacks()) }
                }
            }
        }
        if (to != null) compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(to))
        compose.onRoot().captureRoboImage("src/test/screenshots/home-$name.png")
    }

    private fun wide(name: String, to: String? = null, sides: Sides = Sides(listOf(friday, bookClub))) =
        capture(name, everything, to, entries, sides)

    /** All of it at once, taller than any phone. */
    @Test
    @Config(qualifiers = "w411dp-h2000dp-notnight-420dpi")
    fun `phone, light, the whole page`() = capture(
        "phone-light",
        sides = Sides(listOf(friday, bookClub), ratings, listOf(found, capture(ImportJob.State.running)))
    )

    @Test
    @Config(qualifiers = "w411dp-h1760dp-night-420dpi")
    fun `phone, dark, offline, the whole page`() =
        capture("phone-dark-offline", onPhone.copy(problem = CallResult.Offline))

    @Test
    @Config(qualifiers = "w411dp-h3000dp-notnight-420dpi", fontScale = 2f)
    fun `phone, text at 200 percent, the whole page`() =
        capture("phone-large-text", sides = Sides(listOf(friday, bookClub), waiting = listOf(found)))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-notnight-mdpi")
    fun `tablet, light`() = wide("tablet-light")

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `tablet, dark, further down`() = wide("tablet-dark-discover", to = "In theaters")

    @Test
    @Config(qualifiers = "w900dp-h3300dp-notnight-mdpi")
    fun `tablet, upright, the whole page`() =
        wide("tablet-whole", sides = Sides(listOf(friday, bookClub), ratings, listOf(found)))

    @Test
    @Config(qualifiers = "w800dp-h4200dp-night-mdpi", fontScale = 2f)
    fun `tablet, text at 200 percent, the whole page`() =
        wide("tablet-large-text", sides = Sides(listOf(friday, bookClub), ratings))

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-notnight-420dpi")
    fun `a phone on its side is still a phone`() = capture("phone-sideways")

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
        sides = Sides()
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `pictures to send, and one that was too long`() =
        capture("capture-dark", composer = CaptureState(List(2) { jpeg }, problem = CaptureProblem.TooLong))

    @Test
    @Config(qualifiers = "w411dp-h1100dp-night-420dpi")
    fun `agents' requests, one waiting, one sent, one applied and one too late, dark`() = requests("dark")

    @Test
    @Config(qualifiers = "w411dp-h2300dp-notnight-420dpi", fontScale = 2f)
    fun `agents' requests, text at 200 percent`() = requests("large-text")

    private fun requests(name: String) {
        val all = listOf(catchUp, removal, catchUp.ended(Status.applied), removal.ended(Status.stale))
            .mapIndexed { at, plan -> plan.copy(id = UUID(9, at.toLong())) }
        compose.setContent {
            AaruTheme {
                Surface { WaitingForYou(emptyList(), RequestsState(all, setOf(all[1].id)), HomePlaces(), { _, _ -> }) }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/requests-$name.png")
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `the question in place, dark`() = question("dark")

    @Test
    @Config(qualifiers = "w411dp-h2100dp-notnight-420dpi", fontScale = 2f)
    fun `the question in place, text at 200 percent`() = question("large-text")

    private fun question(name: String) {
        compose.setContent { AaruTheme { Surface { AiSharingAsk(SharingAsk(), {}, {}) } } }
        compose.onRoot().captureRoboImage("src/test/screenshots/sharing-ask-$name.png")
    }

    private val jpeg = ByteArrayOutputStream().also {
        val picture = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
        picture.eraseColor(Color.rgb(90, 130, 170))
        picture.compress(Bitmap.CompressFormat.JPEG, 90, it)
    }.toByteArray()

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi", fontScale = 2f)
    fun `it did not load, text at 200 percent`() =
        capture("failed-dark-large-text", HomeParts(problem = CallResult.Offline))
}

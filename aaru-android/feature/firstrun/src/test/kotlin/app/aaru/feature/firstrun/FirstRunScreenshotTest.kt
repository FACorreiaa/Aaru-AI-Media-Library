package app.aaru.feature.firstrun

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Step
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w411dp-h891dp-notnight-420dpi"
private const val PHONE_DARK = "w411dp-h891dp-night-420dpi"
private const val TABLET = "w1280dp-h800dp-land-notnight-mdpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class FirstRunScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /** The page comes after an empty first frame, as in the other pictures of still pages. */
    private fun capture(name: String, state: FirstRunState, found: Found = Found.Nothing) {
        var opened by mutableStateOf(false)
        compose.setContent {
            AaruTheme {
                if (opened) {
                    FirstRunScreen(state, FirstRunCallbacks(), history = {}) { kind, wide ->
                        PickerScreen(kind, state, TextFieldState(), found, wide, FirstRunCallbacks())
                    }
                }
            }
        }
        compose.waitForIdle()
        opened = true
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val kinds = FirstRunState(kinds = setOf(Kind.Film, Kind.Book))

    private val saved = listOf(dune, arrival, hit("Heat", year = 1995))
        .map { Pick(it, Kind.Film, LibraryStatus.finished, it.serverId) } +
        Pick(severance, Kind.Show, LibraryStatus.finished, severance.serverId)

    private val picker = FirstRunState(
        screen = Screen.Of(Step.Pick(Kind.Film)),
        kinds = setOf(Kind.Film),
        picks = listOf(
            Pick(dune, Kind.Film, LibraryStatus.finished),
            Pick(hit("Heat", year = 1995), Kind.Film, LibraryStatus.wishlist)
        ),
        rows = mapOf(
            Kind.Film to Rows.Loaded(
                listOf(
                    row("Popular", arrival.copy(libraryItemId = "there"), dune, partTwo, hit("Alien", year = 1979)),
                    row("Well loved", hit("Heat", year = 1995), hit("Ran", year = 1985), note = "The highest rated.")
                )
            )
        )
    )

    private val favorites = FirstRunState(
        screen = Screen.Of(Step.Favorites),
        kinds = setOf(Kind.Film, Kind.Show),
        picks = saved,
        stars = mapOf(Kind.Film to listOf(saved[1].key, saved[0].key))
    )

    private val related = FirstRunState(
        screen = Screen.Of(Step.Related),
        kinds = setOf(Kind.Film),
        picks = saved,
        related = listOf(
            related(partTwo, dune),
            related(messiah, dune),
            related(hit("Heat 2", MediaType.book), saved[2].hit)
        )
    ).toggledRelated(messiah)

    private val sharing = FirstRunState(Screen.AiSharing, asksSharing = true)

    @Test
    fun `kinds, light`() = capture("first-kinds-light", kinds)

    @Test
    @Config(qualifiers = PHONE_DARK, fontScale = 2f)
    fun `kinds, dark, text at 200 percent`() = capture("first-kinds-dark-large-text", kinds)

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `kinds with an import that waits, dark`() =
        capture("first-kinds-import-dark", kinds.copy(imports = listOf(job(State.planned))))

    @Test
    @Config(qualifiers = TABLET)
    fun `kinds on a tablet`() = capture("first-kinds-tablet", kinds)

    @Test
    fun `a picker, light`() = capture("first-picker-light", picker)

    @Test
    @Config(qualifiers = PHONE_DARK, fontScale = 2f)
    fun `a picker, dark, text at 200 percent`() =
        capture("first-picker-dark-large-text", picker.copy(problem = Problem.PicksNotSaved(CallResult.Offline)))

    @Test
    @Config(qualifiers = TABLET)
    fun `a picker on a tablet`() = capture("first-picker-tablet", picker)

    @Test
    fun `a picker's search`() = capture(
        "first-picker-search",
        picker,
        Found.Titles("dune", listOf(dune, partTwo, hit("Jodorowsky's Dune", year = 2013)))
    )

    @Test
    @Config(qualifiers = PHONE_DARK)
    fun `a picker without rows`() = capture(
        "first-picker-failed",
        picker.copy(picks = emptyList(), rows = mapOf(Kind.Film to Rows.Failed(CallResult.Offline)))
    )

    @Test
    fun `favorites, light`() = capture("first-favorites-light", favorites)

    @Test
    @Config(qualifiers = PHONE_DARK, fontScale = 2f)
    fun `favorites, dark, text at 200 percent`() = capture("first-favorites-dark-large-text", favorites)

    @Test
    @Config(qualifiers = TABLET)
    fun `favorites on a tablet`() = capture("first-favorites-tablet", favorites)

    @Test
    fun `related, light`() = capture("first-related-light", related)

    @Test
    @Config(qualifiers = PHONE_DARK, fontScale = 2f)
    fun `related, dark, text at 200 percent`() = capture("first-related-dark-large-text", related)

    @Test
    fun `AI sharing, light`() = capture("first-sharing-light", sharing)

    @Test
    @Config(qualifiers = PHONE_DARK, fontScale = 2f)
    fun `AI sharing, dark, text at 200 percent`() =
        capture("first-sharing-dark-large-text", sharing.copy(problem = Problem.AnswerNotSaved(CallResult.Offline)))

    @Test
    @Config(qualifiers = TABLET)
    fun `AI sharing on a tablet`() = capture("first-sharing-tablet", sharing)
}

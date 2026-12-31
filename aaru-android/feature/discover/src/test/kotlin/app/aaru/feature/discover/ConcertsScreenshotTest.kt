package app.aaru.feature.discover

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.aaru.design.AaruTheme
import app.aaru.rules.ConcertArtist
import app.aaru.rules.ConcertSearch
import app.aaru.rules.MediaKind
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConcertsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /** The page comes after an empty first frame. With nothing on it that moves, it was at times a blank picture. */
    private fun capture(name: String, content: @Composable () -> Unit) {
        var opened by mutableStateOf(false)
        compose.setContent { AaruTheme { Surface { if (opened) content() } } }
        compose.waitForIdle()
        opened = true
        compose.onRoot().captureRoboImage("src/test/screenshots/concerts-$name.png")
    }

    private fun capture(name: String, state: ConcertsState, words: String = "") = capture(name) {
        val music = MusicViews(
            MusicView.Concerts,
            onSelect = {},
            concerts = { ConcertsPane(state, TextFieldState(words), LocalDate.of(2026, 10, 1), ConcertCallbacks()) },
            listens = {}
        )
        KindScreen(page(MediaKind.Music), SnackbarHostState(), KindCallbacks(), music = music)
    }

    @Test
    @Config(qualifiers = "w411dp-h1100dp-notnight-420dpi")
    fun `phone, light, around the city`() = capture("phone-light", concerts())

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, no city yet`() = capture(
        "phone-dark-no-place",
        concerts(ConcertList.NoPlace).copy(place = null, artists = ArtistsState(tours.copy(items = emptyList())))
    )

    @Test
    @Config(qualifiers = "w360dp-h1800dp-notnight-420dpi", fontScale = 2f)
    fun `small phone, text at 200 percent`() = capture("phone-large-text", concerts())

    @Test
    @Config(qualifiers = "w411dp-h891dp-night-420dpi")
    fun `phone, dark, which artist`() =
        capture("phone-dark-picks", concerts().copy(picks = Picks("lorde", performers)), "lorde")

    @Test
    @Config(qualifiers = "w411dp-h1100dp-notnight-420dpi")
    fun `phone, light, an artist who is nowhere near`() = capture(
        "phone-light-artist-none",
        concerts(ConcertList.Listed(emptyList())).copy(search = ConcertSearch(artist = ConcertArtist("Lorde", "K1"))),
        "Lorde"
    )

    @Test
    @Config(qualifiers = "w411dp-h891dp-notnight-420dpi")
    fun `phone, light, loading`() =
        capture("phone-light-loading", concerts(ConcertList.Loading).copy(artists = ArtistsState()))

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-night-mdpi")
    fun `tablet, dark`() = capture("tablet-dark", concerts())

    @Test
    @Config(qualifiers = "w360dp-h500dp-notnight-420dpi")
    fun `the city in its sheet`() = capture("place-light") {
        PlacePicker(PlacesState(saved = lisboa), TextFieldState(), {}) {}
    }

    @Test
    @Config(qualifiers = "w360dp-h500dp-night-420dpi", fontScale = 2f)
    fun `cities that match, text at 200 percent`() = capture("place-dark-large-text") {
        PlacePicker(PlacesState(saved = lisboa, found = listOf(lisboa, porto)), TextFieldState("Lis"), {}) {}
    }
}

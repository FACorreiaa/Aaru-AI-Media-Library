package app.aaru.feature.discover

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import app.aaru.api.generated.models.ConcertPlace
import app.aaru.design.AaruTheme
import app.aaru.rules.ConcertArtist
import app.aaru.rules.ConcertRadius
import app.aaru.rules.ConcertSearch
import app.aaru.rules.MediaKind
import java.time.LocalDate
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp-420dpi")
class ConcertsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val home = TimeZone.getDefault()
    private val did = mutableListOf<String>()
    private var shown by mutableStateOf(concerts())
    private val on = ConcertCallbacks(
        onArtists = { did += "artists" },
        near = NearCallbacks(
            onCity = { did += "city" },
            onMyLocation = { did += "locate" },
            onSavedPlace = { did += "saved place" },
            onRadius = { did += "within ${it.km}" },
            onAnywhere = { did += "anywhere $it" }
        ),
        artist = ArtistCallbacks({ did += "search" }, { did += "pick ${it.id}" }, { did += "all $it" }),
        listed = ListedCallbacks({ did += "retry" }, { did += "more" }, { did += "tickets $it" })
    )

    private fun open(state: ConcertsState = concerts()) {
        shown = state
        compose.setContent {
            AaruTheme { ConcertsPane(shown, TextFieldState(), LocalDate.of(2026, 10, 1), on) }
        }
    }

    private fun scrollTo(text: String) =
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text))

    @After
    fun backHome() = TimeZone.setDefault(home)

    @Test
    fun `a concert says its day and time at the venue wherever the phone is, and tickets open outside`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Auckland"))
        open(concerts(ConcertList.Listed(listOf(radiohead, lorde))).copy(artists = ArtistsState()))
        compose.onNodeWithContentDescription(
            "Radiohead, Monday, November 2, MEO Arena, Lisboa, 2.1 miles, 9:00\u202FPM"
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription("Lorde, Saturday, January 9, 2027, MEO Arena, Lisboa, 2.1 miles")
            .assertIsDisplayed()
        compose.onNodeWithContentDescription("Tickets for Radiohead, opens Ticketmaster").performClick()
        assertEquals(listOf("tickets https://www.ticketmaster.pt/event/E1"), did)
    }

    @Test
    @Config(qualifiers = "en-rGB-w411dp-h1600dp-420dpi")
    fun `Britain drives in miles`() {
        open(concerts(ConcertList.Listed(listOf(radiohead))).copy(artists = ArtistsState()))
        compose.onNodeWithContentDescription("2.1 miles", substring = true).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "en-rIE-w411dp-h1600dp-420dpi")
    fun `elsewhere it is kilometres`() {
        open(concerts(ConcertList.Listed(listOf(radiohead))).copy(artists = ArtistsState()))
        compose.onNodeWithContentDescription("3.4 kilometres", substring = true).assertIsDisplayed()
    }

    @Test
    fun `the user's artists come first, five of them until all are asked for`() {
        val many = (1..7).map { concert("T$it", "Artist $it", "2026-11-0$it", km = null) }
        open(concerts().copy(artists = ArtistsState(tours.copy(items = many))))
        compose.onNodeWithText("Your artists on tour").assertIsDisplayed()
        compose.onNodeWithText("Checking 3 more artists. Back within the hour.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Artist 6", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Show all 7").performClick()
        compose.onNodeWithContentDescription("Artist 7, Saturday", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Show fewer").assertIsDisplayed()
    }

    @Test
    fun `without a date by an artist it says why`() {
        fun with(matched: Int, pending: Int, silent: Boolean = false) =
            concerts().copy(artists = ArtistsState(tours.copy(emptyList(), matched, pending, silent)))
        open(with(matched = 4, pending = 0))
        compose.onNodeWithText("None of your artists has a date announced.").assertIsDisplayed()
        shown = with(matched = 0, pending = 0)
        compose.onNodeWithText("When an artist of an album in your library tours, the dates show here.")
            .assertIsDisplayed()
        shown = with(matched = 0, pending = 1)
        compose.onNodeWithText("Checking 1 artist. Back within the hour.").assertIsDisplayed()
        shown = with(matched = 4, pending = 0, silent = true)
        compose.onNodeWithText("Concert listings aren't answering right now.").assertIsDisplayed()
        shown = concerts().copy(artists = ArtistsState(failed = true))
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("artists"), did)
    }

    @Test
    fun `around the city the radius changes, the title chooses another, and more is asked for`() {
        open()
        compose.onNodeWithText("50 km").assertIsSelected()
        compose.onNodeWithText("100 km").performClick()
        compose.onNodeWithText("Near Lisboa").performClick()
        compose.onNodeWithText("Use my location").performClick()
        scrollTo("Show more")
        compose.onNodeWithText("Show more").performClick()
        assertEquals(listOf("within 100", "city", "locate", "more"), did)
    }

    @Test
    fun `around the user it says so, and leads back to the city`() {
        open(concerts().copy(search = ConcertSearch(point = here)))
        compose.onNodeWithText("Near you").assertIsDisplayed()
        compose.onNodeWithText("Use Lisboa").performClick()
        assertEquals(listOf("saved place"), did)
    }

    @Test
    fun `without a place it asks for a city or the user's own`() {
        open(concerts(ConcertList.NoPlace).copy(place = null))
        compose.onNodeWithText("Where should Aaru look?").assertIsDisplayed()
        compose.onNodeWithText("50 km").assertDoesNotExist()
        compose.onNodeWithText("Choose a city").performClick()
        compose.onNodeWithText("Use my location").performClick()
        assertEquals(listOf("city", "locate"), did)
    }

    @Test
    fun `a name is searched for only when it is submitted, and one of them is picked`() {
        open()
        compose.onNode(hasSetTextAction()).performTextInput("lorde")
        assertEquals(emptyList<String>(), did)
        compose.onNode(hasSetTextAction()).performImeAction()
        shown = concerts().copy(picks = Picks("lorde", performers))
        compose.onNodeWithText("Which one?").assertIsDisplayed()
        compose.onNodeWithText("50 km").assertDoesNotExist()
        compose.onNodeWithText("Lorde Tribute").performClick()
        compose.onNodeWithText("All events matching “lorde”").performClick()
        assertEquals(listOf("search", "pick K2", "all lorde"), did)
    }

    @Test
    fun `an artist's concerts are near or anywhere, and nothing near offers anywhere`() {
        val near = ConcertSearch(artist = ConcertArtist("Lorde", "K1"))
        open(concerts(ConcertList.Listed(emptyList())).copy(search = near))
        compose.onNodeWithText("Lorde near Lisboa").assertIsDisplayed()
        compose.onNodeWithText("No Lorde concerts within 50 km").assertIsDisplayed()
        compose.onNodeWithText("Try Anywhere").performClick()
        compose.onNodeWithText("Anywhere").performClick()
        shown = shown.copy(search = near.copy(anywhere = true))
        compose.onNodeWithText("Lorde anywhere").assertIsDisplayed()
        compose.onNodeWithText("No upcoming Lorde concerts listed").assertIsDisplayed()
        compose.onNodeWithText("50 km").assertDoesNotExist()
        assertEquals(listOf("anywhere true", "anywhere true"), did)
    }

    @Test
    fun `nothing on, a silent provider and a failure are told apart`() {
        open(concerts(ConcertList.Listed(emptyList())))
        compose.onNodeWithText("Try a wider radius.").assertIsDisplayed()
        shown = shown.copy(search = ConcertSearch(ConcertRadius.Far))
        compose.onNodeWithText("Nothing is listed yet.").assertIsDisplayed()
        shown = concerts(ConcertList.Listed(emptyList(), silent = true))
        compose.onNodeWithText("Concert listings aren't answering").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        shown = concerts(ConcertList.Failed)
        compose.onNodeWithText("Concerts could not be loaded").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry", "retry"), did)
    }

    @Test
    fun `music switches between its albums and its concerts, and has no switch without them`() {
        var views by mutableStateOf<MusicViews?>(null)
        views = MusicViews(MusicView.Albums, { did += "$it" }) { ConcertsPane(shown, TextFieldState(), today, on) }
        compose.setContent {
            AaruTheme { KindScreen(page(MediaKind.Music), SnackbarHostState(), KindCallbacks(), music = views) }
        }
        compose.onNodeWithText("In Rainbows").assertIsDisplayed()
        compose.onNodeWithText("Concerts").performClick()
        views = views?.run { MusicViews(MusicView.Concerts, onSelect, concerts) }
        compose.onNodeWithText("Your artists on tour").assertIsDisplayed()
        compose.onNodeWithText("In Rainbows").assertDoesNotExist()
        views = null
        compose.onNodeWithText("Albums").assertDoesNotExist()
        compose.onNodeWithText("In Rainbows").assertIsDisplayed()
        assertEquals(listOf("Concerts"), did)
    }

    @Test
    fun `the picker shows the city Aaru keeps, removes it, and offers those that match`() {
        val words = TextFieldState()
        var state by mutableStateOf(PlacesState(saved = lisboa))
        val chose = mutableListOf<ConcertPlace>()
        compose.setContent { AaruTheme { PlacePicker(state, words, { chose += it }) { did += "forget" } } }
        compose.onNodeWithText("Aaru keeps only the city you pick, to look for concerts around it.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Remove Lisboa").performClick()
        state = PlacesState(saved = lisboa, found = listOf(lisboa, porto))
        compose.onNodeWithText("Lisboa").assertIsSelected()
        compose.onNodeWithText("Porto").performClick()
        state = PlacesState(found = emptyList())
        compose.onNodeWithText("No city by that name").assertIsDisplayed()
        state = PlacesState(problem = PlaceProblem.NotSearched)
        compose.onNodeWithText("City search isn't answering. Try again in a moment.").assertIsDisplayed()
        assertEquals(listOf("forget") to listOf(porto), did to chose)
    }

    @Test
    fun `a row that loads says what is on its way`() {
        open(concerts(ConcertList.Loading).copy(artists = ArtistsState()))
        compose.onAllNodesWithContentDescription("Loading your artists' concerts").onFirst().assertIsDisplayed()
        compose.onNodeWithContentDescription("Loading concerts").assertIsDisplayed()
    }
}

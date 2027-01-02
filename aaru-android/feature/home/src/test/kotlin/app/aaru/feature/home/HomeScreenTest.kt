package app.aaru.feature.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.home.HomeParts
import app.aaru.data.library.NowWrite
import app.aaru.design.AaruTheme
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val on = HomeCallbacks(
        to = HomePlaces(
            onOpen = { did += "open $it" },
            onHit = { did += "hit ${it.title}" },
            onGroup = { group, kind, backlog -> did += "group $group $kind $backlog" },
            onList = { did += "list $it" },
            onImport = { did += "import $it" },
            beyond = BeyondHome(
                onLibrary = { did += "library $it" },
                onCalendar = { did += "calendar" },
                onSearch = { did += "search" }
            )
        ),
        marks = MarkCallbacks(
            onTick = { did += "tick ${it.title.title}" },
            onSeason = { did += "season ${it.next.season}" },
            onSetAside = { pick, verdict -> did += "aside ${pick.title.title} ${verdict.value}" },
            onWatched = { did += "all of ${it.title.title}" }
        ),
        onStep = { item, step -> did += "${item.entry.title.title} $step" },
        discover = DiscoverCallbacks({ card, status -> did += "add ${card.hit.title} $status" }) {
            did +=
                "list ${it.title}"
        },
        airing = AiringCallbacks(
            onOpen = { did += "airing ${it?.title?.title}" },
            onMark = { entry, watched -> did += "mark ${entry.title.title} $watched" }
        )
    )
    private val shown = mutableStateOf(state())

    private fun state(parts: HomeParts = everything, pending: Set<UUID> = emptySet()) =
        homeState(parts, entries, pending, now)

    private fun show(state: HomeState = state()) {
        shown.value = state
        compose.setContent { AaruTheme { HomeScreen(shown.value, SnackbarHostState(), on) } }
    }

    private val page get() = compose.onAllNodes(hasScrollToNodeAction()).onFirst()

    private fun scrollTo(text: String) {
        page.performScrollToNode(hasText(text))
    }

    /** From a row's heading, which may be all of it there is room for and under Search, to the row. */
    private fun further() {
        page.performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, FURTHER) }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    @Test
    @Config(qualifiers = WIDE)
    fun `Tonight is marked, opened and set aside`() {
        show()
        compose.onNodeWithText("Thursday evening · 4 in progress · 1 airing today").assertIsDisplayed()
        tap("Mark S2 · E12 watched")
        tap("Open")
        compose.onNodeWithContentDescription("More for The Wire").performClick()
        compose.onNodeWithText("Mark season 2 watched").assertDoesNotExist()
        tap("Not tonight")
        compose.onNodeWithText("Also tonight Severance · S1 · E8").performTouchInput { longClick() }
        tap("Mark season 1 watched")
        val expected = listOf("tick The Wire", "open ${wire.libraryItemId}", "aside The Wire not_tonight", "season 1")
        assertEquals(expected, did)
    }

    @Test
    @Config(qualifiers = WIDE)
    fun `a card on its way cannot be marked twice`() {
        show(state(pending = setOf(wire.libraryItemId, severance.libraryItemId)))
        compose.onNodeWithText("Mark S2 · E12 watched").assertIsNotEnabled()
        scrollTo("Continue watching")
        compose.onNodeWithContentDescription("Mark Severance S1 · E8 watched").assertIsNotEnabled()
    }

    @Test
    @Config(qualifiers = WIDE)
    fun `each row leads where it says`() {
        val many = upNext.copy(continueWatching = List(14) { bear.copy(libraryItemId = id("$it")) })
        show(state(everything.copy(upNext = many)))
        scrollTo("Continue watching")
        tap("All 14")
        scrollTo("Dropped")
        compose.onAllNodes(hasText("Resume at S3 · E2")).onFirst().performClick()
        scrollTo("Last 7 days")
        scrollTo("Finished")
        tap("Finished")
        assertEquals(
            listOf("group Watching null false", "open ${id("Lost")}", "library ${LibraryStatus.finished}"),
            did
        )
    }

    @Test
    @Config(qualifiers = WIDE)
    fun `a list opens, and the row leads to all of them`() {
        show(homeState(everything, entries, emptySet(), now, sides = Sides(listOf(friday, bookClub))))
        scrollTo("What is out there, the same for everyone.")
        tap("Friday nights")
        scrollTo("All lists")
        tap("All lists")
        assertEquals(listOf("list ${friday.id}", "list null"), did)
    }

    @Test
    @Config(qualifiers = WIDE)
    fun `the last import opens, with how far it is`() {
        show(homeState(everything, entries, emptySet(), now, sides = Sides(lastImport = ratings)))
        scrollTo("Matching titles… 41%")
        tap("ratings.csv")
        assertEquals(listOf("import ${ratings.id}"), did)
    }

    @Test
    fun `an airing opens up close, and the row leads to the calendar`() {
        show()
        scrollTo("Airing soon")
        further()
        tap("See calendar")
        tap("Slow Horses")
        shown.value = state().copy(opened = airings.first())
        compose.onNodeWithText("Not aired yet").assertIsNotEnabled()
        tap("Open show")
        val expected = listOf("calendar", "airing Slow Horses", "airing null", "open ${id("Slow Horses")}")
        assertEquals(expected, did)
    }

    @Test
    @Config(qualifiers = WIDE)
    fun `Discover opens what the library has, shows what it has not, and adds it`() {
        show(state(everything.copy(discover = listOf(inTheaters))))
        scrollTo("In theaters")
        scrollTo("The Odyssey")
        tap("The Odyssey")
        compose.onNodeWithContentDescription("Add The Odyssey: Plan to watch").performClick()
        compose.onNodeWithContentDescription("In your library").assertExists()
        assertEquals(listOf("hit The Odyssey", "add The Odyssey wishlist"), did)
    }

    @Test
    @Config(qualifiers = WIDE)
    fun `a show just moved to the front is seen, not hidden before the row`() {
        val cards = List(5) { bear.copy(libraryItemId = id("$it"), title = bear.title.copy(title = "Show $it")) }
        val parts = everything.copy(upNext = upNext.copy(continueWatching = cards), tonight = null)
        show(state(parts.copy(airing = emptyList())))
        scrollTo("Show 1")
        further()
        val back = parts.copy(
            airing = emptyList(),
            upNext = upNext.copy(
                continueWatching =
                    cards.take(1) + severance + cards.drop(1)
            )
        )
        shown.value = state(back)
        compose.onNodeWithText("Severance").assertIsDisplayed()
    }

    @Test
    fun `with nothing to go on with it leads to search and to the library`() {
        val nothing = HomeParts(upNext.copy(emptyList(), emptyList(), unfinished = null))
        show(homeState(nothing, emptyList(), emptySet(), now))
        compose.onNodeWithText("What's next?").assertIsDisplayed()
        tap("Search")
        tap("Your library")
        assertEquals(listOf("search", "library null"), did)
    }

    private fun onPhone(library: List<LibraryEntry> = phoneShelf, pending: Set<UUID> = emptySet()) =
        homeState(onPhone, library, pending, now, sides = Sides(listOf(friday), ratings))

    @Test
    fun `a phone opens on what is being watched, and leaves out what has its own page`() {
        show(onPhone())
        compose.onNodeWithText("Thursday evening · 1 airing today").assertIsDisplayed()
        compose.onNodeWithText("TV shows").assertIsDisplayed()
        compose.onNodeWithText("S1 · E8 · What’s for Dinner?").assertIsDisplayed()
        compose.onNodeWithText("S2 · E3 airs Tuesday", substring = true).assertExists()
        scrollTo("Anime")
        compose.onNodeWithText("S2 · E3 airs Jan 10").assertExists()
        scrollTo("Airing soon")
        val elsewhere = listOf(
            "Tonight",
            "Continue watching",
            "Start watching",
            "Unfinished",
            "Last 7 days",
            "Your lists",
            "Last import",
            "Explore"
        )
        elsewhere.forEach { text ->
            val found = runCatching { scrollTo(text) }
            assertTrue("$text is not on a phone's Home", found.isFailure)
        }
    }

    @Test
    fun `a row opens its title, its check marks what is next, and holding marks all of it`() {
        val rings = "The Lord of the Rings: The Rings of Power"
        show(onPhone())
        tap(rings)
        compose.onNodeWithContentDescription("Mark $rings S1 · E3 watched").performClick()
        compose.onNodeWithText("Severance").performTouchInput { longClick() }
        tap("Mark show watched")
        assertEquals(
            listOf("open ${id(rings)}", "$rings ${NowWrite.Tick(EpisodeRef(1, 3))}", "all of Severance"),
            did
        )
        compose.onNodeWithContentDescription("Mark Slow Horses", substring = true).assertDoesNotExist()
        shown.value = onPhone(pending = setOf(id(rings)))
        compose.onNodeWithContentDescription("Mark $rings S1 · E3 watched").assertIsNotEnabled()
    }

    @Test
    fun `the rest of a list and the backlog open on the Watching page`() {
        show(onPhone())
        compose.onNodeWithText("Dark").assertDoesNotExist()
        compose.onNodeWithContentDescription("All TV shows").performClick()
        scrollTo("Backlog · 1")
        tap("Backlog · 1")
        val film = phoneShelf.map { if (it.title.title == "The Bear") arrivalUnderWay else it }
        shown.value = onPhone(film)
        scrollTo("TV & films")
        tap("See all")
        compose.onNodeWithContentDescription("Mark Arrival watched").performClick()
        assertEquals(
            listOf(
                "group Watching Show false",
                "group Watching null true",
                "group Watching null false",
                "Arrival ${NowWrite.Finish}"
            ),
            did
        )
    }

    @Test
    fun `a phone with nothing to list shows what is out there, under the welcome`() {
        val parts = HomeParts(upNext.copy(continueWatching = emptyList()), discover = listOf(inTheaters))
        show(homeState(parts, emptyList(), emptySet(), now))
        compose.onNodeWithText("What's next?").assertDoesNotExist()
        scrollTo("In theaters")
        shown.value = homeState(parts, listOf(untouched), emptySet(), now)
        compose.onNodeWithText("Backlog · 1").assertExists()
        compose.onNodeWithText("In theaters").assertDoesNotExist()
    }

    private companion object {
        const val FURTHER = 500f
        const val WIDE = "w1280dp-h800dp-land-mdpi"
    }
}

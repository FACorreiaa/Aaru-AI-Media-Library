package app.aaru.feature.calendar

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import app.aaru.design.AaruTheme
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.shelf.writing
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-420dpi")
class CalendarScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<Any>()
    private var look = CalendarLook()
    private val on = CalendarCallbacks(
        to = CalendarPlaces({ did += "open $it" }, { did += "search" }),
        onRefresh = { did += "refresh" },
        onMove = { did += it },
        onLook = { change ->
            look = change(look)
            did += look
        },
        onAiring = { did += "airing ${it?.title?.title}" },
        onMark = { entry, watched -> did += "mark ${entry.title.title} $watched" }
    )
    private val shown = mutableStateOf(state())

    private fun show(state: CalendarState) {
        shown.value = state
        look = checkNotNull(state.look)
        compose.setContent { AaruTheme { CalendarScreen(shown.value, SnackbarHostState(), on) } }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun press(name: String) = compose.onNodeWithContentDescription(name).performClick()

    private fun scrollTo(text: String) {
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText(text))
    }

    @Test
    fun `a week shows its days, and one of them`() {
        show(state())
        compose.onNodeWithContentDescription("Thursday, December 24, 2026, Today, 3 episodes").assertIsSelected()
        compose.onNodeWithText("Thu, Dec 24 · Today").assertIsDisplayed()
        compose.onNodeWithContentDescription("Today").assertIsNotEnabled()
        press("Saturday, December 26, 2026, 1 episode")
        press("Next week")
        assertEquals(
            listOf(Move.Select(CalendarView.Week, today.plusDays(2)), Move.Step(CalendarView.Week, 1)),
            did
        )
    }

    @Test
    fun `a swipe goes to the next day, and a day chosen elsewhere is followed`() {
        show(state())
        compose.onNodeWithText("Thu, Dec 24 · Today").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(listOf(Move.Swipe(today.plusDays(1))), did)
        shown.value = state(place = Place(today).at(today.plusDays(2)))
        compose.onNodeWithText("Sat, Dec 26").assertIsDisplayed()
        compose.waitForIdle()
        assertEquals("following says nothing back", 1, did.size)
    }

    @Test
    fun `an episode is marked, or opened, and what has not aired is not marked`() {
        show(state(pending = setOf(frieren.writing)))
        compose.onNodeWithContentDescription("Frieren: Beyond Journey's End · S1 · E28").assertIsNotEnabled()
        press("Slow Horses · S5 · E1")
        tap("Slow Horses")
        scrollTo("The Pitt")
        compose.onNodeWithContentDescription("The Pitt · S2 · E15").assertIsOff().assertIsNotEnabled()
        shown.value = state(opened = slowHorses.copy(watched = true), airings = loaded(emptyList()))
        tap("Open show")
        assertEquals(
            listOf("mark Slow Horses true", "airing Slow Horses", "airing null", "open ${id("Slow Horses")}"),
            did
        )
    }

    @Test
    fun `a day of the month opens over it, and the agenda starts there`() {
        show(state(CalendarView.Month))
        compose.onNodeWithText("December 2026").assertIsDisplayed()
        tap("Jan")
        press("Tuesday, December 29, 2026, 2 episodes")
        assertEquals(
            listOf(
                Move.Step(CalendarView.Month, 1),
                Move.Select(CalendarView.Month, today.plusDays(5))
            ),
            did
        )
        compose.onAllNodes(hasText("The Bear")).onFirst().assertExists()
        shown.value = state(CalendarView.Month, place = Place(today.plusDays(8)).copy(month = Place(today).month))
        compose.onAllNodes(hasScrollToNodeAction()).onFirst()
            .performScrollToNode(hasText("Nothing more from your shows this month."))
    }

    @Test
    fun `what was missed is a card per show, with the length of all of it`() {
        show(state(CalendarView.Missed))
        compose.onNodeWithText("3 episodes · 2h 30m").assertIsDisplayed()
        compose.onNodeWithText("Aired Wed, Dec 9").assertIsDisplayed()
        press("Pluribus · S1 · E6")
        tap("Pluribus")
        assertEquals(listOf("mark Pluribus true", "open ${id("Pluribus")}"), did)
        shown.value = state(CalendarView.Missed, loaded(listOf(severance)))
        compose.onNodeWithText("You are all caught up").assertIsDisplayed()
    }

    @Test
    fun `the filters change what is shown, and clear without the grouping`() {
        val filter = CalendarFilter(hidesWatched = true, episodes = CalendarFilter.Episodes.Finales)
        show(state(filter = filter, byChannel = true, place = Place(today.plusDays(2))))
        compose.onNodeWithText("No episodes match these filters this day.").assertIsDisplayed()
        press("Filters")
        compose.onNodeWithText("Hide watched").assertIsOn()
        tap("Anime")
        tap("Day")
        compose.onAllNodes(hasText("Clear filters")).onLast().performClick()
        assertEquals(
            listOf(
                CalendarLook(filter = filter.copy(kind = CalendarFilter.Kind.Anime), byChannel = true),
                CalendarLook(filter = filter.copy(kind = CalendarFilter.Kind.Anime)),
                CalendarLook()
            ),
            did
        )
    }

    @Test
    fun `it says why there is nothing, and what can be done`() {
        show(state(airings = offline))
        tap("Try again")
        shown.value = state(airings = loaded(emptyList()))
        compose.onNodeWithText("Nothing from your shows airs this week").assertIsDisplayed()
        tap("Search")
        shown.value = state(airings = loaded().copy(problem = app.aaru.data.CallResult.Offline, pendingShows = 1))
        compose.onNodeWithText("Offline. Showing the calendar from the last load.").assertIsDisplayed()
        compose.onNodeWithText("Loading episodes for 1 show…").assertIsDisplayed()
        tap("Missed")
        assertEquals(listOf("refresh", "search", CalendarLook(CalendarView.Missed)), did)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-mdpi")
    fun `a wide week is seven days, and moves by one`() {
        show(state())
        compose.onNodeWithText("Pluribus").assertIsDisplayed()
        compose.onNodeWithText("Andor").assertIsDisplayed()
        press("Next day")
        shown.value = state(byChannel = true)
        compose.onNodeWithText("Apple TV+ · 3 episodes").assertIsDisplayed()
        assertEquals(listOf(Move.Days(1)), did)
    }
}

package app.aaru.feature.sports

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import app.aaru.api.generated.models.SportEntityList
import app.aaru.api.generated.models.SportScheduleGroup
import app.aaru.data.CallResult
import app.aaru.data.sports.MarksMade
import app.aaru.design.AaruTheme
import app.aaru.rules.ref
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the clock puts before it is a narrow space that does not break. */
private const val PM = "\u202fPM"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1400dp-420dpi")
class SportsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val to = SportsPlaces(
        onEvent = { did += "event $it" },
        onEntity = { whom, name -> did += "page ${whom.id} $name" },
        onFind = { did += "find" }
    )
    private val taps = SportTaps(
        onFollow = { whom, follow -> did += "follow ${whom.id} $follow" },
        onStar = { event, star -> did += "star $event $star" }
    )
    private val toasts = SnackbarHostState()
    private var shown by mutableStateOf(sportsState())

    private fun show(content: @Composable () -> Unit) = compose.setContent { AaruTheme { content() } }

    private fun open(state: SportsState) {
        shown = state
        val on = SportsCallbacks(
            to,
            taps,
            onView = { did += "$it" },
            onDay = { did += "day $it" },
            onSwiped = { did += "swiped $it" }
        )
        show { SportsScreen(shown, toasts, on) }
    }

    private fun event(state: EventState) = show {
        EventScreen(
            state,
            toasts,
            EventCallbacks(to, taps, onTable = { did += "table" }, onCountry = { did += "country" })
        )
    }

    private fun said(words: String) = compose.onNodeWithContentDescription(words)

    private fun scrollTo(what: SemanticsMatcher) =
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(what)

    @Test
    fun `a row is one sentence with the score, the clock, the favorite and the star`() {
        open(sportsState(view = SportsView.All))
        said("Arsenal 2, Chelsea 1, Live, 67′, a favorite").assertIsDisplayed().performClick()
        said("Everton 0, Leeds United 3, Today, Final").assertIsDisplayed()
        said("Brighton and Hove Albion against Wolverhampton Wanderers, Today, 8:00$PM, starred").assertIsDisplayed()
        said("Fulham against TBD, Today, Postponed").assertIsDisplayed()
        said("UFC Fight Night 263: Lopes vs Oliveira, Today, Final, Meta Apex, a favorite").assertIsDisplayed()
        assertEquals(listOf("event 902"), did)
    }

    @Test
    fun `on today each follow has its card, and can be unfollowed there`() {
        open(sportsState(schedule(premier)))
        scrollTo(hasContentDescription("More for Arsenal"))
        compose.onNodeWithText("LIVE").assertExists()
        compose.onAllNodesWithText("Last result").onFirst().assertExists()
        said("Arsenal 1, Tottenham Hotspur 1, Sat, Dec 12, Final").assertExists()
        // What is next waits while something is live.
        compose.onNodeWithText("Next").assertDoesNotExist()
        said("More for Arsenal").performClick()
        compose.onNodeWithText("Unfollow Arsenal").performClick()
        assertEquals(listOf("follow 133604 false"), did)
        shown = shown.copy(marks = MarksMade(follows = mapOf(arsenal.ref to false)))
        said("More for Arsenal").assertDoesNotExist()
        scrollTo(hasText("Fetching fixtures…"))
        scrollTo(hasText("Find leagues and teams"))
        compose.onNodeWithText("Find leagues and teams").performClick()
        assertEquals("find", did.last())
    }

    @Test
    fun `a day with nothing followed on it says so, and another day has no cards`() {
        open(sportsState(schedule()))
        compose.onNodeWithText("Nothing you follow plays today.").assertIsDisplayed()
        shown = sportsState(schedule(), day = saturday.plusDays(3))
        compose.onNodeWithText("Nothing you follow on Tuesday, December 22.").assertIsDisplayed()
        compose.onNodeWithText("Following").assertDoesNotExist()
        shown = sportsState(schedule(pending = true))
        compose.onNodeWithText("Fetching your fixtures…").assertIsDisplayed()
        shown = sportsState(schedule(unavailable = true))
        compose.onNodeWithText("Sports aren't answering right now.").assertIsDisplayed()
    }

    @Test
    fun `with nothing followed there are leagues to begin with, and a starred match still shows`() {
        open(sportsState(schedule(premier.copy(events = listOf(evening))), nobody))
        said("Brighton and Hove Albion against Wolverhampton Wanderers, Today, 8:00$PM, starred").assertIsDisplayed()
        compose.onNodeWithText("Follow a league or a team").assertIsDisplayed()
        scrollTo(hasContentDescription("Follow UFC"))
        said("Follow UFC").performClick()
        assertEquals(listOf("follow 4443 true"), did)
        shown = shown.copy(marks = MarksMade(mapOf(ufc.ref to true), following = setOf(ufc.ref)))
        said("Follow UFC").assertIsSelected().assertIsNotEnabled()
    }

    @Test
    fun `all says when there is nothing, when more is coming, and when it did not load`() {
        open(sportsState(schedule(), view = SportsView.All))
        compose.onNodeWithText("Nothing on today").assertIsDisplayed()
        shown = sportsState(schedule(fights, pending = true), view = SportsView.All)
        compose.onNodeWithText("Fetching more leagues…").assertIsDisplayed()
        shown = sportsState(schedule(unavailable = true), view = SportsView.All)
        compose.onNodeWithText("Couldn't load this day").assertIsDisplayed()
        compose.onNodeWithText("Sports aren't answering right now.").assertIsDisplayed()
        val asked = DayAsked(saturday, everything = true)
        shown = shown.copy(days = mapOf(asked to Answer(schedule(premier), false, CallResult.Offline)))
        compose.onNodeWithText("Offline. Showing the last load.").assertIsDisplayed()
        said("Arsenal 2, Chelsea 1, Live, 67′, a favorite").assertIsDisplayed()
    }

    @Test
    fun `the day is chosen from the strip, the calendar or by a swipe, and today is one tap away`() {
        open(sportsState())
        compose.onNodeWithText("Today · Sat, Dec 19").assertIsDisplayed()
        said("Saturday, December 19, 2026, Today").assertIsSelected()
        said("Sunday, December 20, 2026").performClick()
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        said("Choose a day").performClick()
        compose.onNodeWithText("Wednesday, December 23, 2026", substring = true).performClick()
        compose.onNodeWithText("Choose").performClick()
        shown = sportsState(day = saturday.minusDays(1))
        compose.onNodeWithText("Yesterday · Fri, Dec 18").assertIsDisplayed()
        compose.onNodeWithText("Today").performClick()
        assertEquals(listOf("day 2026-12-20", "swiped 2026-12-20", "day 2026-12-23", "day 2026-12-19"), did)
    }

    @Test
    fun `a starred match of a league to begin with shows beside that league`() {
        val league = ufc.copy(id = checkNotNull(premier.leagueId), name = premier.league, sport = "Soccer")
        open(sportsState(schedule(premier), nobody).copy(picks = listOf(league)))
        said("Arsenal 2, Chelsea 1, Live, 67′, a favorite").assertIsDisplayed()
        scrollTo(hasContentDescription("Follow English Premier League"))
        said("Follow English Premier League").assertIsDisplayed()
    }

    /** More than a screen of leagues: on a short page everything is in sight wherever the list stands. */
    private val more = List(30) { n ->
        fights.copy(
            leagueId = "more$n",
            league = "League $n",
            events = fights.events.map {
                it.copy(id = "$n-${it.id}")
            }
        )
    }.toTypedArray()

    @Test
    fun `a league that arrives above the others is in sight`() {
        open(sportsState(schedule(*more), view = SportsView.All))
        said("Arsenal 2, Chelsea 1, Live, 67′, a favorite").assertDoesNotExist()
        shown = sportsState(schedule(premier, *more), view = SportsView.All)
        said("Arsenal 2, Chelsea 1, Live, 67′, a favorite").assertIsDisplayed()
    }

    @Test
    fun `the first follow shows its day from the top, however far down it was made`() {
        val picks = List(40) { n -> lakers.copy(id = "pick$n", name = "Team $n") } + ufc.copy(following = false)
        open(sportsState(schedule(), nobody).copy(picks = picks))
        scrollTo(hasContentDescription("Follow UFC"))
        compose.onNodeWithText("Follow a league or a team").assertDoesNotExist()
        shown = sportsState(schedule(premier.copy(events = listOf(evening)), *more)).copy(picks = picks)
        said("Brighton and Hove Albion against Wolverhampton Wanderers, Today, 8:00$PM, starred").assertIsDisplayed()
    }

    @Test
    fun `tables stand by conference, say a note once, and mark the followed team`() {
        open(sportsState(view = SportsView.Tables))
        said(
            "1, Arsenal, 36 points, 16 played, goal difference +21, you follow this team, Promotion - Champions League"
        ).assertIsDisplayed()
        said("2, Manchester City, 34 points, 16 played, goal difference +22").assertIsDisplayed()
        compose.onNode(hasText("English Premier League") and hasText("2026-2027")).assertIsDisplayed()
        compose.onNodeWithText("Eastern Conference").assertIsDisplayed()
        compose.onNodeWithText("Western Conference").assertIsDisplayed()
        // Without points, what was won and lost says how a team is doing.
        said("1, Detroit Pistons, 21 won, 5 lost, 26 played").assertIsDisplayed()
        compose.onNodeWithText("No table for this league.").assertIsDisplayed()
        // Neither the day nor its strip is the tables'.
        said("Choose a day").assertDoesNotExist()
        shown = shown.copy(tables = came(tables.copy(items = emptyList())))
        compose.onNodeWithText("No tables yet").assertIsDisplayed()
    }

    @Test
    fun `a server without Sports says they are off`() {
        open(sportsState().copy(isOff = true))
        compose.onNodeWithText("Sports are off right now").assertIsDisplayed()
        said("Find leagues and teams").assertDoesNotExist()
    }

    @Test
    fun `a match has its facts, its teams' pages, its star and its league's table`() {
        event(EventState(kickedOff, came(derbyDetail), came(table), showsTable = true))
        said("Arsenal 2, Chelsea 1, Live, 67′, a favorite").assertIsDisplayed()
        listOf("Today, 3:00$PM", "Emirates Stadium", "Round 17").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onNodeWithText("Chelsea").performClick()
        said("Star").performClick()
        compose.onNodeWithText("Table").performClick()
        said("2, Manchester City, 34 points, 16 played, goal difference +22").assertIsDisplayed()
        assertEquals(listOf("page 133610 Chelsea", "star 902 true", "table"), did)
    }

    @Test
    fun `channels of the user's country come first and the others unfold by country`() {
        event(EventState(kickedOff, came(derbyDetail)))
        compose.onNodeWithText("In Portugal").assertIsDisplayed()
        compose.onNodeWithText("Sport TV 1").assertIsDisplayed()
        compose.onNodeWithText("Peacock").assertDoesNotExist()
        compose.onNodeWithText("Other countries").performClick()
        listOf("United Kingdom", "United States", "Elsewhere", "Peacock").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        said("Change the country to watch in").performClick()
        assertEquals(listOf("country"), did)
    }

    @Test
    fun `without a channel or a country it says so`() {
        var detail by mutableStateOf(derbyDetail.copy(inYourCountry = emptyList()))
        show { EventScreen(EventState(kickedOff, came(detail)), toasts, EventCallbacks()) }
        compose.onNodeWithText("No channel listed in Portugal.").assertIsDisplayed()
        detail = detail.copy(watchCountryCode = null)
        compose.onNodeWithText("Choose your country to see its channels first.").assertIsDisplayed()
        detail = detail.copy(elsewhere = emptyList())
        compose.onNodeWithText("No channels are listed for this event yet.").assertIsDisplayed()
    }

    @Test
    fun `a card has its results fight by fight, or says when they come`() {
        var detail by mutableStateOf(cardDetail)
        show { EventScreen(EventState(kickedOff, came(detail)), toasts, EventCallbacks()) }
        listOf("Main card", "Preliminary card").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose
            .onNode(hasText("Diego Lopes def. Charles Oliveira") and hasText("Featherweight · KO · R1 · 0:58"))
            .assertIsDisplayed()
        compose.onNodeWithText("Chase Hooper and Alexander Hernandez drew").assertIsDisplayed()
        compose.onNodeWithText("Yannis Ghemmouri vs. Kody Steele: no contest").assertIsDisplayed()
        compose.onNodeWithText("Table").assertDoesNotExist()
        detail = detail.copy(bouts = null)
        compose.onNodeWithText("No results are posted for this card yet.").assertIsDisplayed()
        detail = detail.copy(event = fightNight.copy(status = evening.status))
        compose.onNodeWithText("Results appear here as they are posted, fight by fight.").assertIsDisplayed()
    }

    @Test
    fun `the device's country is suggested, a country is found by name, and the saved one is removed`() {
        var state by mutableStateOf(CountryState(saved = "PT"))
        show { CountryPicker(state) { did += "watch $it" } }
        compose.onNodeWithText("Suggested").assertIsDisplayed()
        compose.onAllNodesWithText("United States").onFirst().performClick()
        said("Remove Portugal").performClick()
        compose.onNode(hasText("Country")).performSemanticsAction(SemanticsActions.SetText) {
            it(androidx.compose.ui.text.AnnotatedString("cote"))
        }
        compose.onNodeWithText("Côte d’Ivoire").assertIsDisplayed()
        compose.onNodeWithText("Suggested").assertDoesNotExist()
        state = state.copy(problem = CallResult.Offline)
        compose.onNodeWithText(
            "Aaru could not reach the server. Check your connection and try again."
        ).assertIsDisplayed()
        assertEquals(listOf("watch US", "watch null"), did)
    }

    @Test
    fun `a team has its live match, its fixtures and its results, and is followed there`() {
        var page by mutableStateOf(arsenalPage)
        show { EntityScreen("Arsenal", EntityState(kickedOff, came(page)), toasts, EntityCallbacks(to, taps)) }
        compose.onNodeWithText("Team · Soccer · England").assertIsDisplayed()
        listOf("Live", "Next", "Results").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        said("Liverpool against Arsenal, Sun, Dec 27, 5:30$PM, a favorite").performClick()
        said("Follow Arsenal").assertIsSelected().performClick()
        assertEquals(listOf("event 905", "follow 133604 false"), did)
        page = page.copy(live = emptyList(), next = emptyList(), previous = emptyList())
        compose.onNodeWithText("No fixtures listed.").assertIsDisplayed()
        page = page.copy(pending = true)
        compose.onNodeWithText("Fetching fixtures…").assertIsDisplayed()
    }

    @Test
    fun `a league and a player have their pages too`() {
        var page by mutableStateOf(arsenalPage.copy(entity = ufc.copy(following = false)))
        show { EntityScreen(page.entity.name, EntityState(kickedOff, came(page)), toasts, EntityCallbacks(to, taps)) }
        compose.onNodeWithText("League · Fighting").assertIsDisplayed()
        said("Follow UFC").performClick()
        page = page.copy(entity = saka, live = emptyList(), next = emptyList(), previous = emptyList())
        compose.onNodeWithText("Player · Soccer · Arsenal").assertIsDisplayed()
        said("Follow Bukayo Saka").performClick()
        compose.onNodeWithText("No fixtures listed.").assertIsDisplayed()
        assertEquals(listOf("follow 4443 true", "follow 34172575 true"), did)
    }

    @Test
    fun `finding starts with leagues to follow, and says when nothing has the name or nobody answers`() {
        var state by mutableStateOf(FindState(picks = listOf(lakers)))
        show { FindScreen(state, TextFieldState(), toasts, FindCallbacks(to, taps, onAgain = { did += "again" })) }
        compose.onNodeWithText("Start with a league").assertIsDisplayed()
        compose.onNodeWithText("Team · Basketball · United States", useUnmergedTree = true).assertIsDisplayed()
        state = state.copy(found = came(SportEntityList(listOf(saka), unavailable = false)))
        compose.onNodeWithText("Start with a league").assertDoesNotExist()
        compose.onNodeWithText("Player · Soccer · Arsenal", substring = true, useUnmergedTree = true).performClick()
        state = state.copy(found = came(SportEntityList(emptyList(), unavailable = false)))
        compose.onNodeWithText("Nothing found").assertIsDisplayed()
        state = state.copy(found = came(SportEntityList(emptyList(), unavailable = true)))
        compose.onNodeWithText("Sports search isn't answering").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("page 34172575 Bukayo Saka", "again"), did)
    }

    @Test
    fun `a shared match shows its sides, and leads nowhere`() {
        compose.setContent { AaruTheme { SportEventFace(derby) } }
        compose.onNodeWithText("Arsenal").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Chelsea").assertIsDisplayed().assertHasNoClickAction()
    }
}

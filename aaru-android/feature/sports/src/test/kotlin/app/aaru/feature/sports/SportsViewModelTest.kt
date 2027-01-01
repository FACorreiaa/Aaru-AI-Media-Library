package app.aaru.feature.sports

import app.aaru.api.generated.models.SportSettings
import app.aaru.data.CallResult
import app.aaru.rules.ref
import app.aaru.testing.MainDispatcherRule
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SportsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val sports = FakeSports()
    private val marks = FakeMarks()
    private val here = FakeHere()

    /** The test's own time, from a Saturday afternoon on. */
    private fun TestScope.clock(): Clock = object : Clock() {
        override fun getZone(): ZoneId = kickedOff.zone

        override fun withZone(zone: ZoneId?): Clock = this

        override fun instant(): Instant = kickedOff.toInstant().plusMillis(currentTime)
    }

    /** [check] sees the page on screen. */
    private fun onScreen(check: TestScope.(SportsViewModel) -> Unit) = runTest(main.dispatcher) {
        val model = SportsViewModel(sports, here, clock(), Marking(marks))
        val shown = launch { model.follow() }
        runCurrent()
        check(model)
        shown.cancel()
    }

    private fun SportsViewModel.favorites() = state.value.on(state.value.place.day, everything = false)

    @Test
    fun `favorites open on today with what is followed, and no leagues to begin with`() = onScreen { model ->
        assertEquals(listOf("2026-12-19 favorites", "follows"), sports.asked)
        assertEquals(listOf("Arsenal", "UFC", "Los Angeles Lakers"), model.state.value.followed.map { it.entity.name })
        assertTrue(model.state.value.picks.isEmpty())
    }

    @Test
    fun `with nothing followed the leagues to begin with are read, once`() {
        sports.follows = CallResult.Done(nobody)
        onScreen { model ->
            model.refresh()
            runCurrent()
            assertEquals(1, sports.asked.count { it == "picks" })
            assertEquals(listOf("UFC", "Los Angeles Lakers"), model.state.value.picks.map { it.name })
        }
    }

    @Test
    fun `a live match is read again every minute and a half, also after one that did not come`() {
        sports.follows = CallResult.Done(nobody)
        sports.day = CallResult.Done(schedule(premier))
        onScreen { model ->
            fun reads() = sports.asked.count { it == "2026-12-19 favorites" }
            sports.day = CallResult.Offline
            advanceTimeBy(91.seconds)
            assertEquals(2, reads())
            assertEquals(CallResult.Offline, model.favorites().problem)
            assertEquals("what was there stays", schedule(premier), model.favorites().value)
            sports.day = CallResult.Done(schedule())
            advanceTimeBy(91.seconds)
            assertEquals(3, reads())
            assertNull(model.favorites().problem)
            advanceTimeBy(1.hours)
            assertEquals("nothing is live any more", 3, reads())
        }
    }

    @Test
    fun `fixtures still being fetched are read again within seconds`() {
        sports.follows = CallResult.Done(nobody)
        sports.day = CallResult.Done(schedule(pending = true))
        onScreen { model ->
            sports.day = CallResult.Done(schedule(fights))
            advanceTimeBy(5.seconds)
            assertEquals(listOf(fights), model.favorites().value?.groups)
        }
    }

    @Test
    fun `another day is read when it is chosen or swiped to, and only the first moves the pager`() = onScreen { model ->
        sports.asked.clear()
        model.choose(saturday.plusDays(40))
        runCurrent()
        assertEquals(1, model.state.value.place.jumps)
        model.swiped(saturday.plusDays(41))
        runCurrent()
        assertEquals(1, model.state.value.place.jumps)
        val days = sports.asked.filter { it != "follows" }
        assertEquals(listOf("2027-01-28 favorites", "2027-01-29 favorites"), days)
        model.choose(saturday.plusDays(367))
        assertEquals("a year is the furthest", saturday.plusDays(41), model.state.value.place.day)
    }

    @Test
    fun `all and the tables are read when they are turned to`() = onScreen { model ->
        sports.asked.clear()
        model.show(SportsView.All)
        runCurrent()
        model.show(SportsView.Tables)
        runCurrent()
        assertEquals(listOf("2026-12-19 all", "tables"), sports.asked)
        assertEquals(tables, model.state.value.tables.value)
    }

    @Test
    fun `a follow or a star made anywhere reads the day again`() = onScreen { model ->
        sports.asked.clear()
        launch { model.marking.follow(arsenal.ref, false) }
        runCurrent()
        assertEquals(listOf("2026-12-19 favorites", "follows"), sports.asked)
        assertFalse("it is gone at once", model.state.value.followed.any { it.entity == arsenal })
    }

    @Test
    fun `a follow that was refused is told, in the server's words`() = onScreen { model ->
        sports.asked.clear()
        marks.answer = CallResult.Refused("You can follow up to 100 in Sports. Unfollow one first.")
        launch { model.marking.follow(lakers.ref, true) }
        launch { assertEquals(marks.answer, model.marking.problems.first()) }
        runCurrent()
        assertTrue("nothing changed", sports.asked.isEmpty())
    }

    @Test
    fun `today is still today after midnight, and a day chosen stays`() = onScreen { model ->
        advanceTimeBy(8.hours)
        assertEquals(saturday.plusDays(1), model.state.value.today)
        assertEquals(saturday.plusDays(1), model.state.value.place.day)
        model.choose(saturday.plusDays(5))
        advanceTimeBy(24.hours)
        assertEquals(saturday.plusDays(5), model.state.value.place.day)
    }

    @Test
    fun `a server without Sports says so`() {
        here.setting.value = SportSettings(available = false)
        onScreen { model -> assertTrue(model.state.value.isOff) }
    }
}

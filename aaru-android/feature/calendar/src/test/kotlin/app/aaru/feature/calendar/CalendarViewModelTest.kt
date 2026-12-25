package app.aaru.feature.calendar

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.rules.CalendarFilter
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val calendar = FakeCalendar()
    private val library = FakeLibrary()
    private val settings = FakeSettings()

    /** The test's own time. */
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = now.zone

        override fun withZone(zone: ZoneId): Clock = this

        override fun instant(): Instant = now.toInstant().plusMillis(main.dispatcher.scheduler.currentTime)
    }

    private fun TestScope.model(): CalendarViewModel {
        val model = CalendarViewModel(calendar, library, settings, LibraryActions(library), clock, Dispatchers.Main)
        model.state.launchIn(backgroundScope)
        return model
    }

    private fun TestScope.follow(model: CalendarViewModel) = backgroundScope.launch { model.follow() }

    private val thisWeek = "2026-12-21..2026-12-27 in 2026-12-14..2027-01-03"

    @Test
    fun `each view loads its own days, and a swipe inside the week loads nothing`() = runTest(main.dispatcher) {
        val model = model()
        follow(model)
        assertEquals(listOf("sync"), library.asked)
        model.move(Move.Swipe(today.plusDays(1)))
        model.move(Move.Swipe(today.plusDays(4)))
        model.move(Move.Today)
        model.look { it.copy(view = CalendarView.Month) }
        model.look { it.copy(view = CalendarView.Missed) }
        assertEquals(
            listOf(
                thisWeek,
                "2026-12-28..2027-01-03 in 2026-12-21..2027-01-10",
                thisWeek,
                "2026-11-30..2027-01-03 in 2026-11-30..2027-01-03",
                "2026-11-26..2026-12-24 in 2026-11-26..2026-12-24"
            ),
            calendar.asked
        )
    }

    @Test
    fun `it is read again when the library changes, and all of it when the user asks`() = runTest(main.dispatcher) {
        val model = model()
        follow(model)
        library.shelf.update { it.copy(changes = 1) }
        assertEquals(listOf(thisWeek, thisWeek), calendar.asked)
        calendar.gate = CompletableDeferred()
        model.refresh()
        library.shelf.update { it.copy(changes = 2) }
        assertEquals(
            "a change on the way does not lose that it was asked for",
            listOf("$thisWeek, asked", "$thisWeek, asked"),
            calendar.asked.drop(2)
        )
        calendar.gate.complete(Unit)
        library.shelf.update { it.copy(changes = 3) }
        assertEquals(thisWeek, calendar.asked.last())
    }

    @Test
    fun `shows still being loaded are asked about for five minutes at most`() = runTest(main.dispatcher) {
        calendar.airings.update { it.copy(pendingShows = 2) }
        follow(model())
        advanceTimeBy(25.seconds)
        assertEquals(3, calendar.asked.size)
        advanceTimeBy(10.minutes)
        assertEquals(31, calendar.asked.size)
        calendar.asked.clear()
        library.shelf.update { it.copy(changes = 1) }
        calendar.airings.update { it.copy(pendingShows = 0) }
        advanceTimeBy(1.minutes)
        assertEquals("one more, which says there are none", 2, calendar.asked.size)
    }

    @Test
    fun `a calendar left on today is on today the morning after, and one left elsewhere stays`() =
        runTest(main.dispatcher) {
            val model = model()
            follow(model)
            advanceTimeBy(5.hours)
            runCurrent()
            assertEquals(today.plusDays(1), model.state.value.place.day)
            model.move(Move.Select(CalendarView.Week, today))
            advanceTimeBy(24.hours)
            runCurrent()
            assertEquals(today, model.state.value.place.day)
            assertEquals(today.plusDays(2), model.state.value.today)
        }

    @Test
    fun `it opens as it was left, and the filters clear without the rest`() = runTest(main.dispatcher) {
        val filter = CalendarFilter(hidesWatched = true)
        settings.calendar.value = CalendarLook(CalendarView.Month, filter, byChannel = true)
        val model = model()
        assertEquals(CalendarView.Month, model.state.value.look?.view)
        assertEquals(emptyList<Any>(), model.state.value.on(LocalDate.parse("2026-12-22")))
        CalendarCallbacks(onLook = model::look).onClearFilters()
        assertEquals(CalendarLook(CalendarView.Month, byChannel = true), settings.calendar.value)
    }

    @Test
    fun `a mark says what it did and can be undone`() = runTest(main.dispatcher) {
        val model = model()
        model.said.test {
            model.open(pluribus)
            model.mark(pluribus, watched = true)
            assertEquals(Said.Episode("Pluribus", EpisodeRef(1, 8), true, calendar.action), awaitItem())
            calendar.airings.update { it.copy(entries = emptyList()) }
            assertEquals("still open, and marked", true, model.state.value.opened?.watched)
            model.open(null)
            assertNull(model.state.value.opened)
            model.undo(calendar.action)
            assertEquals(Said.Undone, awaitItem())
        }
        assertEquals("undo ${calendar.action}", library.asked.last())
    }
}

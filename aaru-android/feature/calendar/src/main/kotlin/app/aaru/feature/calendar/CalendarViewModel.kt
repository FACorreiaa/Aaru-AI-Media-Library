package app.aaru.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.CalendarEntry
import app.aaru.data.CallResult
import app.aaru.data.calendar.AiringCalendar
import app.aaru.data.di.DefaultDispatcher
import app.aaru.data.library.Library
import app.aaru.data.settings.DisplaySettings
import app.aaru.rules.CalendarLook
import app.aaru.rules.CalendarView
import app.aaru.rules.DaySpan
import app.aaru.rules.key
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
internal class CalendarViewModel @Inject constructor(
    private val calendar: AiringCalendar,
    private val library: Library,
    private val settings: DisplaySettings,
    private val actions: LibraryActions,
    private val clock: Clock,
    @DefaultDispatcher computation: CoroutineDispatcher
) : ViewModel() {
    private data class Shown(val now: ZonedDateTime, val place: Place, val opened: CalendarEntry? = null)

    private val shown = MutableStateFlow(ZonedDateTime.now(clock).let { Shown(it, Place(it.toLocalDate())) })

    /** How often the user asked for all of it again, and how much of that has been done. */
    private val asks = MutableStateFlow(0)
    private var answered = 0

    val state: StateFlow<CalendarState> =
        combine(calendar.airings, settings.calendar, actions.pending, shown) { airings, look, pending, shown ->
            calendarState(airings, look, shown.place, shown.now, pending, shown.opened)
        }.flowOn(computation)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STAYS_MILLIS),
                CalendarState(shown.value.now, shown.value.place)
            )

    val said: Flow<Said> = actions.said

    /** What is shown, and what to load for it. */
    private val wanted: Flow<Pair<DaySpan, DaySpan>> =
        combine(shown, settings.calendar) { (now, place), look ->
            val today = now.toLocalDate()
            place.shows(look.view, today) to place.around(look.view, today)
        }.distinctUntilChanged()

    /** While the calendar is on screen: what it shows is loaded, and the minutes pass. */
    suspend fun follow(): Unit = coroutineScope {
        turn()
        launch {
            while (true) {
                delay((MINUTE - clock.millis() % MINUTE).milliseconds)
                turn()
            }
        }
        launch { library.sync() }
        val changes = library.shelf.map { it.changes }.distinctUntilChanged()
        combine(wanted, changes, asks) { days, _, asks -> days to asks }
            .collectLatest { (days, asks) -> read(days.first, days.second, asks) }
    }

    private suspend fun read(needed: DaySpan, around: DaySpan, asks: Int) {
        calendar.read(needed, around, asked = asks != answered)
        answered = asks
        // The server is still loading the episodes of what was just added or imported (CAL-004).
        repeat((RECHECKS_FOR / RECHECK).toInt()) {
            if (calendar.airings.first().pendingShows == 0) return
            delay(RECHECK)
            calendar.read(needed, around, asked = true)
        }
    }

    /** A calendar left on today is still on today the morning after. */
    private fun turn() = shown.update {
        val now = ZonedDateTime.now(clock)
        val day = now.toLocalDate()
        val before = it.now.toLocalDate()
        it.copy(now = now, place = if (day != before && it.place.day == before) it.place.at(day) else it.place)
    }

    fun refresh() {
        viewModelScope.launch { library.sync() }
        asks.update { it + 1 }
    }

    fun move(to: Move) = shown.update {
        val today = it.now.toLocalDate()
        it.copy(
            place = when (to) {
                Move.Today -> it.place.at(today)
                is Move.Step -> it.place.step(to.view, to.by.toLong(), today)
                is Move.Days -> it.place.nudge(to.by.toLong())
                is Move.Select -> it.place.select(to.view, to.day)
                is Move.Swipe -> it.place.swiped(to.day)
            }
        )
    }

    fun look(change: (CalendarLook) -> CalendarLook) = write { settings.setCalendar(change) }

    /** Shows an airing up close, or with null closes it. */
    fun open(airing: CalendarEntry?) = shown.update { it.copy(opened = airing) }

    fun mark(airing: CalendarEntry, watched: Boolean) = write {
        actions.mark(airing, watched) {
            calendar.mark(airing, watched).also { result ->
                if (result is CallResult.Done) {
                    shown.update {
                        if (it.opened?.key == airing.key) it.copy(opened = airing.copy(watched = watched)) else it
                    }
                }
            }
        }
    }

    fun undo(action: UUID) = write { actions.undo(action) }

    private fun write(work: suspend () -> Unit) {
        viewModelScope.launch { work() }
    }

    private companion object {
        const val STAYS_MILLIS = 5_000L
        const val MINUTE = 60_000L
        val RECHECK = 10.seconds
        val RECHECKS_FOR = 5.minutes
    }
}

/** One move through time. */
internal sealed interface Move {
    data object Today : Move

    /** Whole weeks or months, as [view] has them. */
    data class Step(val view: CalendarView, val by: Int) : Move

    data class Days(val by: Int) : Move

    data class Select(val view: CalendarView, val day: LocalDate) : Move

    /** The pager is on [day] already. */
    data class Swipe(val day: LocalDate) : Move
}

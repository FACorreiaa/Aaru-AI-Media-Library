package app.aaru.feature.sports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.SportSchedule
import app.aaru.data.CallResult
import app.aaru.data.sports.Sports
import app.aaru.data.sports.SportsHere
import app.aaru.rules.SportsSeen
import app.aaru.rules.seen
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Sports: a day of what the user follows or of all their leagues, and the leagues' tables (SPT-003). */
@HiltViewModel
internal class SportsViewModel @Inject constructor(
    private val sports: Sports,
    private val here: SportsHere,
    private val clock: Clock,
    val marking: Marking
) : ViewModel() {
    private val held = MutableStateFlow(SportsState(ZonedDateTime.now(clock)))
    val state: StateFlow<SportsState> = combine(held, marking.made, here.setting) { held, made, setting ->
        held.copy(marks = made, isOff = setting?.available == false)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, held.value)

    /** How often the user asked for it again. */
    private val asks = MutableStateFlow(0)

    /** While Sports is on screen: what it shows is read, again while it is live, and the day turns at midnight. */
    suspend fun follow(): Unit = coroutineScope {
        turn()
        launch {
            while (true) {
                delay((MINUTE - clock.millis() % MINUTE).milliseconds)
                turn()
            }
        }
        launch { here.look() }
        val place = held.map { it.place.view to it.place.day }
        combine(place, marking.made.map { it.saved }, asks, ::Triple)
            .distinctUntilChanged()
            .collectLatest { (place) -> keepReading { read(place.first, place.second) } }
    }

    /** Sports left on today is still on today the morning after. */
    private fun turn() = held.update {
        val now = ZonedDateTime.now(clock)
        it.copy(now = now, place = if (it.place.day == it.today) it.place.at(now.toLocalDate()) else it.place)
    }

    fun show(view: SportsView) = held.update { it.copy(place = it.place.copy(view = view)) }

    fun choose(day: LocalDate) = held.update { if (day in it.span) it.copy(place = it.place.at(day)) else it }

    /** The pager is on [day] already. */
    fun swiped(day: LocalDate) = held.update { it.copy(place = it.place.copy(day = day)) }

    fun refresh() = asks.update { it + 1 }

    private suspend fun read(view: SportsView, day: LocalDate): SportsSeen? = when (view) {
        SportsView.Tables -> {
            held.update { it.copy(tables = it.tables.copy(loading = true)) }
            val answer = sports.tables()
            held.update { it.copy(tables = it.tables.with(answer)) }
            (answer as? CallResult.Done)?.value?.seen()
        }

        SportsView.All -> readDay(DayAsked(day, everything = true))

        SportsView.Favorites -> coroutineScope {
            launch { readDay(DayAsked(day, everything = false)) }
            launch { readFollows() }
        }.let {
            // Of what is on screen, so that one that did not come does not stop a live match from being followed.
            val shown = held.value
            val now = clock.instant()
            listOfNotNull(
                shown.on(day, everything = false).value?.seen(now),
                // What each follow plays next is shown on today only.
                shown.follows.value?.seen(now)?.takeIf { day == shown.today }
            ).reduceOrNull(SportsSeen::plus)
        }
    }

    private suspend fun readDay(of: DayAsked): SportsSeen? {
        fun day(change: (Answer<SportSchedule>) -> Answer<SportSchedule>) =
            held.update { it.copy(days = it.days + (of to change(it.on(of.day, of.everything)))) }
        day { it.copy(loading = true) }
        val answer = sports.day(of.day, of.everything)
        day { it.with(answer) }
        return (answer as? CallResult.Done)?.value?.seen(clock.instant())
    }

    private suspend fun readFollows() {
        held.update { it.copy(follows = it.follows.copy(loading = true)) }
        val answer = sports.favorites()
        held.update { it.copy(follows = it.follows.with(answer)) }
        if (held.value.picks.isEmpty() && (answer as? CallResult.Done)?.value?.items?.isEmpty() == true) {
            val picks = (sports.picks() as? CallResult.Done)?.value.orEmpty()
            held.update { it.copy(picks = picks) }
        }
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}

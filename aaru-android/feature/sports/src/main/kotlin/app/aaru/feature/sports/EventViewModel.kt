package app.aaru.feature.sports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.SportEventDetail
import app.aaru.api.generated.models.SportStandings
import app.aaru.data.CallResult
import app.aaru.data.sports.MarksMade
import app.aaru.data.sports.Sports
import app.aaru.data.sports.SportsHere
import app.aaru.rules.SportsSeen
import app.aaru.rules.isLiveOrDue
import app.aaru.rules.seen
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.ZonedDateTime
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One match or card.
 *
 * @property table its league's. Read once it is unfolded.
 * @property saving the country being saved, an empty one while the saved one is removed.
 * @property notSaved why the country was not.
 */
internal data class EventState(
    val now: ZonedDateTime,
    val detail: Answer<SportEventDetail> = Answer(),
    val table: Answer<SportStandings> = Answer(),
    val showsTable: Boolean = false,
    val marks: MarksMade = MarksMade(),
    val saving: String? = null,
    val notSaved: CallResult.Failure? = null
)

@HiltViewModel(assistedFactory = EventViewModel.Factory::class)
internal class EventViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    private val sports: Sports,
    private val here: SportsHere,
    private val clock: Clock,
    val marking: Marking
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: String): EventViewModel
    }

    private val held = MutableStateFlow(EventState(ZonedDateTime.now(clock)))
    val state: StateFlow<EventState> = combine(held, marking.made) { held, made -> held.copy(marks = made) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, held.value)

    private val saves = Channel<Unit>(Channel.CONFLATED)

    /** Once for each country that was saved or removed. */
    val saved: Flow<Unit> = saves.receiveAsFlow()

    private val asks = MutableStateFlow(0)

    /** While it is on screen: it is read, and again while it is live. */
    suspend fun follow(): Unit = coroutineScope {
        launch {
            held.map { state -> state.detail.value?.event?.leagueId?.takeIf { state.showsTable } }
                .distinctUntilChanged()
                .combine(asks) { league, _ -> league }
                .collectLatest { league -> if (league != null) keepReading { readTable(league) } }
        }
        asks.collectLatest { keepReading { read() } }
    }

    fun refresh() = asks.update { it + 1 }

    fun foldTable() = held.update { it.copy(showsTable = !it.showsTable) }

    /** Keeps [country] as the one whose channels come first, or with null forgets it. */
    fun watchIn(country: String?) {
        if (held.value.saving != null) return
        held.update { it.copy(saving = country.orEmpty(), notSaved = null) }
        viewModelScope.launch {
            val answer = here.watchIn(country)
            held.update { it.copy(saving = null, notSaved = answer as? CallResult.Failure) }
            if (answer is CallResult.Done) {
                saves.trySend(Unit)
                refresh()
            }
        }
    }

    private suspend fun read(): SportsSeen? {
        held.update { it.copy(detail = it.detail.copy(loading = true)) }
        val answer = sports.event(id)
        held.update { it.copy(now = ZonedDateTime.now(clock), detail = it.detail.with(answer)) }
        val event = (answer as? CallResult.Done)?.value?.event ?: return null
        return SportsSeen(pending = false, live = event.isLiveOrDue(clock.instant()))
    }

    private suspend fun readTable(league: String): SportsSeen? {
        held.update { it.copy(table = it.table.copy(loading = true)) }
        val answer = sports.table(league)
        held.update { it.copy(table = it.table.with(answer)) }
        return (answer as? CallResult.Done)?.value?.seen()
    }
}

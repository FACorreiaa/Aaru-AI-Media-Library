package app.aaru.feature.discover

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.ConcertPlace
import app.aaru.data.CallResult
import app.aaru.data.concerts.Concerts
import app.aaru.rules.searchable
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The picker of the city to look around.
 *
 * @property saved the city Aaru keeps.
 * @property found what the typed words may mean: null until two letters are typed, and until it came.
 * @property writing the city being saved, or the saved one while it is removed.
 */
internal data class PlacesState(
    val saved: ConcertPlace? = null,
    val found: List<ConcertPlace>? = null,
    val searching: Boolean = false,
    val writing: ConcertPlace? = null,
    val problem: PlaceProblem? = null
)

internal sealed interface PlaceProblem {
    data object NotSearched : PlaceProblem

    data class NotSaved(val why: CallResult.Failure) : PlaceProblem

    data class NotRemoved(val why: CallResult.Failure) : PlaceProblem
}

@HiltViewModel
internal class PlacesViewModel @Inject constructor(private val concerts: Concerts) : ViewModel() {
    val words = TextFieldState()

    private val held = MutableStateFlow(PlacesState())
    val state: StateFlow<PlacesState> = combine(held, concerts.setting) { held, setting ->
        held.copy(saved = setting?.place)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, PlacesState(concerts.setting.value?.place))

    private val saves = Channel<Unit>(Channel.CONFLATED)

    /** Once for each city that was saved. */
    val chosen: Flow<Unit> = saves.receiveAsFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { searchable(words.text.toString()) }.collectLatest { look(it) }
        }
    }

    /** The picker opens as if for the first time. */
    fun open() {
        words.clearText()
        saves.tryReceive()
        held.update { PlacesState() }
    }

    private suspend fun look(typed: String?) {
        held.update { it.copy(found = null, searching = typed != null, problem = null) }
        if (typed == null) return
        delay(PAUSE_MILLIS)
        val answer = concerts.places(typed)
        held.update {
            when (answer) {
                is CallResult.Done -> it.copy(found = answer.value, searching = false)
                is CallResult.Failure -> it.copy(searching = false, problem = PlaceProblem.NotSearched)
            }
        }
    }

    fun choose(place: ConcertPlace) = write(place, PlaceProblem::NotSaved) {
        concerts.save(place).also { if (it is CallResult.Done) saves.trySend(Unit) }
    }

    fun forget() {
        state.value.saved?.let { write(it, PlaceProblem::NotRemoved) { concerts.forget() } }
    }

    private fun write(
        place: ConcertPlace,
        problem: (CallResult.Failure) -> PlaceProblem,
        send: suspend () -> CallResult<Unit>
    ) {
        if (held.value.writing != null) return
        held.update { it.copy(writing = place, problem = null) }
        viewModelScope.launch {
            val answer = send()
            held.update { it.copy(writing = null, problem = (answer as? CallResult.Failure)?.let(problem)) }
        }
    }
}

/** After the last letter typed. */
private const val PAUSE_MILLIS = 300L

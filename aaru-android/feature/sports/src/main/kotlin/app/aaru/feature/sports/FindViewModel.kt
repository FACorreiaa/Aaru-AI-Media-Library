package app.aaru.feature.sports

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.SportEntity
import app.aaru.api.generated.models.SportEntityKind
import app.aaru.api.generated.models.SportEntityList
import app.aaru.data.CallResult
import app.aaru.data.sports.MarksMade
import app.aaru.data.sports.Sports
import app.aaru.rules.searchable
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Finding leagues, teams and players.
 *
 * @property kind null looks for all three.
 * @property found null until two letters are typed.
 * @property picks what to start with, shown until then.
 */
internal data class FindState(
    val kind: SportEntityKind? = null,
    val found: Answer<SportEntityList>? = null,
    val picks: List<SportEntity> = emptyList(),
    val marks: MarksMade = MarksMade()
)

@HiltViewModel
internal class FindViewModel @Inject constructor(private val sports: Sports, val marking: Marking) : ViewModel() {
    val words = TextFieldState()

    private val held = MutableStateFlow(FindState())
    val state: StateFlow<FindState> = combine(held, marking.made) { held, made -> held.copy(marks = made) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, held.value)

    private val kind = MutableStateFlow<SportEntityKind?>(null)
    private val asks = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            combine(snapshotFlow { searchable(words.text.toString()) }, kind, asks) { typed, kind, _ -> typed to kind }
                .collectLatest { (typed, kind) -> look(typed, kind) }
        }
        viewModelScope.launch {
            val picks = (sports.picks() as? CallResult.Done)?.value.orEmpty()
            held.update { it.copy(picks = picks) }
        }
    }

    private suspend fun look(typed: String?, kind: SportEntityKind?) {
        held.update { it.copy(kind = kind, found = typed?.let { Answer() }) }
        if (typed == null) return
        delay(PAUSE_MILLIS)
        val answer = sports.find(typed, kind)
        held.update { it.copy(found = Answer<SportEntityList>().with(answer)) }
    }

    fun only(kind: SportEntityKind?) {
        this.kind.value = kind
    }

    fun again() = asks.update { it + 1 }
}

/** After the last letter typed. */
private const val PAUSE_MILLIS = 300L

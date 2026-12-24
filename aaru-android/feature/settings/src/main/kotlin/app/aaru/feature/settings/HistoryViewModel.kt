package app.aaru.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.Action
import app.aaru.data.CallResult
import app.aaru.data.history.Journal
import app.aaru.data.library.Library
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The action journal (UX-060).
 *
 * @property actions newest first, and null until they have loaded once. [failed] is why they have not.
 * @property at when they were read, which their times are told from.
 * @property undoing the action being taken back.
 */
internal data class HistoryState(
    val actions: List<Action>? = null,
    val failed: CallResult.Failure? = null,
    val loading: Boolean = false,
    val at: Instant = Instant.EPOCH,
    val undoing: UUID? = null
)

/** An undo offers none of its own, as on iPhone: the way back is to make the change again. */
internal val Action.canUndo: Boolean get() = undoneAt == null && kind != "undo"

/** What came of an undo, or of reading the list again, for the toast. */
internal sealed interface Noted {
    data object Undone : Noted

    data class Failed(val why: CallResult.Failure, val undoing: Boolean) : Noted
}

@HiltViewModel
internal class HistoryViewModel @Inject constructor(private val journal: Journal, private val library: Library) :
    ViewModel() {
    private val held = MutableStateFlow(HistoryState())
    private val outcomes = Channel<Noted>(Channel.BUFFERED)

    val state: StateFlow<HistoryState> = held.asStateFlow()
    val noted: Flow<Noted> = outcomes.receiveAsFlow()

    fun refresh() {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        held.update { it.copy(loading = true) }
        val answer = journal.actions()
        held.update {
            when (answer) {
                is CallResult.Done -> it.copy(answer.value, failed = null, loading = false, at = Instant.now())
                is CallResult.Failure -> it.copy(failed = answer.takeIf { _ -> it.actions == null }, loading = false)
            }
        }
        // What is on screen stays, so the failure is said over it.
        if (answer is CallResult.Failure && held.value.actions != null) {
            outcomes.send(Noted.Failed(answer, undoing = false))
        }
    }

    /** One at a time. The undo is journaled too, so the list is read again, also when it had been undone elsewhere. */
    fun undo(action: Action) {
        if (held.value.undoing != null || !action.canUndo) return
        held.update { it.copy(undoing = action.id) }
        viewModelScope.launch {
            val answer = library.undo(action.id)
            outcomes.send(if (answer is CallResult.Failure) Noted.Failed(answer, undoing = true) else Noted.Undone)
            if (answer != CallResult.Offline) load()
            held.update { it.copy(undoing = null) }
        }
    }
}

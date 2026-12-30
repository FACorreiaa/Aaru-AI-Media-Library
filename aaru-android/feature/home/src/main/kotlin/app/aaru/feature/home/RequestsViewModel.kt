package app.aaru.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.requests.Requests
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What agents asked for (OUT-004). Nothing of it is in the library before a yes. */
@HiltViewModel
internal class RequestsViewModel @Inject constructor(
    private val requests: Requests,
    private val library: Library,
    private val actions: LibraryActions
) : ViewModel() {
    val state: StateFlow<RequestsState> = combine(requests.all, actions.pending, ::RequestsState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STAYS_MILLIS), RequestsState())

    val said: Flow<Said> = actions.said

    suspend fun follow() = requests.refresh()

    fun refresh() {
        viewModelScope.launch { follow() }
    }

    /** Only an applied one is said aloud, for its Undo. What else came of it is on its card. */
    fun answer(plan: AgentPlan, approved: Boolean) {
        viewModelScope.launch {
            actions.write(plan.id, { requests.answer(plan.id, approved) }) { ended ->
                Said.Applied(ended.summary, ended.actionId?.let(UUID::fromString))
                    .takeIf { ended.status == Status.applied }
            }
        }
    }

    fun undo(action: UUID) {
        viewModelScope.launch {
            val undo = suspend {
                library.undo(action).also { if (it is CallResult.Done) requests.undone(action) }
            }
            actions.write(action, undo) { Said.Undone }
        }
    }

    private companion object {
        const val STAYS_MILLIS = 5_000L
    }
}

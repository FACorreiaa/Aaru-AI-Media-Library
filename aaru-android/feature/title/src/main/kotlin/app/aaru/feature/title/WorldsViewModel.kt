package app.aaru.feature.title

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.WorldSummary
import app.aaru.data.CallResult
import app.aaru.data.worlds.Worlds
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The user's Worlds, null until they came once. [problem]: why the last read failed. */
internal data class WorldsPage(
    val worlds: List<WorldSummary>? = null,
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null
)

/** Every World the user has a title in, in the server's order. */
@HiltViewModel
internal class WorldsViewModel @Inject constructor(private val worlds: Worlds) : ViewModel() {
    private val held = MutableStateFlow(WorldsPage())
    private var reading: Job? = null

    val state: StateFlow<WorldsPage> = held.asStateFlow()

    fun refresh() {
        reading?.cancel()
        held.update { it.copy(loading = true) }
        reading = viewModelScope.launch {
            when (val answer = worlds.mine()) {
                is CallResult.Done -> held.value = WorldsPage(answer.value, loading = false)
                is CallResult.Failure -> held.update { it.copy(loading = false, problem = answer) }
            }
        }
    }
}

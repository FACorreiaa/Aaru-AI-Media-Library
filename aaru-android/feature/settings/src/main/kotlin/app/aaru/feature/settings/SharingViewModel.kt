package app.aaru.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The user's yes or no to AI data sharing (PRV-002), for Your data and its own page. */
@HiltViewModel
internal class SharingViewModel @Inject constructor(private val sharing: AiSharing) : ViewModel() {
    private val held = MutableStateFlow(SharingState())

    val state: StateFlow<SharingState> = combine(held, sharing.standing) { held, standing ->
        held.with(standing.sharing)
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SharingState(sharing.standing.value.sharing))

    /** It may have changed on another device. That it could not be read is said only when nothing is known. */
    suspend fun look() {
        val answer = sharing.look()
        held.update {
            when {
                it.problem is SharingProblem.NotSaved -> it
                answer is CallResult.Failure -> it.copy(problem = SharingProblem.NotRead(answer))
                else -> it.copy(problem = null)
            }
        }
    }

    fun set(allowed: Boolean) {
        if (!state.value.canChange) return
        held.value = SharingState(saving = allowed)
        viewModelScope.launch {
            val answer = sharing.answer(allowed)
            held.value = SharingState(problem = (answer as? CallResult.Failure)?.let(SharingProblem::NotSaved))
        }
    }

    private fun SharingState.with(answer: AISharing.State?) =
        copy(answer = answer, problem = problem.takeUnless { it is SharingProblem.NotRead && answer != null })
}

package app.aaru.feature.title

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.World
import app.aaru.api.generated.models.WorldState
import app.aaru.data.CallResult
import app.aaru.data.worlds.Worlds
import app.aaru.rules.isReady
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A title's World as it is on screen.
 *
 * @property problem why the last read failed. A [world] from before stays.
 * @property planning the rest of it is on its way to being an import.
 */
internal data class WorldPage(
    val world: World? = null,
    val loading: Boolean = true,
    val problem: CallResult.Failure? = null,
    val planning: Boolean = false
) {
    /** The World when there is a map of it to draw. */
    val ready: World? get() = world?.takeIf { it.isReady }
}

/** The World a title is part of (GRAPH-007), for its strip and its map. [title] is the title's id, not its library item's. */
@HiltViewModel(assistedFactory = WorldViewModel.Factory::class)
internal class WorldViewModel @AssistedInject constructor(
    @Assisted private val title: UUID,
    private val worlds: Worlds
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(title: UUID): WorldViewModel
    }

    private val held = MutableStateFlow(WorldPage())
    private val outcomes = Channel<CallResult<UUID>>(Channel.BUFFERED)
    private var reading: Job? = null

    val state: StateFlow<WorldPage> = held.asStateFlow()

    /** The import that the rest waits in to be reviewed, or why there is none. */
    val planned: Flow<CallResult<UUID>> = outcomes.receiveAsFlow()

    /**
     * Also after a title on the map was changed on its own page: the marks here are the server's. A World that is being
     * built is asked for again a few times, and then left.
     */
    fun refresh() {
        reading?.cancel()
        held.update { it.copy(loading = true) }
        reading = viewModelScope.launch {
            var tries = 1
            while (take() == WorldState.building && tries < TRIES) {
                tries++
                delay(BUILDING_MILLIS)
            }
            held.update { it.copy(loading = false) }
        }
    }

    /** Each is one of the day's captures, so a second tap while one is on its way makes none. */
    fun planRest() {
        if (held.value.planning) return
        held.update { it.copy(planning = true) }
        viewModelScope.launch {
            val plan = worlds.planRest(title)
            held.update { it.copy(planning = false) }
            outcomes.send(plan)
        }
    }

    private suspend fun take(): WorldState? = when (val answer = worlds.of(title)) {
        is CallResult.Done -> {
            held.update { it.copy(world = answer.value, problem = null) }
            answer.value.state
        }

        is CallResult.Failure -> {
            held.update { it.copy(problem = answer) }
            null
        }
    }

    private companion object {
        const val BUILDING_MILLIS = 4_000L
        const val TRIES = 6
    }
}

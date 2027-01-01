package app.aaru.feature.sports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.SportEntityPage
import app.aaru.data.CallResult
import app.aaru.data.sports.MarksMade
import app.aaru.data.sports.Sports
import app.aaru.rules.SportRef
import app.aaru.rules.seen
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** One league, team or player, with its fixtures and results (SPT-013). */
internal data class EntityState(
    val now: ZonedDateTime,
    val page: Answer<SportEntityPage> = Answer(),
    val marks: MarksMade = MarksMade()
)

@HiltViewModel(assistedFactory = EntityViewModel.Factory::class)
internal class EntityViewModel @AssistedInject constructor(
    @Assisted private val whom: SportRef,
    private val sports: Sports,
    private val clock: Clock,
    val marking: Marking
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(whom: SportRef): EntityViewModel
    }

    private val held = MutableStateFlow(EntityState(ZonedDateTime.now(clock)))
    val state: StateFlow<EntityState> = combine(held, marking.made) { held, made -> held.copy(marks = made) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, held.value)

    private val asks = MutableStateFlow(0)

    /** While it is on screen: it is read, and again while something is live or still being fetched. */
    suspend fun follow(): Unit = asks.collectLatest {
        keepReading {
            held.update { it.copy(page = it.page.copy(loading = true)) }
            val answer = sports.page(whom)
            held.update { it.copy(now = ZonedDateTime.now(clock), page = it.page.with(answer)) }
            (answer as? CallResult.Done)?.value?.seen(clock.instant())
        }
    }

    fun refresh() = asks.update { it + 1 }
}

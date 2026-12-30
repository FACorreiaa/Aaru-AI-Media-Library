package app.aaru.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.OnAirChannel
import app.aaru.data.CallResult
import app.aaru.data.discover.Discover
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The week's [channels], null until they came. Their times are told in [zone]. */
internal data class OnAirState(
    val zone: ZoneId,
    val channels: List<OnAirChannel>? = null,
    val loading: Boolean = false,
    val problem: CallResult.Failure? = null
)

/** The week's shows by channel (DISC-003), read once a visit. */
@HiltViewModel
internal class OnAirViewModel @Inject constructor(private val discover: Discover, private val clock: Clock) :
    ViewModel() {
    private val current = MutableStateFlow(OnAirState(clock.zone))
    val state: StateFlow<OnAirState> = current.asStateFlow()

    fun open(region: String?) {
        if (current.value.channels == null) refresh(region)
    }

    /** [region] is the device's country, asked with and never kept. */
    fun refresh(region: String?) {
        if (current.value.loading) return
        current.update { it.copy(zone = clock.zone, loading = true, problem = null) }
        viewModelScope.launch {
            val answer = discover.onAir(region)
            current.update {
                when (answer) {
                    is CallResult.Done -> it.copy(channels = answer.value.channels, loading = false)
                    is CallResult.Failure -> it.copy(loading = false, problem = answer)
                }
            }
        }
    }
}

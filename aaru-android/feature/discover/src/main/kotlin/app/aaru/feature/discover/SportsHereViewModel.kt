package app.aaru.feature.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.sports.SportsHere
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
internal class SportsHereViewModel @Inject constructor(private val sports: SportsHere) : ViewModel() {
    /** Sports is offered only where the server has them. */
    val hasSports: StateFlow<Boolean> = sports.setting
        .map { it?.available == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, sports.setting.value?.available == true)

    /** Asks again where that did not come as the app was opened. */
    fun look() {
        if (sports.setting.value == null) viewModelScope.launch { sports.look() }
    }
}

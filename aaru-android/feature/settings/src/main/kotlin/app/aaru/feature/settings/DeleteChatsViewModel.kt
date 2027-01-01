package app.aaru.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.CallResult
import app.aaru.data.assistant.Chats
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Deleting every chat with Aaru at once (ASK-011). */
internal sealed interface DeleteChatsState {
    data object Ready : DeleteChatsState

    data object Deleting : DeleteChatsState

    data object Deleted : DeleteChatsState

    data class Failed(val why: CallResult.Failure) : DeleteChatsState
}

@HiltViewModel
internal class DeleteChatsViewModel @Inject constructor(private val chats: Chats) : ViewModel() {
    private val held = MutableStateFlow<DeleteChatsState>(DeleteChatsState.Ready)
    val state: StateFlow<DeleteChatsState> = held.asStateFlow()

    fun delete() {
        if (held.value == DeleteChatsState.Deleting) return
        held.value = DeleteChatsState.Deleting
        viewModelScope.launch {
            held.value = when (val answer = chats.deleteAll()) {
                is CallResult.Done -> DeleteChatsState.Deleted
                is CallResult.Failure -> DeleteChatsState.Failed(answer)
            }
        }
    }
}

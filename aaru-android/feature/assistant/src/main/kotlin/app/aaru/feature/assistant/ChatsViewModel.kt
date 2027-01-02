package app.aaru.feature.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.assistant.Chats
import app.aaru.data.assistant.ChatsState
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The chats from before (ASK-011), in the card and in Settings. */
@HiltViewModel
internal class ChatsViewModel @Inject constructor(private val chats: Chats) : ViewModel() {
    private val listed = MutableStateFlow(false)
    private var opening: Job? = null

    val state: StateFlow<ChatsState> get() = chats.state

    /** Whether the card shows them in place of its chat. */
    val isListed: StateFlow<Boolean> = listed.asStateFlow()

    /** Not [inCard]: back to the chat, which a chat still on its way no longer takes the place of. */
    fun list(inCard: Boolean) {
        opening?.cancel()
        listed.value = inCard
        if (inCard) refresh()
    }

    fun refresh() {
        viewModelScope.launch { chats.refresh() }
    }

    fun more() {
        viewModelScope.launch { chats.more() }
    }

    fun open(id: UUID) {
        if (state.value.work != null) return
        opening = viewModelScope.launch { if (chats.open(id)) listed.value = false }
    }

    fun delete(id: UUID) {
        viewModelScope.launch { chats.delete(id) }
    }
}

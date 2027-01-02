package app.aaru.feature.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.CallResult
import app.aaru.data.assistant.Chats
import app.aaru.data.assistant.StoredChat
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One chat in Settings, read once. [state] is null until it has come. */
@HiltViewModel(assistedFactory = StoredChatViewModel.Factory::class)
internal class StoredChatViewModel @AssistedInject constructor(
    @Assisted private val id: UUID,
    private val chats: Chats
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: UUID): StoredChatViewModel
    }

    private val held = MutableStateFlow<CallResult<StoredChat>?>(null)
    val state: StateFlow<CallResult<StoredChat>?> = held.asStateFlow()

    init {
        read()
    }

    fun read() {
        held.value = null
        viewModelScope.launch { held.value = chats.read(id) }
    }
}

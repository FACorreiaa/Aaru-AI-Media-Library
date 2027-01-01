package app.aaru.feature.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.ChatHint
import app.aaru.data.CallResult
import app.aaru.data.assistant.Assistant
import app.aaru.data.firstrun.AiSharing
import app.aaru.design.AskedFrom
import app.aaru.shelf.SharingAsk
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The card over the whole app. The chat itself is [Assistant]'s; this adds the question about AI sharing. */
@HiltViewModel
public class AssistantViewModel @Inject internal constructor(
    private val assistant: Assistant,
    private val sharing: AiSharing
) : ViewModel() {
    private val held = MutableStateFlow(CardState())

    internal val state: StateFlow<CardState> = combine(held, assistant.state, sharing.standing) {
            held,
            chat,
            standing
        ->
        held.copy(chat = chat, needsSharing = standing.sharing in UNANSWERED)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, CardState())

    /** Whether there is anybody to ask, each time the app comes to the front. */
    public suspend fun look(): Unit = assistant.look()

    internal fun open() {
        held.value = CardState()
        assistant.open()
    }

    internal fun close() = assistant.close()

    internal fun startOver() = assistant.startOver()

    internal fun send(question: String, from: AskedFrom): Boolean = !state.value.needsSharing && !isTooLong(question) &&
        assistant.ask(question, ChatHint(from.screen, from.title))

    internal fun allow() {
        if (held.value.asking.answering) return
        held.update { it.copy(asking = SharingAsk(answering = true)) }
        viewModelScope.launch {
            val answer = sharing.answer(true)
            held.update {
                it.copy(
                    asking = SharingAsk(problem = answer as? CallResult.Failure),
                    reviewing = it.reviewing && answer is CallResult.Failure
                )
            }
        }
    }

    /** Opened over an old chat or not, which is shown again when it was. */
    internal fun review(opened: Boolean) = held.update { it.copy(reviewing = opened, asking = SharingAsk()) }

    private companion object {
        /** Not known yet is neither: the server says. */
        val UNANSWERED = setOf(AISharing.State.unanswered, AISharing.State.declined)
    }
}

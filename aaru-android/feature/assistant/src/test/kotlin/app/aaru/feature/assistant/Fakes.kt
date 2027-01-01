package app.aaru.feature.assistant

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.ChatHint
import app.aaru.data.CallResult
import app.aaru.data.assistant.Asked
import app.aaru.data.assistant.Assistant
import app.aaru.data.assistant.AssistantState
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.Standing
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal fun asked(question: String, reply: ChatReply, id: Long = 1) = Asked(UUID(0, id), question, reply)

internal class FakeAssistant : Assistant {
    val did = mutableListOf<String>()
    val hints = mutableListOf<ChatHint?>()
    override val state = MutableStateFlow(AssistantState(isOn = true))

    override suspend fun look() {
        did += "look"
    }

    override fun open() {
        did += "open"
    }

    override fun ask(question: String, hint: ChatHint?): Boolean {
        did += "ask $question"
        hints += hint
        return true
    }

    override fun close() {
        did += "close"
    }

    override fun startOver() {
        did += "start over"
    }
}

internal class FakeSharing(known: AISharing.State?) : AiSharing {
    var failure: CallResult.Failure? = null
    var gate = CompletableDeferred(Unit)
    override val standing = MutableStateFlow(Standing(sharing = known))

    override suspend fun look(): CallResult<Unit> = CallResult.Done(Unit)

    override suspend fun answer(allowed: Boolean): CallResult<Unit> {
        gate.await()
        failure?.let { return it }
        standing.update { it.copy(sharing = if (allowed) AISharing.State.allowed else AISharing.State.declined) }
        return CallResult.Done(Unit)
    }

    override fun refused() = standing.update { it.copy(sharing = AISharing.State.unanswered) }
}

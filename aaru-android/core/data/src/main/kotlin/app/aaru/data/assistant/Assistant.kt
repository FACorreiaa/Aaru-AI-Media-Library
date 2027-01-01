package app.aaru.data.assistant

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.ChatHint
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

/** One question in the card, and the answer as far as it has come. */
public data class Asked(val id: UUID, val question: String, val reply: ChatReply = ChatReply())

/** [isOn]: the server has the assistant; false until it has said so. [turns] are the chat's, oldest first. */
public data class AssistantState(val isOn: Boolean = false, val turns: List<Asked> = emptyList()) {
    public val isAnswering: Boolean get() = turns.lastOrNull()?.reply?.state == ChatReply.State.Working
}

/**
 * The one chat the card shows (ASK-009; iOS: `AssistantModel`). It is the app's and not a screen's: turning the
 * phone does not stop an answer. Closing the card does.
 */
public interface Assistant {
    public val state: StateFlow<AssistantState>

    /** Asks whether the server has the assistant. A failure keeps the last answer. */
    public suspend fun look()

    /** The card opens: after 15 minutes the chat before is over, and the card is empty. */
    public fun open()

    /** False when nothing is asked: an answer is on its way, or [question] is blank. */
    public fun ask(question: String, hint: ChatHint? = null): Boolean

    /** The card closes, and the answer stops. What it has said stays, and so does a change it made. */
    public fun close()

    /** New chat. */
    public fun startOver()
}

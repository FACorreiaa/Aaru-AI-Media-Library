package app.aaru.data.assistant

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.ChatHint
import app.aaru.data.CallResult
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

/**
 * One question in the card, and the answer as far as it has come.
 *
 * @property files the names of those it carried.
 * @property decided its plan, once the user answered it.
 */
public data class Asked(
    val id: UUID,
    val question: String,
    val files: List<String> = emptyList(),
    val reply: ChatReply = ChatReply(),
    val decided: AgentPlan? = null
) {
    /** A plan waits for a yes until it is decided, also while the words after it still come. */
    public val plan: AgentPlan? get() = reply.parts.plan?.let { asked ->
        decided?.takeIf { it.id == asked.id } ?: asked
    }
}

/**
 * [isOn]: the server has the assistant; false until it has said so. [turns] are the chat's, oldest first.
 * [undone]: the actions of theirs that were taken back. [hasVoice]: the server also takes a spoken question.
 */
public data class AssistantState(
    val isOn: Boolean = false,
    val turns: List<Asked> = emptyList(),
    val undone: Set<UUID> = emptySet(),
    val hasVoice: Boolean = false
) {
    public val isAnswering: Boolean get() = turns.lastOrNull()?.reply?.state == ChatReply.State.Working

    /** The same assistant with an empty card. */
    internal fun emptied() = copy(turns = emptyList(), undone = emptySet())

    /** An answer that has ended, as one that was closed has, takes nothing more. */
    internal fun with(id: UUID, reply: ChatReply) = copy(
        turns = turns.map {
            if (it.id == id && it.reply.state == ChatReply.State.Working) it.copy(reply = reply) else it
        }
    )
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

    /**
     * Asks with the files attached by then. False when nothing is asked: an answer is on its way, a file is still
     * being read, or [question] is blank and there are no files.
     */
    public fun ask(question: String, hint: ChatHint? = null): Boolean

    /** The card closes, and the answer stops. What it has said stays, and so does a change it made. */
    public fun close()

    /** New chat. */
    public fun startOver()

    /** The user's yes or no to a turn's [plan], and the plan as it ended. */
    public suspend fun answer(plan: UUID, approved: Boolean): CallResult<AgentPlan>

    /** Takes back what a turn changed, or what its plan did. */
    public suspend fun undo(action: UUID): CallResult<Unit>
}

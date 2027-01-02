package app.aaru.data.assistant

import app.aaru.api.generated.models.ChatSummary
import app.aaru.data.CallResult
import java.util.UUID
import kotlinx.coroutines.flow.StateFlow

/** What is being done with a chat, or with all of them. */
public sealed interface ChatWork {
    public data class Opening(val id: UUID) : ChatWork

    public data class Deleting(val id: UUID) : ChatWork

    public data object DeletingAll : ChatWork
}

/** What did not happen, and why. */
public data class ChatsProblem(val what: What, val why: CallResult.Failure) {
    public enum class What { Load, Open, Delete }
}

/**
 * The user's chats with Aaru, as far as they were read.
 *
 * @property chats latest first, and null until they have loaded once.
 * @property next where the rest of them starts, if there are more.
 * @property work one at a time; the other chats wait for it.
 */
public data class ChatsState(
    val chats: List<ChatSummary>? = null,
    val next: String? = null,
    val isLoading: Boolean = false,
    val work: ChatWork? = null,
    val problem: ChatsProblem? = null
)

/**
 * The chats from before (ASK-011; iOS: `ChatsModel` and `AssistantHistory`). The card and Settings show the same
 * list, so what is deleted in one is gone from the other.
 */
public interface Chats {
    public val state: StateFlow<ChatsState>

    /** Reads the latest ones, in place of those shown. */
    public suspend fun refresh()

    /** Reads the ones after the last shown. */
    public suspend fun more()

    /** One chat, to read only. */
    public suspend fun read(id: UUID): CallResult<StoredChat>

    /** Puts a chat in the card, where the next question goes on with it. True once it is there. */
    public suspend fun open(id: UUID): Boolean

    /** Deletes one. The card is emptied if it shows that one. */
    public suspend fun delete(id: UUID)

    /** Deletes all of them, and empties the card. What Aaru changed in the library stays. */
    public suspend fun deleteAll(): CallResult<Unit>
}

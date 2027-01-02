package app.aaru.feature.assistant

import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.api.ChatReply.State
import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.api.generated.models.ChatSummary
import app.aaru.data.CallResult
import app.aaru.data.assistant.Chats
import app.aaru.data.assistant.ChatsState
import app.aaru.data.assistant.StoredChat
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

internal val now: Instant = Instant.parse("2027-01-01T12:00:00Z")

internal fun summary(id: Long, title: String?, at: String): ChatSummary =
    OffsetDateTime.parse(at).let { ChatSummary(UUID(0, id), it, it, title) }

internal val before = listOf(
    summary(1, "Where do I start with Dune?", "2027-01-01T11:55:00Z"),
    summary(
        2,
        "How many films did I finish this year, and which of them did I rate the highest?",
        "2026-12-31T12:00:00Z"
    ),
    summary(3, null, "2026-12-29T12:00:00Z")
)

/** One with a list, a page, titles and an answer that was stopped. */
internal val stored = StoredChat(
    UUID(0, 1),
    "Where do I start with Dune?",
    listOf(
        asked("What comes before Secret Wars?", answer("This order.", ChatComponentsFrame(roadmap = secretWars)), 1),
        asked("And what is new?", answer("Two have a date.", searched.copy(actionId = action)), 2),
        asked("And then?", ChatReply("Then", state = State.Cancelled, problem = ChatProblem.StoppedEarly), 3)
    )
)

private fun answer(text: String, parts: ChatComponentsFrame) = ChatReply(text, parts = parts, state = State.Answered)

internal class FakeChats : Chats {
    val did = mutableListOf<String>()
    override val state = MutableStateFlow(ChatsState(before))
    var gate = CompletableDeferred(Unit)
    var reads: CallResult<StoredChat> = CallResult.Done(stored)

    override suspend fun refresh() {
        did += "refresh"
    }

    override suspend fun more() {
        did += "more"
    }

    override suspend fun read(id: UUID): CallResult<StoredChat> {
        did += "read $id"
        return reads
    }

    override suspend fun open(id: UUID): Boolean {
        did += "open $id"
        gate.await()
        return true
    }

    override suspend fun delete(id: UUID) {
        did += "delete $id"
    }

    override suspend fun deleteAll(): CallResult<Unit> = error("from Your data")
}

package app.aaru.api

import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.api.generated.models.ChatTurn
import java.time.OffsetDateTime
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Test

class StoredReplyTest {
    private val parts = ChatComponentsFrame(actionSummary = "Added Dune")

    private fun turn(state: ChatTurn.State, parts: ChatComponentsFrame? = null) =
        ChatTurn(UUID(0, 1), ChatTurn.Role.agent, "Start", state, OffsetDateTime.parse("2027-01-01T10:00:00Z"), parts)

    @Test
    fun `an old answer keeps its words and what came with them`() {
        val reply = ChatReply("Start", parts = parts, state = ChatReply.State.Answered)
        assertEquals(reply, turn(ChatTurn.State.done, parts).reply())
    }

    @Test
    fun `one without its end says why, and none is still being written`() {
        val ends = ChatTurn.State.entries.associateWith { state -> turn(state).reply().let { it.state to it.problem } }
        val stopped = ChatReply.State.Cancelled to ChatProblem.StoppedEarly
        assertEquals(
            mapOf(
                ChatTurn.State.streaming to stopped,
                ChatTurn.State.done to (ChatReply.State.Answered to null),
                ChatTurn.State.failed to (ChatReply.State.Failed to ChatProblem.NotFinished),
                ChatTurn.State.stopped to stopped,
                ChatTurn.State.unknown to stopped
            ),
            ends
        )
    }
}

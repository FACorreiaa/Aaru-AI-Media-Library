package app.aaru.api

import app.aaru.api.ChatReply.State
import app.aaru.api.generated.models.ChatComponentsFrame
import app.aaru.api.generated.models.ChatErrorFrame
import app.aaru.api.generated.models.ChatSource
import app.aaru.api.generated.models.ExternalIds
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TitleSummary
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The iPhone app's `ChatReplyTests`. */
class ChatReplyTest {
    private val done = ChatFrame.Done(UUID(0, 1))

    private fun after(vararg frames: ChatFrame) = frames.fold(ChatReply(), ChatReply::with)

    private fun title(id: Long) = TitleSummary(
        id = UUID(0, id),
        type = MediaType.movie,
        title = "Title $id",
        isAnime = false,
        ids = ExternalIds()
    )

    private fun parts(frame: ChatComponentsFrame) = ChatFrame.Components(frame)

    @Test
    fun `words add up and take the status away`() {
        assertEquals("Thinking", after(ChatFrame.Status("Thinking")).status)
        val reply = after(ChatFrame.Status("Thinking"), ChatFrame.Delta("Hi "), ChatFrame.Delta("there"))
        assertEquals(ChatReply(text = "Hi there"), reply)
    }

    @Test
    fun `a later status shows again`() {
        val reply = after(ChatFrame.Delta("Hi"), ChatFrame.Status("Checking your library"))
        assertEquals(ChatReply("Hi", "Checking your library"), reply)
    }

    @Test
    fun `done answers, and an error stops with its words`() {
        assertEquals(ChatReply(state = State.Answered), after(ChatFrame.Status("Thinking"), done))
        val resting = ChatFrame.Error(ChatErrorFrame.Code.resting, "Aaru is resting")
        val stopped = ChatReply(state = State.Stopped, problem = ChatProblem.Said("Aaru is resting"))
        assertEquals(stopped, after(ChatFrame.Status("Thinking"), resting))
        assertEquals(stopped, after(resting).cutOff())
    }

    @Test
    fun `a stream that closes without an end is cut off`() {
        val cut = after(ChatFrame.Delta("Half an ans")).cutOff()
        assertEquals(ChatReply("Half an ans", state = State.CutOff, problem = ChatProblem.CutOff), cut)
        assertEquals(ChatReply("All of it", state = State.Answered), after(ChatFrame.Delta("All of it"), done).cutOff())
    }

    @Test
    fun `titles add up once each, and the rest is kept until something newer comes`() {
        val action = UUID(1, 1)
        val both = after(
            parts(ChatComponentsFrame(titles = listOf(title(1), title(2)))),
            parts(
                ChatComponentsFrame(
                    titles = listOf(title(2), title(3)),
                    importId = UUID(2, 2),
                    actionId = action,
                    actionSummary = "Added Title 1"
                )
            ),
            parts(ChatComponentsFrame(titles = listOf(title(1))))
        ).parts
        assertEquals(listOf(title(1), title(2), title(3)), both.titles)
        assertEquals(action, both.actionId)
        assertEquals("Added Title 1", both.actionSummary)
        assertEquals(UUID(2, 2), both.importId)
    }

    @Test
    fun `the pages an answer cites stay apart from its words`() {
        val source = ChatSource("https://www.a.test/dune", "Dune news")
        val reply = after(ChatFrame.Delta("December 2026."), parts(ChatComponentsFrame(sources = listOf(source))))
        assertEquals("December 2026.", reply.text)
        assertEquals(listOf(source), reply.parts.sources)
        assertNull(reply.parts.titles)
    }

    @Test
    fun `an answer that was closed or failed keeps what was written and takes nothing more`() {
        val some = after(ChatFrame.Delta("So far"), ChatFrame.Status("Checking"))
        val closed = ChatReply("So far", state = State.Cancelled)
        assertEquals(closed, some.cancelled())
        assertEquals(closed, some.cancelled().with(ChatFrame.Delta("late")).with(done).cutOff())
        val failed = ChatReply("So far", state = State.Failed, problem = ChatProblem.Unreachable)
        assertEquals(failed, some.failed(ChatProblem.Unreachable).cancelled())
    }
}

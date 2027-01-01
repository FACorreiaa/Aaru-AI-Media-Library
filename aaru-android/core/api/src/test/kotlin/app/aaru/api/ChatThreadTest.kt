package app.aaru.api

import app.aaru.api.ChatReply.State
import app.aaru.api.generated.models.ChatHint
import app.aaru.testing.ApiServerRule
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.SocketEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The iPhone app's `ChatThreadTests`, with the same scripts, against a server on this machine. */
class ChatThreadTest {
    @get:Rule
    val server = ApiServerRule()

    private var time = Instant.ofEpochSecond(1_000_000)
    private val created = json(201, """{"id":"${UUID(0, 1)}"}""")
    private val answered = frames(delta("Hi"), DONE)
    private val gone = json(404, """{"code":"not_found","message":"gone"}""")
    private val busy = json(409, """{"code":"chat_busy","message":"busy"}""")
    private val make = "POST /v1/chats"
    private val ask = "POST /v1/chats/${UUID(0, 1)}/turns"

    private fun thread(script: Script): ChatThread {
        server.server.dispatcher = script
        val http = AaruClient.http(server.url, { "t1" }, { })
        return ChatThread(AaruClient.api(server.url, http), ChatTurns(server.url, http), Duration.ZERO) { time }
    }

    @Test
    fun `a chat is made once and asked again`(): Unit = runBlocking {
        val script = Script(created, answered)
        val chat = thread(script)
        assertEquals(ChatReply("Hi", state = State.Answered), chat.ask("one").last())
        chat.ask("two").last()
        assertEquals(listOf(make, ask, ask), script.asked)
        assertEquals(UUID(0, 1), chat.current)
    }

    @Test
    fun `the question goes with its hint and files`(): Unit = runBlocking {
        val script = Script(created, answered)
        val chat = thread(script)
        chat.ask("what is this", ChatHint("title", UUID(0, 7)), listOf(UUID(0, 8))).last()
        chat.ask("and this").last()
        assertEquals(
            listOf(
                """{"body":"what is this","hint":{"screen":"title","titleId":"${UUID(0, 7)}"},""" +
                    """"attachments":["${UUID(0, 8)}"]}""",
                """{"body":"and this"}"""
            ),
            script.bodies.drop(1)
        )
    }

    @Test
    fun `the reply comes after every frame`(): Unit = runBlocking {
        val looking = "event: status\ndata: {\"text\":\"Looking\"}\n\n"
        val seen = thread(Script(created, frames(looking, delta("Hel"), delta("lo"), DONE))).ask("hi").toList()
        assertEquals(
            listOf(
                ChatReply("", "Looking"),
                ChatReply("Hel"),
                ChatReply("Hello"),
                ChatReply("Hello", state = State.Answered)
            ),
            seen
        )
    }

    @Test
    fun `a chat goes on for 15 minutes and no longer`(): Unit = runBlocking {
        val script = Script(created, answered, created, answered)
        val chat = thread(script)
        assertTrue(chat.reopen())
        chat.ask("one").last()
        time = time.plusSeconds(15 * 60)
        assertTrue(chat.reopen())
        time = time.plusSeconds(1)
        assertFalse(chat.reopen())
        chat.ask("two").last()
        assertEquals(listOf(make, ask, make, ask), script.asked)
    }

    @Test
    fun `a chat the server no longer has is started over, once`(): Unit = runBlocking {
        val script = Script(created, gone, created, answered)
        assertEquals(State.Answered, thread(script).ask("hi").last().state)
        assertEquals(listOf(make, ask, make, ask), script.asked)
        assertEquals(script.bodies[1], script.bodies[3])
        val never = Script(created, gone, created, gone)
        val failed = ChatReply(state = State.Failed, problem = ChatProblem.Said("gone", "not_found"))
        assertEquals(listOf(failed), thread(never).ask("hi").toList())
        assertEquals(listOf(make, ask, make, ask), never.asked)
    }

    @Test
    fun `files are not asked about in a chat that does not have them`(): Unit = runBlocking {
        val script = Script(created, gone)
        assertEquals(ChatProblem.FilesGone, thread(script).ask("hi", files = listOf(UUID(0, 8))).last().problem)
        assertEquals(listOf(make, ask), script.asked)
    }

    @Test
    fun `a busy chat is waited for, three times at most`(): Unit = runBlocking {
        val script = Script(created, busy, busy, answered)
        assertEquals(State.Answered, thread(script).ask("hi").last().state)
        assertEquals(listOf(make, ask, ask, ask), script.asked)
        val never = Script(created, busy)
        val failed = ChatReply(state = State.Failed, problem = ChatProblem.Busy)
        assertEquals(listOf(failed), thread(never).ask("hi").toList())
        assertEquals(listOf(make, ask, ask, ask), never.asked)
    }

    @Test
    fun `a refusal is given in the server's words, and its code with them`(): Unit = runBlocking {
        val resting = json(503, """{"code":"unavailable","message":"Aaru is resting."}""")
        val said = ChatProblem.Said("Aaru is resting.", "unavailable")
        assertEquals(said, thread(Script(created, resting)).ask("hi").last().problem)
        assertEquals(said, thread(Script(resting)).ask("hi").last().problem)
        assertEquals(ChatProblem.Unreachable, thread(Script(created, json(502, "<html>"))).ask("hi").last().problem)
    }

    @Test
    fun `no answer at all fails, and one that breaks off is cut off`(): Unit = runBlocking {
        val none = MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()
        val failed = ChatReply(state = State.Failed, problem = ChatProblem.Unreachable)
        assertEquals(listOf(failed), thread(Script(none)).ask("hi").toList())
        assertEquals(listOf(failed), thread(Script(created, none)).ask("hi").toList())
        val cut = ChatReply("Par", state = State.CutOff, problem = ChatProblem.CutOff)
        assertEquals(cut, thread(Script(created, lostAfter(delta("Par")))).ask("hi").last())
        assertEquals(cut, thread(Script(created, frames(delta("Par")))).ask("hi").last())
    }
}

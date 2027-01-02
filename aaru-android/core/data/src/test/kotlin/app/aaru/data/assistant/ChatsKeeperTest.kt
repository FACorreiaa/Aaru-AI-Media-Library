package app.aaru.data.assistant

import app.aaru.api.AaruClient
import app.aaru.api.ChatAttachments
import app.aaru.api.ChatReply
import app.aaru.api.ChatReply.State
import app.aaru.api.ChatThread
import app.aaru.api.ChatTurns
import app.aaru.data.CallResult
import app.aaru.data.assistant.ChatsProblem.What
import app.aaru.testing.ApiServerRule
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The real client against a stand-in server. */
class ChatsKeeperTest {
    @get:Rule
    val server = ApiServerRule()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http by lazy { AaruClient.http(server.url, { "t1" }, { }) }
    private val api by lazy { AaruClient.api(server.url, http) }
    private val thread by lazy { ChatThread(api, ChatTurns(server.url, http)) }
    private val assistant by lazy {
        val sharing = SaidSharing()
        val uploads = ChatAttachments(thread, AaruClient.chatUploads(server.url, http))
        val files = ChatFilesKeeper(uploads, FakePicks(), sharing, scope)
        AssistantKeeper(thread, files, SyncedLibrary(), sharing, AnsweredRequests(), scope)
    }
    private val chats by lazy { ChatsKeeper(api, thread, assistant, scope) }

    private fun id(number: Long) = UUID(0, number)

    private fun page(vararg numbers: Long, next: String? = null) = numbers
        .joinToString(prefix = """{"items":[""", postfix = "],") { """{"id":"${id(it)}","title":"Chat $it",$TIMES}""" }
        .plus(""""page":{${next?.let { """"nextCursor":"$it"""" }.orEmpty()}}}""")

    private fun turn(number: Long, role: String, body: String, state: String = "done") =
        """{"id":"${id(number)}","role":"$role","body":"$body","state":"$state","createdAt":"2027-01-01T10:00:00Z"}"""

    private fun chat(number: Long, vararg turns: String) =
        """{"id":"${id(number)}","title":"Chat $number",$TIMES,"turns":[${turns.joinToString()}]}"""

    /** An answer that is still on its way when the test goes on. */
    private fun slowly(code: Int, json: String = "") = server.server.enqueue(
        MockResponse
            .Builder()
            .code(code)
            .addHeader("Content-Type", "application/json")
            .body(json)
            .headersDelay(SLOW, TimeUnit.MILLISECONDS)
            .build()
    )

    private fun asked(): String = server.server.takeRequest().let { "${it.method} ${it.target}" }

    private fun listed() = chats.state.value.chats?.map { it.id }

    private suspend fun show(number: Long) {
        server.answer(200, chat(number, turn(1, "user", "Where do I start?"), turn(2, "agent", "With Dune.")))
        assertTrue(chats.open(id(number)))
        asked()
    }

    @Test
    fun `they come a page at a time, and one in two pages is shown once`(): Unit = runBlocking {
        server.answer(200, page(3, 2, next = "c1"))
        chats.refresh()
        assertEquals(listOf(id(3), id(2)), listed())
        server.answer(200, page(2, 1))
        chats.more()
        assertEquals(listOf(id(3), id(2), id(1)), listed())
        chats.more()
        assertEquals(listOf("GET /v1/chats", "GET /v1/chats?cursor=c1"), List(server.server.requestCount) { asked() })
        server.answer(200, page(4))
        chats.refresh()
        assertEquals("read anew", listOf(id(4)), listed())
    }

    @Test
    fun `those on the screen stay when they cannot be read again, and it says why`(): Unit = runBlocking {
        server.answer(500)
        chats.refresh()
        assertNull("not the same as having none", chats.state.value.chats)
        assertEquals(ChatsProblem(What.Load, CallResult.Refused(null)), chats.state.value.problem)
        server.answer(200, page(1))
        chats.refresh()
        assertEquals(ChatsState(listOf(chats.state.value.chats!!.single())), chats.state.value)
        server.answer(500)
        chats.refresh()
        assertEquals(listOf(id(1)), listed())
        assertEquals(What.Load, chats.state.value.problem?.what)
    }

    @Test
    fun `a chat opens in the card with its turns, and the next question goes on with it`(): Unit = runBlocking {
        server.answer(
            200,
            chat(
                7,
                turn(1, "user", "Where do I start?"),
                turn(2, "agent", "With Dune."),
                turn(3, "user", "Never answered"),
                turn(4, "user", "And then?"),
                turn(5, "something new", "?"),
                turn(6, "agent", "Mess", "streaming")
            )
        )
        assertTrue(chats.open(id(7)))
        assertNull(chats.state.value.work)
        val turns = assistant.state.value.turns
        assertEquals(listOf("Where do I start?", "Never answered", "And then?"), turns.map { it.question })
        assertEquals(listOf("With Dune.", "", "Mess"), turns.map { it.reply.text })
        assertEquals(listOf(State.Answered, State.Cancelled, State.Cancelled), turns.map { it.reply.state })
        server.server.enqueue(
            MockResponse
                .Builder()
                .addHeader("Content-Type", "text/event-stream")
                .body("event: done\ndata: {\"turnId\":\"${id(9)}\"}\n\n")
                .build()
        )
        assertTrue("no answer is still on its way", assistant.ask("Go on"))
        withTimeout(WAIT) { assistant.state.first { it.turns.last().reply == ChatReply(state = State.Answered) } }
        assertEquals(listOf("GET /v1/chats/${id(7)}", "POST /v1/chats/${id(7)}/turns"), List(2) { asked() })
    }

    @Test
    fun `one that is gone says so, and the card keeps its own`(): Unit = runBlocking {
        show(1)
        server.answer(404, """{"code":"not_found","message":"That chat doesn't exist."}""")
        assertFalse(chats.open(id(2)))
        val why = CallResult.Refused("That chat doesn't exist.")
        assertEquals(ChatsState(problem = ChatsProblem(What.Open, why)), chats.state.value)
        assertEquals(id(1), thread.current)
        assertEquals(1, assistant.state.value.turns.size)
    }

    @Test
    fun `deleting the chat in the card empties it, and deleting another does not`(): Unit = runBlocking {
        server.answer(200, page(3, 2, 1))
        chats.refresh()
        asked()
        show(1)
        server.answer(204)
        chats.delete(id(2))
        assertEquals("DELETE /v1/chats/${id(2)}", asked())
        assertEquals(listOf(id(3), id(1)), listed())
        assertEquals(1, assistant.state.value.turns.size)
        server.answer(500)
        chats.delete(id(1))
        assertEquals(What.Delete, chats.state.value.problem?.what)
        assertEquals("nothing happened", listOf(id(3), id(1)), listed())
        assertEquals(1, assistant.state.value.turns.size)
        server.answer(204)
        chats.delete(id(1))
        assertEquals(listOf(id(3)), listed())
        assertEquals(emptyList<Asked>(), assistant.state.value.turns)
        assertNull(thread.current)
    }

    @Test
    fun `deleting all of them empties the list and the card`(): Unit = runBlocking {
        server.answer(200, page(2, 1, next = "c1"))
        chats.refresh()
        show(1)
        server.answer(500)
        assertEquals(CallResult.Refused(null), chats.deleteAll())
        assertEquals(1, assistant.state.value.turns.size)
        server.answer(204)
        assertEquals(CallResult.Done(Unit), chats.deleteAll())
        assertEquals(ChatsState(emptyList()), chats.state.value)
        assertEquals(emptyList<Asked>(), assistant.state.value.turns)
        assertNull(thread.current)
    }

    @Test
    fun `one chat is opened or deleted at a time, and a list read meanwhile comes after it`(): Unit = runBlocking {
        slowly(204)
        val deleting = async(Dispatchers.Default) { chats.delete(id(1)) }
        assertEquals("DELETE /v1/chats/${id(1)}", asked())
        assertEquals(ChatWork.Deleting(id(1)), chats.state.value.work)
        assertFalse(chats.open(id(2)))
        chats.delete(id(2))
        server.answer(200, page(2))
        chats.refresh()
        deleting.await()
        assertEquals(listOf(id(2)), listed())
        assertNull(chats.state.value.work)
        assertEquals("GET /v1/chats", asked())
        assertEquals(2, server.server.requestCount)
    }

    @Test
    fun `nothing asked before a sign-out shows after it`(): Unit = runBlocking {
        slowly(200, page(1))
        val reading = async(Dispatchers.Default) { chats.refresh() }
        asked()
        chats.reset()
        reading.await()
        assertEquals(ChatsState(), chats.state.value)
        slowly(200, chat(1, turn(1, "user", "Mine")))
        val opening = async(Dispatchers.Default) { chats.open(id(1)) }
        asked()
        assistant.reset()
        chats.reset()
        assertFalse(opening.await())
        assertEquals(AssistantState(), assistant.state.value)
        assertEquals(ChatsState(), chats.state.value)
        assertNull(thread.current)
    }

    private companion object {
        const val TIMES = """"createdAt":"2027-01-01T10:00:00Z","updatedAt":"2027-01-01T10:00:00Z""""
        const val SLOW = 500L
        val WAIT = 10.seconds
    }
}

package app.aaru.api

import app.aaru.api.ChatReply.State
import app.aaru.testing.ApiServerRule
import java.io.IOException
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What happens while an answer is on its way: the card is closed, or the chat becomes another one. */
class ChatThreadRacesTest {
    @get:Rule
    val server = ApiServerRule()

    private var time = Instant.ofEpochSecond(1_000_000)
    private val created = json(201, """{"id":"${UUID(0, 1)}"}""")
    private val answered = frames(delta("Hi"), DONE)
    private val gone = json(404, """{"code":"not_found","message":"gone"}""")
    private val busy = json(409, """{"code":"chat_busy","message":"busy"}""")
    private val make = "POST /v1/chats"
    private val ask = "POST /v1/chats/${UUID(0, 1)}/turns"
    private val cancelled = ChatReply(state = State.Cancelled)

    private fun thread(script: Script, busyWait: Duration = Duration.ZERO): ChatThread {
        server.server.dispatcher = script
        val http = AaruClient.http(server.url, { "t1" }, { })
        return ChatThread(AaruClient.api(server.url, http), ChatTurns(server.url, http), busyWait) { time }
    }

    @Test
    fun `the first words show before the next are written`(): Unit = runBlocking {
        val seen = CountDownLatch(1)
        val answer = written {
            it.writeUtf8(delta("one")).flush()
            seen.within()
            it.writeUtf8(delta(" two") + DONE)
        }
        val replies = mutableListOf<String>()
        thread(Script(created, answer)).ask("hi").collect {
            replies += it.text
            seen.countDown()
        }
        assertEquals(listOf("one", "one two", "one two"), replies)
    }

    @Test
    fun `to stop collecting hangs up, and the server's writing fails`(): Unit = runBlocking {
        val hungUp = CountDownLatch(1)
        val endless = written {
            it.writeUtf8(delta("Par")).flush()
            try {
                while (true) {
                    it.writeUtf8(": keep-alive\n\n").flush()
                    Thread.sleep(20)
                }
            } catch (_: IOException) {
                hungUp.countDown()
            }
        }
        val first = CompletableDeferred<ChatReply>()
        val asking = launch { thread(Script(created, endless)).ask("hi").collect { first.complete(it) } }
        assertEquals(ChatReply("Par"), first.await())
        asking.cancelAndJoin()
        hungUp.within()
    }

    @Test
    fun `to stop while the chat is made, or while it is busy, asks nothing more`(): Unit = runBlocking {
        val making = Script(created, answered, holding = 0)
        val first = launch { thread(making).ask("hi").collect { } }
        launch(Dispatchers.IO) { making.awaitHeld() }.join()
        first.cancelAndJoin()
        making.release()
        assertEquals(listOf(make), making.asked)

        val waiting = Script(created, busy, holding = 1)
        val second = launch { thread(waiting, busyWait = 60.seconds).ask("hi").collect { } }
        launch(Dispatchers.IO) { waiting.awaitHeld() }.join()
        waiting.release()
        // Long enough for the refusal to come, and for the next try if it did not wait.
        delay(500)
        second.cancelAndJoin()
        assertEquals(listOf(make, ask), waiting.asked)
    }

    @Test
    fun `a chat forgotten while it is made stops the old question`(): Unit = runBlocking {
        val script = Script(created, created, answered, holding = 0)
        val chat = thread(script)
        val old = async(Dispatchers.IO) { chat.ask("deleted question").last() }
        script.awaitHeld()
        chat.reset()
        script.release()
        assertEquals(cancelled, old.await())
        assertEquals(listOf(make), script.asked)
        assertEquals(State.Answered, chat.ask("fresh").last().state)
        assertEquals(listOf(make, make, ask), script.asked)
    }

    @Test
    fun `a chat forgotten while it answers stops the old question`(): Unit = runBlocking {
        val script = Script(created, answered, created, answered, holding = 1)
        val chat = thread(script)
        val old = async(Dispatchers.IO) { chat.ask("deleted question").last() }
        script.awaitHeld()
        chat.reset()
        script.release()
        assertEquals(cancelled, old.await())
        chat.ask("fresh").last()
        assertEquals(listOf(make, ask, make, ask), script.asked)
    }

    @Test
    fun `a chat from the history is gone on with, and its 15 minutes start again`(): Unit = runBlocking {
        val script = Script(answered)
        val chat = thread(script)
        time = time.plusSeconds(60 * 60)
        chat.adopt(UUID(0, 9))
        assertTrue(chat.reopen())
        chat.ask("and then?").last()
        assertEquals(listOf("POST /v1/chats/${UUID(0, 9)}/turns"), script.asked)
    }

    @Test
    fun `a late refusal does not take a newer chat away`(): Unit = runBlocking {
        val second = json(201, """{"id":"${UUID(0, 2)}"}""")
        val script = Script(created, second, answered, gone, answered, holding = 1)
        val chat = thread(script)
        val old = async(Dispatchers.IO) { chat.ask("old").last() }
        script.awaitHeld()
        time = time.plusSeconds(16 * 60)
        assertFalse(chat.reopen())
        assertEquals(State.Answered, chat.ask("new").last().state)
        script.release()
        old.await()
        chat.ask("again").last()
        assertEquals(2, script.asked.count { it == make })
        assertEquals(UUID(0, 2), chat.current)
    }
}

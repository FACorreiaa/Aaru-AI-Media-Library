package app.aaru.api

import app.aaru.testing.ApiServerRule
import java.util.UUID
import kotlin.time.Duration
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** ASK-010, against a server on this machine. */
class ChatAttachmentsTest {
    @get:Rule
    val server = ApiServerRule()

    private val chat = UUID(0, 1)
    private val created = json(201, """{"id":"$chat"}""")
    private val read = json(
        201,
        """{"id":"${UUID(0, 8)}","kind":"export","name":"a.csv","size":4,"summary":"a Letterboxd export of 412 rows"}"""
    )
    private val into = "POST /v1/chats/$chat/attachments"

    private fun on(dispatcher: Dispatcher): Pair<ChatThread, ChatAttachments> {
        server.server.dispatcher = dispatcher
        val http = AaruClient.http(server.url, { "t1" }, { })
        val thread = ChatThread(AaruClient.api(server.url, http), ChatTurns(server.url, http), Duration.ZERO)
        return thread to ChatAttachments(thread, AaruClient.chatUploads(server.url, http))
    }

    @Test
    fun `the first file starts the chat, and the question after it goes there`(): Unit = runBlocking {
        val script = Script(created, read, frames(delta("Hi"), DONE))
        val (thread, files) = on(script)
        val sent = files.attach(byteArrayOf(1, 2, 3), "my list & more.csv") as ChatAttached.Done
        assertEquals("a Letterboxd export of 412 rows", sent.file.summary)
        assertEquals(chat, sent.chat)
        thread.ask("import it", files = listOf(sent.file.id)).last()
        assertEquals(listOf("POST /v1/chats", into, "POST /v1/chats/$chat/turns"), script.asked)
        server.server.takeRequest()
        val upload = server.server.takeRequest()
        assertEquals("my list & more.csv", upload.url.queryParameter("filename"))
        assertEquals("application/octet-stream", upload.headers["Content-Type"])
        assertArrayEquals(byteArrayOf(1, 2, 3), upload.body?.toByteArray())
    }

    @Test
    fun `pasted text has no name, and a file taken back is deleted`(): Unit = runBlocking {
        val script = Script(created, read, json(204, ""))
        val (_, files) = on(script)
        val sent = files.attach("a long text".encodeToByteArray(), null) as ChatAttached.Done
        files.detach(sent)
        assertEquals("DELETE /v1/chats/$chat/attachments/${UUID(0, 8)}", script.asked.last())
        server.server.takeRequest()
        assertNull(server.server.takeRequest().url.queryParameter("filename"))
    }

    @Test
    fun `a refusal is the server's own words, and a lost one is not the file's fault`(): Unit = runBlocking {
        val lost = MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build()
        val (_, files) = on(
            Script(created, json(422, """{"code":"validation_failed","message":"No archives."}"""), lost)
        )
        val said = ChatProblem.Said("No archives.", "validation_failed")
        assertEquals(ChatAttached.Refused(said), files.attach(byteArrayOf(1), "a.zip"))
        assertEquals(ChatAttached.Refused(ChatProblem.Unreachable), files.attach(byteArrayOf(1), "a.zip"))
    }

    @Test
    fun `files and a question at the same time start one chat`(): Unit = runBlocking {
        val made = mutableListOf<String>()
        val (thread, files) = on(
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.url.encodedPath
                    if (path.endsWith("/chats")) synchronized(made) { made += path }
                    return when {
                        path.endsWith("/chats") -> created
                        path.endsWith("/turns") -> frames(delta("Hi"), DONE)
                        else -> read
                    }
                }
            }
        )
        val sent = List(4) { async { files.attach(byteArrayOf(1), "a.csv") } }
        val answer = async { thread.ask("hello").last() }
        assertTrue(sent.awaitAll().all { it is ChatAttached.Done })
        assertEquals("Hi", answer.await().text)
        assertEquals(1, made.size)
    }
}

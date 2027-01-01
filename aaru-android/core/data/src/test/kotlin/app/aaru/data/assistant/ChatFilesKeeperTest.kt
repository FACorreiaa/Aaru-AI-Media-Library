package app.aaru.data.assistant

import android.net.Uri
import app.aaru.api.AaruClient
import app.aaru.api.ChatAttachments
import app.aaru.api.ChatProblem
import app.aaru.api.ChatThread
import app.aaru.api.ChatTurns
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.Standing
import app.aaru.testing.ApiServerRule
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The real client against a stand-in server; Android is here for its `Uri`. */
@RunWith(RobolectricTestRunner::class)
class ChatFilesKeeperTest {
    @get:Rule
    val server = ApiServerRule()

    private val uploads = Uploads()
    private val picks = FakePicks()
    private val sharing = FileSharing()
    private val thread by lazy {
        val http = AaruClient.http(server.url, { "t1" }, { })
        ChatThread(AaruClient.api(server.url, http), ChatTurns(server.url, http))
    }
    private val files by lazy {
        server.server.dispatcher = uploads
        val http = AaruClient.http(server.url, { "t1" }, { })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        ChatFilesKeeper(ChatAttachments(thread, AaruClient.chatUploads(server.url, http)), picks, sharing, scope)
    }

    private fun uris(count: Int) = List(count) { Uri.parse("content://files/$it") }

    private suspend fun once(holds: (ChatFilesState) -> Boolean) = withTimeout(WAIT) { files.state.first(holds) }

    private fun names() = files.state.value.files.map { it.name }

    @Test
    fun `nothing is opened or sent without a yes to AI sharing`(): Unit = runBlocking {
        for (no in listOf(AISharing.State.unanswered, AISharing.State.declined)) {
            sharing.standing.value = Standing(sharing = no)
            files.add(uris(1))
            assertFalse(files.addText("a long text"))
        }
        assertEquals(ChatFilesState(), files.state.value)
        assertEquals(0, picks.opened.size)
        assertEquals(0, server.server.requestCount)
        sharing.standing.value = Standing(sharing = null)
        files.add(uris(1))
        once { it.files.singleOrNull()?.read != null }
    }

    @Test
    fun `five at most, in the order they were picked, and the rest is said`(): Unit = runBlocking {
        files.add(uris(6))
        assertEquals(5, files.state.value.files.size)
        assertEquals(ChatFileProblem.TooMany, files.state.value.problem)
        once { !it.isReading }
        assertEquals(List(5) { "$it.csv" }, names())
        assertFalse(files.addText("no room"))
        assertEquals("one at a time", 1, uploads.most.get())
    }

    @Test
    fun `the pieces of a tall picture stay together, and too many of them are not taken`(): Unit = runBlocking {
        picks.pieces = { if (it == "content://files/0") 3 else 1 }
        files.add(uris(2))
        once { it.files.size == 4 && !it.isReading }
        assertEquals(listOf("0 (1).csv", "0 (2).csv", "0 (3).csv", "1.csv"), names())
        files.add(uris(1))
        once { it.problem == ChatFileProblem.TooMany }
        assertEquals(4, files.state.value.files.size)
    }

    @Test
    fun `one that cannot be opened or is refused goes away and says why, and the others stay`(): Unit = runBlocking {
        picks.broken = "content://files/0"
        files.add(uris(2))
        once { !it.isReading }
        assertEquals(listOf("1.csv"), names())
        assertEquals(ChatFileProblem.NotRead("0.csv"), files.state.value.problem)
        uploads.refusal = """{"code":"ai_sharing_required","message":"Allow it first."}"""
        assertTrue(files.addText("a long text"))
        val why = ChatProblem.Said("Allow it first.", "ai_sharing_required")
        once { it.problem == ChatFileProblem.Refused(null, why) }
        assertEquals(listOf("1.csv"), names())
        withTimeout(WAIT) { sharing.refused.await() }
    }

    @Test
    fun `one taken back is deleted there, also when it was still on its way`(): Unit = runBlocking {
        files.add(uris(1))
        val read = once { it.files.singleOrNull()?.read != null }.files.single()
        files.remove(read.id)
        assertEquals(ChatFilesState(), files.state.value)
        withTimeout(WAIT) { uploads.deleted.first { it == 1 } }
        uploads.holding = true
        files.add(uris(1))
        withTimeout(WAIT) { uploads.underWay.first { it } }
        files.remove(files.state.value.files.single().id)
        uploads.holding = false
        withTimeout(WAIT) { uploads.deleted.first { it == 2 } }
        assertEquals(ChatFilesState(), files.state.value)
    }

    @Test
    fun `after the chat is over nothing more is opened or sent`(): Unit = runBlocking {
        uploads.holding = true
        files.add(uris(3))
        withTimeout(WAIT) { uploads.underWay.first { it } }
        files.clear()
        thread.reset()
        uploads.holding = false
        assertEquals(ChatFilesState(), files.state.value)
        files.addText("the next chat's")
        once { it.files.singleOrNull()?.read != null }
        assertEquals(1, picks.opened.size)
        assertEquals("the one under way, and the next chat's", 2, uploads.count.get())
    }

    private companion object {
        val WAIT = 10.seconds
    }
}

/** Gives each file the name in its address, in as many [pieces] as asked. */
internal class FakePicks : ChatPicks {
    val opened = CopyOnWriteArrayList<String>()
    var pieces: (String) -> Int = { 1 }
    var broken: String? = null

    override suspend fun read(picked: Uri, isPhoto: Boolean): ChatPick {
        opened += picked.toString()
        val name = picked.lastPathSegment
        val count = pieces(picked.toString())
        if (picked.toString() == broken) return ChatPick.Problem(ChatFileProblem.NotRead("$name.csv"))
        val names = if (count == 1) listOf("$name.csv") else List(count) { "$name (${it + 1}).csv" }
        return ChatPick.Ready(names.map { ChatPick.Part(it, byteArrayOf(1)) })
    }
}

/** Reads every file, one or more at once, and remembers how many at [most]. */
private class Uploads : Dispatcher() {
    val count = AtomicInteger()
    val most = AtomicInteger()
    val deleted = MutableStateFlow(0)
    val underWay = MutableStateFlow(false)
    private val now = AtomicInteger()

    @Volatile
    var refusal: String? = null

    @Volatile
    var holding = false

    override fun dispatch(request: RecordedRequest): MockResponse = when {
        request.method == "DELETE" -> answer(204, "").also { deleted.value++ }
        request.url.encodedPath.endsWith("/attachments") -> read(request.url.queryParameter("filename"))
        else -> answer(201, """{"id":"${UUID(0, 1)}"}""")
    }

    private fun read(name: String?): MockResponse {
        val id = count.incrementAndGet().toLong()
        most.accumulateAndGet(now.incrementAndGet(), ::maxOf)
        underWay.value = true
        while (holding) Thread.sleep(PAUSE)
        Thread.sleep(PAUSE)
        now.decrementAndGet()
        underWay.value = false
        refusal?.let { return answer(403, it) }
        val label = name ?: "Pasted text"
        return answer(
            201,
            """{"id":"${UUID(0, id)}","kind":"text","name":"$label","size":1,"summary":"1 line"}"""
        )
    }

    private fun answer(code: Int, body: String) =
        MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build()

    private companion object {
        const val PAUSE = 10L
    }
}

private class FileSharing : AiSharing {
    val refused = CompletableDeferred<Unit>()
    override val standing = MutableStateFlow(Standing(sharing = AISharing.State.allowed))

    override suspend fun look(): CallResult<Unit> = error("not asked")

    override suspend fun answer(allowed: Boolean): CallResult<Unit> = error("not asked")

    override fun refused() {
        refused.complete(Unit)
    }
}

package app.aaru.data.assistant

import app.aaru.api.AaruClient
import app.aaru.api.ChatAttachments
import app.aaru.api.ChatProblem
import app.aaru.api.ChatReply
import app.aaru.api.ChatReply.State
import app.aaru.api.ChatThread
import app.aaru.api.ChatTurns
import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.AgentPlan
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.WatchingItem
import app.aaru.data.CallResult
import app.aaru.data.firstrun.AiSharing
import app.aaru.data.firstrun.Standing
import app.aaru.data.library.Library
import app.aaru.data.library.MarkedWatched
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Saved
import app.aaru.data.library.Shelf
import app.aaru.data.requests.Requests
import app.aaru.rules.NowItem
import app.aaru.testing.ApiServerRule
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The real client against a stand-in server. */
class AssistantKeeperTest {
    @get:Rule
    val server = ApiServerRule()

    @Volatile
    private var time = Instant.ofEpochSecond(1_000_000)
    private val library = SyncedLibrary()
    private val sharing = SaidSharing()
    private val requests = AnsweredRequests()
    private val assistant by lazy {
        val http = AaruClient.http(server.url, { "t1" }, { })
        val api = AaruClient.api(server.url, http)
        val thread = ChatThread(api, ChatTurns(server.url, http)) { time }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val uploads = ChatAttachments(thread, AaruClient.chatUploads(server.url, http))
        files = ChatFilesKeeper(uploads, FakePicks(), sharing, scope)
        AssistantKeeper(thread, files, library, sharing, requests, scope)
    }
    private lateinit var files: ChatFilesKeeper

    private fun answer(text: String, end: String = DONE, slow: Boolean = false) = server.server.enqueue(
        MockResponse.Builder()
            .addHeader("Content-Type", "text/event-stream")
            .body("event: delta\ndata: {\"text\":\"$text\"}\n\n$end")
            .apply { if (slow) throttleBody(SOME, 1, TimeUnit.HOURS) }
            .build()
    )

    private fun chat() = server.answer(201, """{"id":"${UUID(0, 1)}"}""")

    private suspend fun until(state: State) = withTimeout(WAIT) {
        assistant.state.first { it.turns.lastOrNull()?.reply?.state == state }.turns
    }

    private suspend fun synced() = withTimeout(WAIT) { library.syncs.receive() }

    private fun paths() = List(server.server.requestCount) { server.server.takeRequest().target }

    @Test
    fun `an answer is kept with its question, and the library is read again after it`(): Unit = runBlocking {
        chat()
        answer("Hi")
        assertTrue(assistant.ask(" hello \n"))
        assertEquals(listOf("hello" to ChatReply("Hi", state = State.Answered)), until(State.Answered).said())
        synced()
        answer("Again")
        assertFalse(assistant.ask("  "))
        assertTrue(assistant.ask("more"))
        synced()
        assertEquals(listOf("Hi", "Again"), assistant.state.value.turns.map { it.reply.text })
        val turns = "/v1/chats/${UUID(0, 1)}/turns"
        assertEquals(listOf("/v1/chats", turns, turns), paths())
    }

    @Test
    fun `closing stops the answer and keeps its words, and a change made before it still shows`(): Unit = runBlocking {
        chat()
        answer("Par", slow = true)
        assistant.ask("hello")
        withTimeout(WAIT) { assistant.state.first { it.turns.single().reply.text == "Par" } }
        assertFalse("one at a time", assistant.ask("another"))
        assistant.close()
        assertEquals(listOf("hello" to ChatReply("Par", state = State.Cancelled)), assistant.state.value.turns.said())
        synced()
        answer("Next")
        assertTrue(assistant.ask("another"))
        assertEquals("Next", until(State.Answered).last().reply.text)
    }

    @Test
    fun `the card keeps its chat for 15 minutes, and New chat empties it`(): Unit = runBlocking {
        chat()
        answer("Hi")
        assistant.ask("hello")
        until(State.Answered)
        // The chat was last used when its answer ended, which is after the last word shows.
        synced()
        time = time.plusSeconds(14 * 60)
        assistant.open()
        assertEquals(1, assistant.state.value.turns.size)
        time = time.plusSeconds(2 * 60)
        assistant.open()
        assertEquals(emptyList<Asked>(), assistant.state.value.turns)
        chat()
        answer("Hi")
        assistant.ask("hello")
        until(State.Answered)
        assistant.startOver()
        assertEquals(emptyList<Asked>(), assistant.state.value.turns)
    }

    @Test
    fun `a refusal for want of AI sharing makes the app ask for it`(): Unit = runBlocking {
        chat()
        server.answer(403, """{"code":"ai_sharing_required","message":"Allow it first."}""")
        server.answer(200, """{"assistant":true,"voice":false}""")
        assistant.ask("hello")
        val said = ChatProblem.Said("Allow it first.", "ai_sharing_required")
        assertEquals(said, until(State.Failed).single().reply.problem)
        synced()
        assertEquals(1, sharing.refusals)
        assertTrue("whether it is on is asked again", assistant.state.value.isOn)
    }

    @Test
    fun `it is on when the server says so, and a failed look changes nothing`(): Unit = runBlocking {
        assertFalse(assistant.state.value.isOn)
        server.answer(200, """{"assistant":true,"voice":true}""")
        assistant.look()
        val on = AssistantState(isOn = true, hasVoice = true)
        assertEquals(on, assistant.state.value)
        server.answer(500)
        assistant.look()
        assertEquals(on, assistant.state.value)
        assistant.startOver()
        assertEquals("New chat empties the card and no more", on, assistant.state.value)
    }

    @Test
    fun `signing out forgets the chat, and nothing that was on its way comes back`(): Unit = runBlocking {
        chat()
        answer("Secret", slow = true)
        assistant.ask("hello")
        withTimeout(WAIT) { assistant.state.first { it.turns.single().reply.text == "Secret" } }
        assistant.reset()
        assertEquals(AssistantState(), assistant.state.value)
        chat()
        answer("Hi")
        assistant.ask("another account")
        assertEquals("Hi", until(State.Answered).single().reply.text)
        synced()
        assertTrue("the first answer brings nothing in", library.syncs.tryReceive().isFailure)
    }

    @Test
    fun `a plan shows as it was answered, also while the words after it still come`(): Unit = runBlocking {
        chat()
        val plan =
            """{"id":"${UUID(0, 5)}","status":"pending","agentName":"Aaru","summary":"Add 2","changes":[],""" +
                """"counts":{"adds":2,"updates":0,"removes":0,"episodes":0},""" +
                """"createdAt":"2027-01-01T10:00:00Z","expiresAt":"2027-01-02T10:00:00Z"}"""
        val frames = "event: components\ndata: {\"plan\":$plan}\n\n"
        server.server.enqueue(
            MockResponse.Builder()
                .addHeader("Content-Type", "text/event-stream")
                .body(frames + "event: delta\ndata: {\"text\":\"Shall I?\"}\n\n".repeat(8))
                .throttleBody(frames.length + SOME, 1, TimeUnit.SECONDS)
                .build()
        )
        assistant.ask("add both")
        val waiting = withTimeout(WAIT) { assistant.state.first { it.turns.single().plan != null } }.turns.single()
        assertEquals(Status.pending, waiting.plan?.status)
        requests.plan = checkNotNull(waiting.plan)
        assistant.answer(UUID(0, 5), approved = true)
        assertEquals(listOf("${UUID(0, 5)} true"), requests.asked)
        assertEquals(Status.applied, until(State.CutOff).single().plan?.status)
        assertEquals(
            "the server's own words are kept",
            Status.pending,
            assistant.state.value.turns.single().reply.parts.plan?.status
        )
    }

    @Test
    fun `what was taken back is known for as long as the chat is`(): Unit = runBlocking {
        chat()
        answer("Added", "event: components\ndata: {\"actionId\":\"${UUID(0, 6)}\"}\n\n$DONE")
        assistant.ask("add Dune")
        until(State.Answered)
        library.undoing = CallResult.Offline
        assistant.undo(UUID(0, 6))
        assertEquals(emptySet<UUID>(), assistant.state.value.undone)
        library.undoing = CallResult.Done(Unit)
        assistant.undo(UUID(0, 6))
        assertEquals(setOf(UUID(0, 6)), assistant.state.value.undone)
        assertEquals("Home forgets its request too", listOf("undone ${UUID(0, 6)}"), requests.asked)
        assistant.startOver()
        assertEquals(emptySet<UUID>(), assistant.state.value.undone)
    }

    @Test
    fun `a question waits for its files, takes them along, and needs no words with them`(): Unit = runBlocking {
        assertFalse(assistant.ask(""))
        chat()
        server.server.enqueue(
            MockResponse.Builder().code(201).addHeader("Content-Type", "application/json")
                .body("""{"id":"${UUID(0, 8)}","kind":"text","name":"Pasted text","size":4,"summary":"9 lines"}""")
                .headersDelay(300, TimeUnit.MILLISECONDS).build()
        )
        assertTrue(files.addText("a long text"))
        assertFalse("the file is still being read", assistant.ask("what is this?"))
        withTimeout(WAIT) { files.state.first { it.files.singleOrNull()?.read != null } }
        answer("A list")
        assertTrue(assistant.ask(""))
        assertEquals(ChatFilesState(), files.state.value)
        assertEquals(listOf("Pasted text"), until(State.Answered).single().files)
        repeat(2) { server.server.takeRequest() }
        assertEquals(
            """{"body":"","attachments":["${UUID(0, 8)}"]}""",
            server.server.takeRequest().body?.utf8()
        )
    }

    @Test
    fun `a new chat starts without the files of the old one`(): Unit = runBlocking {
        chat()
        server.answer(422, """{"code":"validation_failed","message":"No."}""")
        assistant.open()
        files.addText("a long text")
        withTimeout(WAIT) { files.state.first { it.problem != null } }
        assistant.startOver()
        assertEquals(ChatFilesState(), files.state.value)
    }

    private fun List<Asked>.said() = map { it.question to it.reply }

    private companion object {
        const val DONE = "event: done\ndata: {\"turnId\":\"00000000-0000-0000-0000-0000000000d1\"}\n\n"

        /** More than one delta and less than what follows it. */
        const val SOME = 50L
        val WAIT = 10.seconds
    }
}

internal class SaidSharing : AiSharing {
    var refusals = 0
    override val standing = MutableStateFlow(Standing(sharing = AISharing.State.allowed))
    override suspend fun look(): CallResult<Unit> = CallResult.Done(Unit)
    override suspend fun answer(allowed: Boolean): CallResult<Unit> = CallResult.Done(Unit)
    override fun refused() {
        refusals++
    }
}

internal class AnsweredRequests : Requests {
    val asked = mutableListOf<String>()
    lateinit var plan: AgentPlan
    override val all = flowOf(emptyList<AgentPlan>())
    override suspend fun refresh() = Unit
    override suspend fun answer(id: UUID, approved: Boolean): CallResult<AgentPlan> {
        asked += "$id $approved"
        return CallResult.Done(plan.copy(status = Status.applied))
    }

    override fun undone(action: UUID) {
        asked += "undone $action"
    }
}

internal class SyncedLibrary : Library {
    val syncs = Channel<Unit>(Channel.UNLIMITED)
    override val shelf = MutableStateFlow(Shelf())
    override suspend fun sync() = syncs.send(Unit)
    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> = error("not asked")
    override suspend fun write(item: NowItem, step: NowWrite): CallResult<Saved> = error("not asked")
    override suspend fun markWatched(entry: LibraryEntry): CallResult<MarkedWatched> = error("not asked")
    override suspend fun remove(id: UUID): CallResult<Unit> = error("not asked")
    var undoing: CallResult<Unit> = CallResult.Done(Unit)
    override suspend fun undo(action: UUID): CallResult<Unit> = undoing
    override suspend fun watching(): CallResult<List<WatchingItem>> = error("not asked")
}

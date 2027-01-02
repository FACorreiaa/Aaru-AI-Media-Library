package app.aaru.feature.assistant

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.AISharing.State
import app.aaru.api.generated.models.AgentPlan.Status
import app.aaru.api.generated.models.ChatHint
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.assistant.AssistantState
import app.aaru.data.assistant.ChatFilesState
import app.aaru.data.voice.VoiceState
import app.aaru.design.AskedFrom
import app.aaru.rules.hit
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.Said
import app.aaru.shelf.SharingAsk
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AssistantViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val assistant = FakeAssistant()
    private val home = AskedFrom("home")

    @Test
    fun `a question goes with the screen and the title it was asked from`() = runTest(main.dispatcher) {
        val model = model(assistant)
        assertTrue(model.send("is this good?", AskedFrom("title", UUID(0, 7))))
        assertEquals(listOf<ChatHint?>(ChatHint("title", UUID(0, 7))), assistant.hints)
    }

    @Test
    fun `nothing is sent before a yes to AI sharing, and not knowing is no no`() = runTest(main.dispatcher) {
        val sharing = FakeSharing(State.declined)
        val model = model(assistant, sharing)
        assertTrue(model.state.value.asksSharing)
        assertFalse(model.send("hello", home))
        sharing.failure = CallResult.Offline
        model.allow()
        assertEquals(SharingAsk(problem = CallResult.Offline), model.state.value.asking)
        sharing.failure = null
        sharing.gate = CompletableDeferred()
        model.allow()
        assertTrue(model.state.value.asking.answering)
        sharing.gate.complete(Unit)
        assertFalse(model.state.value.asksSharing)
        assertTrue(model.send("hello", home))
        assertEquals(listOf("ask hello"), assistant.did)
        assertTrue(model(assistant, FakeSharing(null)).send("hello", home))
    }

    @Test
    fun `an old chat can be read without a yes, and the question is asked when wanted`() = runTest(main.dispatcher) {
        assistant.state.value = AssistantState(true, listOf(asked("hi", ChatReply(state = ChatReply.State.Answered))))
        val model = model(assistant, FakeSharing(State.declined))
        assertTrue(model.state.value.needsSharing)
        assertFalse(model.state.value.asksSharing)
        model.review(true)
        assertTrue(model.state.value.asksSharing)
        model.review(false)
        assertFalse(model.state.value.asksSharing)
        model.review(true)
        model.allow()
        assertFalse(model.state.value.reviewing)
    }

    @Test
    fun `4,000 characters are read and one more is not, however they are written`() = runTest(main.dispatcher) {
        val model = model(assistant)
        assertTrue(model.send(" " + "🦉".repeat(4000) + "\n", home))
        assertFalse(model.send("🦉".repeat(4001), home))
    }

    @Test
    fun `an applied plan is said with its Undo, any other ending is only on its card`() = runTest(main.dispatcher) {
        val model = model(assistant)
        val said = mutableListOf<Said>()
        backgroundScope.launch(main.dispatcher) { model.said.toList(said) }
        model.answer(plan(Status.pending), approved = true)
        assistant.ends = Status.denied
        model.answer(plan(Status.pending), approved = false)
        model.undo(action)
        assistant.failure = CallResult.Offline
        model.undo(action)
        assertEquals(listOf("answer true", "answer false", "undo $action", "undo $action"), assistant.did)
        assertEquals(listOf(Said.Applied("Add 2 titles", action), Said.Undone, Said.Failed(CallResult.Offline)), said)
    }

    @Test
    fun `a title is added from the card, and a failure is said`() = runTest(main.dispatcher) {
        val library = FakeLibrary()
        val model = model(assistant, library = library)
        val card = checkNotNull(CatalogCard.of(dune.hit, model.state.value.library, emptySet()))
        model.add(card, LibraryStatus.wishlist)
        assertEquals(listOf("Dune wishlist"), library.added)
        assertEquals(Said.Failed(CallResult.Offline), model.said.first())
    }

    @Test
    fun `the microphone is there when the server and the phone have it`() = runTest(main.dispatcher) {
        val voice = FakeVoice()
        assertFalse(model(assistant, voice = voice).state.value.voice.isOn)
        assistant.state.value = AssistantState(isOn = true, hasVoice = true)
        assertTrue(model(assistant, voice = voice).state.value.voice.isOn)
        voice.hasMicrophone = false
        assertFalse(model(assistant, voice = voice).state.value.voice.isOn)
    }

    @Test
    fun `it listens with the screen it was opened from, and never before a yes to AI sharing`() =
        runTest(main.dispatcher) {
            assistant.state.value = AssistantState(isOn = true, hasVoice = true)
            val voice = FakeVoice()
            val model = model(assistant, FakeSharing(State.unanswered), voice = voice)
            assertFalse(model.talking.canStart)
            model.talking.listen(home)
            assertEquals(emptyList<String>(), voice.did)
            model.allow()
            assertTrue(model.talking.canStart)
            model.talking.listen(home)
            assertEquals(listOf("listen home"), voice.did)
            voice.state.value = VoiceState(VoiceState.Phase.Listening)
            assertFalse("one at a time", model.talking.canStart)
            voice.state.value = VoiceState()
            assistant.state.value = assistant.state.value.copy(turns = listOf(asked("hi", ChatReply())))
            assertFalse("not while an answer comes", model.talking.canStart)
        }

    @Test
    fun `closing, a new chat and a typed question stop the voice, and one not taken does not`() =
        runTest(main.dispatcher) {
            val voice = FakeVoice()
            val model = model(assistant, voice = voice)
            model.send("x".repeat(4001), home)
            assertEquals(emptyList<String>(), voice.did)
            model.send("hello", home)
            model.startOver()
            model.close()
            assertEquals(List(3) { "cancel" }, voice.did)
        }

    @Test
    fun `mute is kept, and shown`() = runTest(main.dispatcher) {
        val model = model(assistant)
        model.talking.mute(true)
        assertTrue(model.state.value.voice.isMuted)
    }

    @Test
    fun `files take the card's voice and answer into account`() = runTest(main.dispatcher) {
        assistant.state.value = AssistantState(isOn = true, hasVoice = true)
        val files = FakeFiles()
        val model = model(assistant, files = files)
        assertTrue(model.state.value.takesFiles)
        assertTrue(model.talking.canStart)
        files.state.value = ChatFilesState(listOf(file("a.csv")))
        assertFalse("what is said goes with the files", model.talking.canStart)
        files.state.value = ChatFilesState(listOf(file("a.csv", "an export")))
        assertTrue(model.talking.canStart)
        assistant.state.value = assistant.state.value.copy(turns = listOf(asked("hi", ChatReply())))
        assertFalse(model.state.value.takesFiles)
        assertFalse(model(FakeAssistant(), FakeSharing(State.declined)).state.value.takesFiles)
    }

    private val fromSearch = AskedFrom("search", question = "the roadmap to watch Dune")

    @Test
    fun `a question a screen hands over is asked as the card opens, and only that once`() = runTest(main.dispatcher) {
        val model = model(assistant)
        model.open(fromSearch)
        assertEquals(listOf("open", "ask the roadmap to watch Dune"), assistant.did)
        assertEquals(listOf<ChatHint?>(ChatHint("search")), assistant.hints)
        assertNull("the field is for the next one", model.state.value.draft)
        model.open(home)
        assertEquals("open", assistant.did.last())
    }

    @Test
    fun `without AI sharing it waits for the yes, and a no drops it`() = runTest(main.dispatcher) {
        val sharing = FakeSharing(State.unanswered)
        assistant.state.value = AssistantState(true, listOf(asked("hi", ChatReply(state = ChatReply.State.Answered))))
        val model = model(assistant, sharing)
        model.open(fromSearch)
        assertTrue("asked over the old chat too, or nothing would say why", model.state.value.asksSharing)
        model.review(false)
        model.allow()
        assertEquals(listOf("open"), assistant.did)

        sharing.standing.value = sharing.standing.value.copy(sharing = State.unanswered)
        model.open(fromSearch)
        sharing.failure = CallResult.Offline
        model.allow()
        assertEquals("not without a yes", listOf("open", "open"), assistant.did)
        sharing.failure = null
        model.allow()
        assertEquals(listOf("open", "open", "ask the roadmap to watch Dune"), assistant.did)
        assertNull(model.state.value.draft)
    }

    @Test
    fun `beside a file left in the card it waits in the field, for the user to send`() = runTest(main.dispatcher) {
        val files = FakeFiles()
        files.state.value = ChatFilesState(listOf(file("ratings.csv", "a Letterboxd export")))
        val model = model(assistant, files = files)
        model.open(fromSearch)
        assertEquals(listOf("open"), assistant.did)
        assertEquals("the roadmap to watch Dune", model.state.value.draft)
        assertTrue(model.send("the roadmap to watch Dune", home))
        assertNull(model.state.value.draft)
    }
}

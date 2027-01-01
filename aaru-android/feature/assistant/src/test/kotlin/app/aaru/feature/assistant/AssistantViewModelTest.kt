package app.aaru.feature.assistant

import app.aaru.api.ChatReply
import app.aaru.api.generated.models.AISharing.State
import app.aaru.api.generated.models.ChatHint
import app.aaru.data.CallResult
import app.aaru.data.assistant.AssistantState
import app.aaru.design.AskedFrom
import app.aaru.shelf.SharingAsk
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val model = AssistantViewModel(assistant, FakeSharing(State.allowed))
        assertTrue(model.send("is this good?", AskedFrom("title", UUID(0, 7))))
        assertEquals(listOf<ChatHint?>(ChatHint("title", UUID(0, 7))), assistant.hints)
    }

    @Test
    fun `nothing is sent before a yes to AI sharing, and not knowing is no no`() = runTest(main.dispatcher) {
        val sharing = FakeSharing(State.declined)
        val model = AssistantViewModel(assistant, sharing)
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
        assertTrue(AssistantViewModel(assistant, FakeSharing(null)).send("hello", home))
    }

    @Test
    fun `an old chat can be read without a yes, and the question is asked when wanted`() = runTest(main.dispatcher) {
        assistant.state.value = AssistantState(true, listOf(asked("hi", ChatReply(state = ChatReply.State.Answered))))
        val model = AssistantViewModel(assistant, FakeSharing(State.declined))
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
        val model = AssistantViewModel(assistant, FakeSharing(State.allowed))
        assertTrue(model.send(" " + "🦉".repeat(4000) + "\n", home))
        assertFalse(model.send("🦉".repeat(4001), home))
    }
}

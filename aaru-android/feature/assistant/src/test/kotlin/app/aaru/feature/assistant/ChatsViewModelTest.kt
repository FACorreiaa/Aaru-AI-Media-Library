package app.aaru.feature.assistant

import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val chats = FakeChats()

    @Test
    fun `the list goes away once a chat is in the card`() = runTest(main.dispatcher) {
        val model = ChatsViewModel(chats)
        model.list(inCard = true)
        chats.gate = CompletableDeferred()
        model.open(UUID(0, 1))
        assertTrue("still on its way", model.isListed.value)
        chats.gate.complete(Unit)
        assertFalse(model.isListed.value)
        assertEquals(listOf("refresh", "open ${UUID(0, 1)}"), chats.did)
    }

    @Test
    fun `going back to the chat leaves one that is on its way`() = runTest(main.dispatcher) {
        val model = ChatsViewModel(chats)
        model.list(inCard = true)
        chats.gate = CompletableDeferred()
        model.open(UUID(0, 1))
        model.list(inCard = false)
        model.list(inCard = true)
        chats.gate.complete(Unit)
        assertTrue("it was not waited for", model.isListed.value)
    }

    @Test
    fun `a chat to read is asked for again after a failure`() = runTest(main.dispatcher) {
        chats.reads = CallResult.Offline
        val model = StoredChatViewModel(UUID(0, 1), chats)
        assertEquals(CallResult.Offline, model.state.value)
        chats.reads = CallResult.Done(stored)
        model.read()
        assertEquals(CallResult.Done(stored), model.state.value)
    }
}

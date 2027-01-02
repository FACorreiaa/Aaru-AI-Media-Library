package app.aaru.feature.settings

import app.aaru.data.CallResult
import app.aaru.data.assistant.Chats
import app.aaru.data.assistant.ChatsState
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeleteChatsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class AllOrNothing : Chats {
        override val state = MutableStateFlow(ChatsState())
        var deletes = 0
        var gate = CompletableDeferred<CallResult<Unit>>()

        override suspend fun deleteAll(): CallResult<Unit> {
            deletes++
            return gate.await()
        }

        override suspend fun refresh() = error("not from Your data")
        override suspend fun more() = error("not from Your data")
        override suspend fun read(id: UUID) = error("not from Your data")
        override suspend fun open(id: UUID) = error("not from Your data")
        override suspend fun delete(id: UUID) = error("not from Your data")
    }

    @Test
    fun `they are deleted once, and it can be tried again after a failure`() = runTest(main.dispatcher) {
        val chats = AllOrNothing()
        val model = DeleteChatsViewModel(chats)
        model.delete()
        model.delete()
        assertEquals(DeleteChatsState.Deleting, model.state.value)
        assertEquals(1, chats.deletes)
        chats.gate.complete(CallResult.Offline)
        assertEquals(DeleteChatsState.Failed(CallResult.Offline), model.state.value)
        chats.gate = CompletableDeferred(CallResult.Done(Unit))
        model.delete()
        assertEquals(DeleteChatsState.Deleted, model.state.value)
    }
}

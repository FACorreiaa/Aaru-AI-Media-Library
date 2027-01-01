package app.aaru.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaru.data.CallResult
import app.aaru.data.assistant.Chats
import app.aaru.data.assistant.ChatsState
import app.aaru.design.AaruTheme
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The chats with Aaru on Your data. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DeleteChatsTest {
    @get:Rule
    val main = MainDispatcherRule()

    @get:Rule
    val compose = createComposeRule()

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

    private val did = mutableListOf<String>()

    private fun show(state: DeleteChatsState) = compose.setContent {
        val on = YourDataCallbacks(onChats = { did += "chats" }, onDeleteChats = { did += "delete" })
        AaruTheme { YourDataScreen(ExportState(), SharingState(), on, chats = state) }
    }

    private fun tap(words: String) = compose.onNodeWithText(words).performClick()

    @Test
    fun `all of them are deleted only after the user says so again`() {
        show(DeleteChatsState.Ready)
        compose.onNodeWithText("Chats with Aaru").performScrollTo().performClick()
        compose.onNodeWithText("Delete my chats with Aaru").performScrollTo().performClick()
        compose.onNodeWithText("Delete your chats with Aaru?").assertExists()
        tap("Cancel")
        assertEquals(listOf("chats"), did)
        tap("Delete my chats with Aaru")
        tap("Delete my chats")
        compose.onNodeWithText("Delete your chats with Aaru?").assertDoesNotExist()
        assertEquals(listOf("chats", "delete"), did)
    }

    @Test
    fun `it says when they were not deleted`() {
        show(DeleteChatsState.Failed(CallResult.Offline))
        compose.onNodeWithText("Your chats could not be deleted. Aaru could not reach the server.").assertExists()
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

package app.aaru.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The chats with Aaru on Your data. */
@RunWith(RobolectricTestRunner::class)
class DeleteChatsTest {
    @get:Rule
    val compose = createComposeRule()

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
}

package app.aaru.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.aaru.data.CallResult
import app.aaru.data.account.ExportFormat
import app.aaru.design.AaruTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val onAccount = AccountCallbacks(
        onSignOut = { did += "sign out" },
        onSignOutOthers = { did += "others" },
        onDelete = { did += "to delete" }
    )
    private val onDelete = DeleteAccountCallbacks(
        onExport = { did += "export" },
        onDelete = { did += "delete" },
        onSignInAgain = { did += "again" }
    )

    private fun show(screen: @Composable () -> Unit) = compose.setContent { AaruTheme { screen() } }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    private fun inDialog(text: String) = compose.onNode(hasText(text) and hasAnyAncestor(isDialog()))

    @Test
    fun `signing out happens at once`() {
        show { AccountScreen(AccountState(), onAccount) }
        button("Sign out").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(listOf("sign out"), did)
    }

    @Test
    fun `other devices are asked about first`() {
        show { AccountScreen(AccountState(), onAccount) }
        button("Sign out of other devices").performClick()
        inDialog("Cancel").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(emptyList<String>(), did)
        button("Sign out of other devices").performClick()
        inDialog("Sign out other devices").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(listOf("others"), did)
    }

    @Test
    fun `the page says what came of the other devices`() {
        show { AccountScreen(AccountState(others = OtherDevices.SignedOut), onAccount) }
        compose.onNodeWithText("Done. Your other devices are signed out.").assertExists()
    }

    @Test
    fun `other devices still signed in are said to be`() {
        show { AccountScreen(AccountState(others = OtherDevices.Failed(CallResult.Offline)), onAccount) }
        compose
            .onNodeWithText("Your other devices were not signed out. Aaru could not reach the server.")
            .assertExists()
        button("Sign out of other devices").assertIsEnabled()
    }

    @Test
    fun `an account is asked about before it is deleted`() {
        show { DeleteAccountScreen(DeleteAccountState.Ready, onDelete) }
        button("Delete account").performClick()
        compose.onNodeWithText("This cannot be undone.").assertExists()
        inDialog("Keep it").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(emptyList<String>(), did)
        button("Delete account").performClick()
        inDialog("Delete account and library").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        assertEquals(listOf("delete"), did)
    }

    @Test
    fun `an account being deleted is not deleted twice`() {
        show { DeleteAccountScreen(DeleteAccountState.Deleting, onDelete) }
        button("Delete account").assertIsNotEnabled()
    }

    @Test
    fun `an old session is offered to sign in again`() {
        show { DeleteAccountScreen(DeleteAccountState.SignInAgain, onDelete) }
        compose.onNodeWithText("For your safety, sign in again, then delete your account.").assertExists()
        button("Sign in again").performClick()
        assertEquals(listOf("again"), did)
    }

    @Test
    fun `a failure says why, in the server's words when it has some`() {
        show { DeleteAccountScreen(DeleteAccountState.Failed(CallResult.Refused("Not now.")), onDelete) }
        compose.onNodeWithText("Not now.").assertExists()
        button("Sign in again").assertDoesNotExist()
        button("Delete account").assertIsEnabled()
    }

    @Test
    fun `a copy of everything is offered before the account goes`() {
        show { DeleteAccountScreen(DeleteAccountState.Ready, onDelete) }
        button("Export your data first").performClick()
        assertEquals(listOf("export"), did)
    }

    @Test
    fun `everything or the library is exported, one at a time`() {
        val asked = mutableListOf<ExportFormat>()
        var state by mutableStateOf(ExportState())
        show { YourDataScreen(state, SharingState(), YourDataCallbacks(onExport = { asked += it })) }
        button("Everything (JSON)").performClick()
        button("Library spreadsheet (CSV)").performClick()
        assertEquals(listOf(ExportFormat.Everything, ExportFormat.Library), asked)
        state = ExportState(making = ExportFormat.Library)
        button("Everything (JSON)").assertIsNotEnabled()
        button("Library spreadsheet (CSV)").assertIsNotEnabled()
    }

    @Test
    fun `the page says what came of an export`() {
        var state by mutableStateOf(ExportState(came = Exported.Saved))
        show { YourDataScreen(state, SharingState(), YourDataCallbacks()) }
        compose.onNodeWithText("Saved.").assertExists()
        state = ExportState(came = Exported.NotMade(CallResult.Offline))
        compose.onNodeWithText("The export could not be made. Aaru could not reach the server.").assertExists()
        state = ExportState(came = Exported.NotSaved)
        compose.onNodeWithText("The export was not saved. Try again.").assertExists()
    }
}

package app.aaru.feature.settings

import app.aaru.data.CallResult
import app.aaru.data.account.Account
import app.aaru.data.account.Deletion
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelsTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class Asked : Account {
        val calls = mutableListOf<String>()
        var gate = CompletableDeferred(Unit)
        var others: CallResult<Unit> = CallResult.Done(Unit)
        var deletion: CallResult<Deletion> = CallResult.Done(Deletion.Deleted)

        override suspend fun signOut() {
            calls += "sign out"
            gate.await()
        }

        override suspend fun signOutOthers(): CallResult<Unit> {
            calls += "others"
            gate.await()
            return others
        }

        override suspend fun delete(): CallResult<Deletion> {
            calls += "delete"
            gate.await()
            return deletion
        }
    }

    private val account = Asked()

    @Test
    fun `signing out is asked for once`() = runTest(main.dispatcher) {
        val model = AccountViewModel(account)
        account.gate = CompletableDeferred()
        model.signOut()
        model.signOut()
        assertEquals(AccountState(signingOut = true), model.state.value)
        assertEquals(listOf("sign out"), account.calls)
    }

    @Test
    fun `other devices are signed out once, and the page says when they are`() = runTest(main.dispatcher) {
        val model = AccountViewModel(account)
        account.gate = CompletableDeferred()
        model.signOutOthers()
        model.signOutOthers()
        assertEquals(AccountState(others = OtherDevices.SigningOut), model.state.value)
        account.gate.complete(Unit)
        assertEquals(AccountState(others = OtherDevices.SignedOut), model.state.value)
        assertEquals(listOf("others"), account.calls)
    }

    @Test
    fun `other devices that were not signed out are not said to be`() = runTest(main.dispatcher) {
        val model = AccountViewModel(account)
        account.others = CallResult.Offline
        model.signOutOthers()
        assertEquals(AccountState(others = OtherDevices.Failed(CallResult.Offline)), model.state.value)
    }

    @Test
    fun `the account is deleted once`() = runTest(main.dispatcher) {
        val model = DeleteAccountViewModel(account)
        account.gate = CompletableDeferred()
        model.delete()
        model.delete()
        assertEquals(DeleteAccountState.Deleting, model.state.value)
        assertEquals(listOf("delete"), account.calls)
    }

    @Test
    fun `an old session is asked to sign in again, which signs it out`() = runTest(main.dispatcher) {
        val model = DeleteAccountViewModel(account)
        account.deletion = CallResult.Done(Deletion.SignInAgain)
        model.delete()
        assertEquals(DeleteAccountState.SignInAgain, model.state.value)
        model.signInAgain()
        assertEquals(listOf("delete", "sign out"), account.calls)
    }

    @Test
    fun `an account that was not deleted can be tried again`() = runTest(main.dispatcher) {
        val model = DeleteAccountViewModel(account)
        val why = CallResult.Refused("Not now.")
        account.deletion = why
        model.delete()
        assertEquals(DeleteAccountState.Failed(why), model.state.value)
        model.delete()
        assertEquals(listOf("delete", "delete"), account.calls)
    }
}

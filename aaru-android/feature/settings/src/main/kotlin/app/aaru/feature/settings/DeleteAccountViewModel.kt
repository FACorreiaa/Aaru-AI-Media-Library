package app.aaru.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.CallResult
import app.aaru.data.account.Account
import app.aaru.data.account.Deletion
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface DeleteAccountState {
    data object Ready : DeleteAccountState

    /** Once it is gone, so is the signed-in app, and this page with it. */
    data object Deleting : DeleteAccountState

    /** Nothing was deleted: this session is too old to. */
    data object SignInAgain : DeleteAccountState

    data class Failed(val why: CallResult.Failure) : DeleteAccountState
}

@HiltViewModel
internal class DeleteAccountViewModel @Inject constructor(private val account: Account) : ViewModel() {
    private val held = MutableStateFlow<DeleteAccountState>(DeleteAccountState.Ready)
    val state: StateFlow<DeleteAccountState> = held.asStateFlow()

    fun delete() {
        if (held.value == DeleteAccountState.Deleting) return
        held.value = DeleteAccountState.Deleting
        viewModelScope.launch {
            when (val answer = account.delete()) {
                is CallResult.Failure -> held.value = DeleteAccountState.Failed(answer)

                is CallResult.Done -> when (answer.value) {
                    Deletion.Deleted -> Unit
                    Deletion.SignInAgain -> held.value = DeleteAccountState.SignInAgain
                }
            }
        }
    }

    /** Signing in starts at Welcome, so this signs out. */
    fun signInAgain() {
        viewModelScope.launch { account.signOut() }
    }
}

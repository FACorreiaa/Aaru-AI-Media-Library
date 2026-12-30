package app.aaru.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.CallResult
import app.aaru.data.account.Account
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The account's other sessions, as far as this page has asked about them. */
internal sealed interface OtherDevices {
    data object Untouched : OtherDevices

    data object SigningOut : OtherDevices

    data object SignedOut : OtherDevices

    data class Failed(val why: CallResult.Failure) : OtherDevices
}

internal data class AccountState(val signingOut: Boolean = false, val others: OtherDevices = OtherDevices.Untouched)

@HiltViewModel
internal class AccountViewModel @Inject constructor(private val account: Account) : ViewModel() {
    private val held = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = held.asStateFlow()

    /** The whole signed-in app goes away when it is done, this page with it. */
    fun signOut() {
        if (held.value.signingOut) return
        held.update { it.copy(signingOut = true) }
        viewModelScope.launch { account.signOut() }
    }

    fun signOutOthers() {
        if (held.value.others == OtherDevices.SigningOut) return
        held.update { it.copy(others = OtherDevices.SigningOut) }
        viewModelScope.launch {
            val answer = account.signOutOthers()
            held.update {
                it.copy(
                    others = if (answer is CallResult.Failure) OtherDevices.Failed(answer) else OtherDevices.SignedOut
                )
            }
        }
    }
}

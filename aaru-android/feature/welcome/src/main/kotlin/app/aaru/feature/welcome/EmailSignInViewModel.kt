package app.aaru.feature.welcome

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.aaru.data.CallResult
import app.aaru.data.auth.EmailAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [sentTo] is the address a code went to: null while the address is still being asked for. */
internal data class EmailSignInState(
    val sentTo: String? = null,
    val working: Boolean = false,
    val problem: SignInProblem? = null
)

internal sealed interface SignInProblem {
    data class Refused(val message: String) : SignInProblem

    data object Offline : SignInProblem

    data object Unknown : SignInProblem
}

/**
 * Email a code, then sign in with it. What is typed stays in the screen. The address a code went to
 * is saved, because reading the code means leaving for the mail app, and Android may end this one.
 */
@HiltViewModel
internal class EmailSignInViewModel @Inject constructor(
    private val auth: EmailAuth,
    private val saved: SavedStateHandle
) : ViewModel() {
    private val current = MutableStateFlow(EmailSignInState(sentTo = saved[SENT_TO]))
    private var running: Job? = null

    val state: StateFlow<EmailSignInState> = current.asStateFlow()

    fun sendCode(email: String) = run({ auth.sendCode(email) }) { sent(email) }

    fun signIn(code: String) {
        val email = current.value.sentTo ?: return
        // Signed in: the app takes over, and the next sign-in starts from the beginning.
        run({ auth.signIn(email, code) }) { sent(null) }
    }

    /** Back to asking for the address. What is under way no longer counts. */
    fun startOver() {
        running?.cancel()
        sent(null)
    }

    private fun sent(email: String?) {
        saved[SENT_TO] = email
        current.value = EmailSignInState(sentTo = email)
    }

    private fun run(call: suspend () -> CallResult<Unit>, done: () -> Unit) {
        if (current.value.working) return
        current.update { it.copy(working = true, problem = null) }
        running = viewModelScope.launch {
            when (val result = call()) {
                is CallResult.Done -> done()
                is CallResult.Refused -> failed(result.message?.let(SignInProblem::Refused) ?: SignInProblem.Unknown)
                CallResult.Offline -> failed(SignInProblem.Offline)
            }
        }
    }

    private fun failed(problem: SignInProblem) = current.update { it.copy(working = false, problem = problem) }

    private companion object {
        const val SENT_TO = "sentTo"
    }
}

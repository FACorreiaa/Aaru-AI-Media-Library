package app.aaru.feature.welcome

import androidx.lifecycle.SavedStateHandle
import app.aaru.data.CallResult
import app.aaru.data.auth.EmailAuth
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class EmailSignInViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private class Auth : EmailAuth {
        val asked = mutableListOf<String>()
        var answer = CompletableDeferred<CallResult<Unit>>()

        override suspend fun sendCode(email: String): CallResult<Unit> {
            asked += "send $email"
            return answer.await()
        }

        override suspend fun signIn(email: String, code: String): CallResult<Unit> {
            asked += "$email $code"
            return answer.await()
        }
    }

    private val auth = Auth()
    private val saved = SavedStateHandle()
    private val model = EmailSignInViewModel(auth, saved)

    private fun answer(result: CallResult<Unit>) {
        auth.answer.complete(result)
        auth.answer = CompletableDeferred()
    }

    @Test
    fun `sends a code, and the next step outlives the app`() {
        model.sendCode("a@b.example")
        model.sendCode("a@b.example")
        assertEquals(EmailSignInState(working = true), model.state.value)
        assertEquals("a second tap sends nothing", listOf("send a@b.example"), auth.asked)
        answer(CallResult.Done(Unit))
        assertEquals(EmailSignInState(sentTo = "a@b.example"), model.state.value)
        assertEquals("a@b.example", EmailSignInViewModel(auth, saved).state.value.sentTo)
    }

    @Test
    fun `a failure says why and can be tried again`() {
        model.sendCode("a@b.example")
        answer(CallResult.Offline)
        assertEquals(EmailSignInState(problem = SignInProblem.Offline), model.state.value)
        model.sendCode("a@b.example")
        assertNull("trying again clears it", model.state.value.problem)
        answer(CallResult.Done(Unit))
        model.signIn("111111")
        answer(CallResult.Refused("Wrong."))
        assertEquals(EmailSignInState("a@b.example", problem = SignInProblem.Refused("Wrong.")), model.state.value)
        model.signIn("222222")
        answer(CallResult.Refused(null))
        assertEquals(SignInProblem.Unknown, model.state.value.problem)
    }

    @Test
    fun `after signing in, the next sign-in starts from the beginning`() {
        model.sendCode("a@b.example")
        answer(CallResult.Done(Unit))
        model.signIn("123456")
        answer(CallResult.Done(Unit))
        assertEquals(listOf("send a@b.example", "a@b.example 123456"), auth.asked)
        assertEquals(EmailSignInState(), model.state.value)
        assertNull(saved["sentTo"])
    }

    @Test
    fun `a code that arrives after cancelling changes nothing`() {
        model.sendCode("a@b.example")
        model.startOver()
        answer(CallResult.Done(Unit))
        assertEquals(EmailSignInState(), model.state.value)
    }
}

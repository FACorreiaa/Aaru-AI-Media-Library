package app.aaru.data.auth

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.MagicLinkRequest
import app.aaru.api.generated.models.MagicLinkVerifyRequest
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.session.SessionManager
import javax.inject.Inject

/** Signing in with an emailed code. */
public interface EmailAuth {
    /** Emails a six-digit code. The answer is the same whether or not the address has an account. */
    public suspend fun sendCode(email: String): CallResult<Unit>

    /** Signs in with the emailed code, which makes the account the first time. */
    public suspend fun signIn(email: String, code: String): CallResult<Unit>
}

/** Sign-in against `/v1/auth`. [SessionManager] holds the session it leads to, and ends it. */
internal class AuthRepository @Inject constructor(private val api: DefaultApi, private val session: SessionManager) :
    EmailAuth {
    override suspend fun sendCode(email: String): CallResult<Unit> =
        call({ api.requestMagicLink(MagicLinkRequest(email)) }) { }

    override suspend fun signIn(email: String, code: String): CallResult<Unit> =
        call({ api.verifyMagicLink(MagicLinkVerifyRequest(email = email, code = code)) }) { response ->
            response.body()?.let(session::signIn)
        }
}

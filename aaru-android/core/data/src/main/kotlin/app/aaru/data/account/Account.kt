package app.aaru.data.account

import app.aaru.api.generated.DefaultApi
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.di.ApplicationScope
import app.aaru.data.session.SessionManager
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async

/** What the server made of a wish to delete the account. */
public enum class Deletion {
    /** It is gone, and this device has forgotten it. */
    Deleted,

    /** Nothing was deleted: only a session made in the last ten minutes may. */
    SignInAgain
}

/** The signed-in account, and the ways to leave it. */
public interface Account {
    /** Always ends here, and on the server when it can be reached. */
    public suspend fun signOut()

    /** Ends every other session of the account. This one stays. */
    public suspend fun signOutOthers(): CallResult<Unit>

    /** Deletes the account and everything in it, for good. A [CallResult.Failure] leaves it as it was. */
    public suspend fun delete(): CallResult<Deletion>
}

internal class AccountRepository @Inject constructor(
    private val api: DefaultApi,
    private val session: SessionManager,
    @param:ApplicationScope private val scope: CoroutineScope
) : Account {
    override suspend fun signOut(): Unit = session.signOut()

    override suspend fun signOutOthers(): CallResult<Unit> = call({ api.signOutOtherDevices() }) { }

    override suspend fun delete(): CallResult<Deletion> = scope
        // In the app's scope: whoever leaves the page while the server deletes is still signed out after it.
        .async {
            val answer = call(
                { api.deleteAccount() },
                refused = { if (it.code == "reauth_required") Deletion.SignInAgain else null }
            ) { Deletion.Deleted }
            if (answer == CallResult.Done(Deletion.Deleted)) session.forget()
            answer
        }.await()
}

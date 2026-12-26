package app.aaru.data.imports

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.TraktConnectRequest
import app.aaru.api.generated.models.TraktConnection
import app.aaru.data.CallResult
import app.aaru.data.call
import app.aaru.data.library.ShelfWrites
import app.aaru.data.session.SessionScoped
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The user's own Trakt account (IMP-002). The server holds its tokens, and the app only opens Trakt's page. */
public interface TraktAccount {
    /** Null until it was read. */
    public val connection: Flow<TraktConnection?>

    /** Trakt's page was left without connecting, and not because the user said no there. */
    public val failures: Flow<Unit>

    public suspend fun refresh()

    /** The page where the user says yes. It leads back to [RETURN]. */
    public suspend fun page(): CallResult<String>

    public suspend fun disconnect(): CallResult<Unit>

    /** The browser came back to [RETURN] with this [result]. Anyone can say so: only the server knows if it is true. */
    public fun returned(result: String?)

    public companion object {
        /** The app's manifest names it too. */
        public const val RETURN: String = "aaru://settings/trakt"
    }
}

@Singleton
internal class TraktRepository @Inject constructor(private val api: DefaultApi, private val writes: ShelfWrites) :
    TraktAccount,
    SessionScoped {
    private data class Held(val session: Int = 0, val connection: TraktConnection? = null)

    private val held = MutableStateFlow(Held())
    private val failed = Channel<Unit>(Channel.CONFLATED)

    /** So that a read that began before a disconnect does not end after it. */
    private val turn = Mutex()

    override val connection: Flow<TraktConnection?> = held.map { it.connection }.distinctUntilChanged()
    override val failures: Flow<Unit> = failed.receiveAsFlow()

    override suspend fun refresh(): Unit = turn.withLock {
        val session = held.value.session
        val answer = call({ api.getTraktConnection() }) { it.body() }
        if (answer is CallResult.Done) keep(session, answer.value)
    }

    override suspend fun page(): CallResult<String> {
        failed.tryReceive()
        return call({ api.connectTrakt(TraktConnectRequest(TraktAccount.RETURN)) }) { it.body()?.authorizeUrl }
    }

    override suspend fun disconnect(): CallResult<Unit> = writes.outlivingTheScreen {
        turn.withLock {
            val session = held.value.session
            call({ api.disconnectTrakt() }) { }.also {
                if (it is CallResult.Done) keep(session, TraktConnection(connected = false))
            }
        }
    }

    override fun returned(result: String?) {
        if (result == "failed") failed.trySend(Unit)
    }

    private fun keep(session: Int, connection: TraktConnection) =
        held.update { if (it.session == session) it.copy(connection = connection) else it }

    override fun reset() {
        held.update { Held(it.session + 1) }
        failed.tryReceive()
    }
}

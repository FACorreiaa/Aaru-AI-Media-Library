package app.aaru.data.session

import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.models.Session
import app.aaru.data.di.ApplicationScope
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The one signed-in session (iOS: `SessionStore` with `AppServices.signedOut`). It holds the token
 * the network layer reads, and when a session ends it has every [SessionScoped] forget its user.
 *
 * [api] and [scoped] are providers because both are built on this class.
 */
@Singleton
public class SessionManager @Inject internal constructor(
    private val store: TokenStore,
    private val api: Provider<DefaultApi>,
    private val scoped: Provider<Set<@JvmSuppressWildcards SessionScoped>>,
    @param:ApplicationScope private val scope: CoroutineScope
) {
    private val current = MutableStateFlow<SessionState>(SessionState.Loading)
    private val lock = Any()

    /** Keeps writes to the store in the order they were asked for. */
    private val writes = Mutex()

    /** Read on every request, from OkHttp's threads. */
    @Volatile
    public var token: String? = null
        private set

    public val state: StateFlow<SessionState> = current.asStateFlow()

    init {
        scope.launch {
            val stored = writes.withLock { store.read() }
            synchronized(lock) {
                if (current.value == SessionState.Loading) {
                    token = stored
                    current.value = if (stored == null) SessionState.SignedOut() else SessionState.SignedIn
                }
            }
        }
    }

    public fun signIn(session: Session) {
        synchronized(lock) {
            token = session.token
            current.value = SessionState.SignedIn
        }
        scope.launch { persist() }
    }

    /**
     * Ends the session on the server when it can, and always on this device: when this returns,
     * the token is off the disk too.
     */
    public suspend fun signOut() {
        // In the app's scope: leaving the screen that asked does not leave it half done.
        scope
            .launch {
                withTimeoutOrNull(SERVER_WAIT) {
                    try {
                        api.get().signOut()
                    } catch (_: IOException) {
                        // Offline. The session ends here all the same.
                    }
                }
                end(byServer = false)
                persist()
            }.join()
    }

    /** The server refused [rejected]. One that is no longer the session's says nothing about it. */
    internal fun rejected(rejected: String) {
        if (rejected != token) return
        end(byServer = true, only = rejected)
        scope.launch { persist() }
    }

    private fun end(byServer: Boolean, only: String? = null) {
        synchronized(lock) {
            if (only != null && only != token) return
            val hadSession = token != null
            token = null
            if (hadSession) scoped.get().forEach(SessionScoped::reset)
            current.value = SessionState.SignedOut(endedByServer = byServer)
        }
    }

    /** Writes whatever the token is by the time the store is free, so the last change wins. */
    private suspend fun persist() {
        writes.withLock {
            try {
                token?.let { store.save(it) } ?: store.clear()
            } catch (_: IOException) {
                // This run keeps its session; the next launch asks to sign in again.
            } catch (_: GeneralSecurityException) {
                // As above: the Keystore refused.
            }
        }
    }

    private companion object {
        val SERVER_WAIT = 5.seconds
    }
}

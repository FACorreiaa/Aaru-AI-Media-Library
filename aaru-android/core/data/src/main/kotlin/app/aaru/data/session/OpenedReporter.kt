package app.aaru.data.session

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.aaru.api.generated.DefaultApi
import app.aaru.api.generated.DefaultApi.ClientRequestMALPull
import app.aaru.data.sports.SportsHere
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Tells the server the app was opened or came back to the front: it reads a connected MyAnimeList
 * back soon (SCR-010) and counts today as a day Aaru was used on Android (OBS-001). Never from a
 * widget or background work. A failure is dropped. It also asks whether the server has Sports, which
 * More lists only then.
 */
public class OpenedReporter @Inject internal constructor(
    private val session: SessionManager,
    private val api: DefaultApi,
    private val sports: SportsHere
) {
    /** [app] is the process's lifecycle, so turning the phone is not a new open. */
    public fun start(app: LifecycleOwner) {
        app.lifecycleScope.launch {
            app.repeatOnLifecycle(Lifecycle.State.STARTED) {
                session.state.collectLatest { if (it == SessionState.SignedIn) report() }
            }
        }
    }

    private suspend fun report() = coroutineScope {
        launch { sports.look() }
        // Offline, this open goes uncounted.
        attempt { api.requestMALPull(ClientRequestMALPull.android) }
    }
}

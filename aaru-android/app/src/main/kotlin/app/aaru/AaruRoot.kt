package app.aaru

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.firstrun.FirstRunStands
import app.aaru.data.session.SessionState
import app.aaru.feature.welcome.WelcomeRoute
import app.aaru.navigation.AaruNavigation
import app.aaru.navigation.FirstRunNavigation
import app.aaru.navigation.LinkInbox

/**
 * Routes on the session: Welcome signed out, the app signed in, plain paper while it is read. A new account
 * has its [firstRun] before the app, and what [links] holds waits for both.
 */
@Composable
fun AaruRoot(session: SessionState, firstRun: FirstRun, links: LinkInbox, modifier: Modifier = Modifier) {
    Surface(modifier) {
        when (session) {
            SessionState.Loading -> Unit
            is SessionState.SignedOut -> WelcomeRoute(endedByServer = session.endedByServer)
            SessionState.SignedIn -> SignedIn(firstRun, links)
        }
    }
}

@Composable
private fun SignedIn(firstRun: FirstRun, links: LinkInbox) {
    val standing by firstRun.standing.collectAsStateWithLifecycle()
    LaunchedEffect(firstRun) { firstRun.check() }
    when (standing.firstRun) {
        FirstRunStands.Checking -> Unit
        FirstRunStands.Pending -> FirstRunNavigation()
        FirstRunStands.Done -> AaruNavigation(links)
    }
}

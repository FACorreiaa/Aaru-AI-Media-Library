package app.aaru

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.aaru.data.session.SessionState
import app.aaru.feature.welcome.WelcomeRoute
import app.aaru.navigation.AaruNavigation

/** Routes on the session: Welcome signed out, the app signed in, plain paper while it is read. */
@Composable
fun AaruRoot(session: SessionState, modifier: Modifier = Modifier) {
    Surface(modifier) {
        when (session) {
            SessionState.Loading -> Unit
            is SessionState.SignedOut -> WelcomeRoute(endedByServer = session.endedByServer)
            SessionState.SignedIn -> AaruNavigation()
        }
    }
}

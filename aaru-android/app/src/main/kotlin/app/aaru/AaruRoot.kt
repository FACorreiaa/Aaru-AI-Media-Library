package app.aaru

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaru.data.firstrun.FirstRun
import app.aaru.data.firstrun.FirstRunStands
import app.aaru.data.session.SessionState
import app.aaru.feature.discover.ConcertFace
import app.aaru.feature.share.SharedFaces
import app.aaru.feature.share.SiteLinkPlaces
import app.aaru.feature.share.SiteLinkSheet
import app.aaru.feature.sports.SportEventFace
import app.aaru.feature.welcome.WelcomeRoute
import app.aaru.navigation.AaruNavigation
import app.aaru.navigation.FirstRunNavigation
import app.aaru.navigation.LinkDoor
import app.aaru.navigation.LinkInbox
import app.aaru.rules.AppLink

/**
 * Routes on the session: Welcome signed out, the app signed in, plain paper while it is read. A new account
 * has its [firstRun] before the app, and a place that [links] holds waits for both. An invite or a share
 * opens over all of it, and then the first run waits for the next launch.
 */
@Composable
fun AaruRoot(session: SessionState, firstRun: FirstRun, links: LinkInbox, modifier: Modifier = Modifier) {
    val door = rememberSaveable(saver = LinkDoor.Saver) { LinkDoor() }
    val came by links.site.collectAsStateWithLifecycle()
    LaunchedEffect(session, came) {
        if (session == SessionState.Loading) return@LaunchedEffect
        door.follow(session, came)
        came?.let(links::siteDone)
        if (session == SessionState.SignedIn && door.open != null) firstRun.putOff()
    }
    Surface(modifier) {
        when (session) {
            SessionState.Loading -> Unit
            is SessionState.SignedOut -> WelcomeRoute(endedByServer = session.endedByServer)
            SessionState.SignedIn -> SignedIn(firstRun, links)
        }
    }
    if (session != SessionState.Loading) SiteLinks(door, session == SessionState.SignedIn, links)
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

@Composable
private fun SiteLinks(door: LinkDoor, signedIn: Boolean, links: LinkInbox) {
    val open = door.open ?: return
    val places = remember(door, links) {
        val leadTo = { place: AppLink ->
            door.close()
            links.open(place)
        }
        SiteLinkPlaces(
            onClose = door::close,
            onSignIn = door::signInFirst,
            onTitle = { leadTo(AppLink.Title(it)) },
            onEvent = { leadTo(AppLink.Sport(it)) }
        )
    }
    SiteLinkSheet(open, signedIn, faces, places)
}

/** Features do not know each other, so the app says how a shared match and a shared concert look. */
private val faces = SharedFaces(
    event = { SportEventFace(it) },
    concert = { concert, onTickets -> ConcertFace(concert, onTickets) }
)

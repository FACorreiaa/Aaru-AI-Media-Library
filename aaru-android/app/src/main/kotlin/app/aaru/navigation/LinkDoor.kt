package app.aaru.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.aaru.data.session.SessionState
import app.aaru.rules.SiteLink

/**
 * Which invite or share is open, and which one waits for sign-in. A share opens signed in or not; an invite needs
 * an account. What was open or waiting goes with the user who signs out.
 */
@Stable
internal class LinkDoor(open: SiteLink? = null, waiting: SiteLink? = null) {
    var open by mutableStateOf(open)
        private set

    var waiting by mutableStateOf(waiting)
        private set

    /** Not saved: a device that opens signed out has not just been signed out. */
    private var wasSignedIn = false

    /** Goes by the [session], and takes in the link that [came]. Nothing moves while the session is being read. */
    fun follow(session: SessionState, came: SiteLink?) {
        when (session) {
            SessionState.Loading -> return
            SessionState.SignedIn -> signedIn()
            is SessionState.SignedOut -> signedOut()
        }
        when (came) {
            null -> Unit
            is SiteLink.Share -> open = came
            is SiteLink.Invite -> if (wasSignedIn) open = came else waiting = came
        }
    }

    private fun signedIn() {
        wasSignedIn = true
        waiting?.let { open = it }
        waiting = null
    }

    private fun signedOut() {
        if (wasSignedIn) {
            open = null
            waiting = null
        } else if (open is SiteLink.Invite) {
            // The session ended while the app was closed.
            waiting = open
            open = null
        }
        wasSignedIn = false
    }

    fun close() {
        open = null
    }

    /** Closes the page, and opens it again as [link] once somebody has signed in. */
    fun signInFirst(link: SiteLink) {
        open = null
        waiting = link
    }

    companion object {
        /** Somebody who goes to their mail for the code to sign in with may come back to an app started anew. */
        val Saver: Saver<LinkDoor, Any> = listSaver(
            save = { listOf(it.open.written(), it.waiting.written()) },
            restore = { (open, waiting) -> LinkDoor(open.read(), waiting.read()) }
        )

        private fun SiteLink?.written(): String = when (this) {
            null -> ""
            is SiteLink.Invite -> "i$code"
            is SiteLink.Share -> if (add) "a$code" else "s$code"
        }

        private fun String.read(): SiteLink? = when (firstOrNull()) {
            'i' -> SiteLink.Invite(drop(1))
            's' -> SiteLink.Share(drop(1))
            'a' -> SiteLink.Share(drop(1), add = true)
            else -> null
        }
    }
}

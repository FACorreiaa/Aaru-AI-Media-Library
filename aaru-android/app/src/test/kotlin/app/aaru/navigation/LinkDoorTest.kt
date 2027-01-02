package app.aaru.navigation

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.aaru.data.session.SessionState
import app.aaru.rules.SiteLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LinkDoorTest {
    @get:Rule
    val compose = createComposeRule()

    private val invite = SiteLink.Invite("Ab3dE9")
    private val share = SiteLink.Share("Xy7zQ1")
    private val signedOut = SessionState.SignedOut()

    @Test
    fun `an invite waits for sign-in, and then opens`() {
        val door = LinkDoor()
        door.follow(SessionState.Loading, invite)
        assertNull("the session is not read yet", door.waiting)
        door.follow(signedOut, invite)
        door.follow(signedOut, null)
        assertNull(door.open)
        door.follow(SessionState.SignedIn, null)
        assertEquals(invite, door.open)
        assertNull(door.waiting)
    }

    @Test
    fun `signed in, both open at once, and the newest one counts`() {
        val door = LinkDoor()
        door.follow(SessionState.SignedIn, invite)
        assertEquals(invite, door.open)
        door.follow(SessionState.SignedIn, share)
        assertEquals(share, door.open)
        door.close()
        door.follow(SessionState.SignedIn, null)
        assertNull(door.open)
    }

    @Test
    fun `a share opens signed out, and comes back after sign-in only when it was asked to`() {
        val door = LinkDoor()
        door.follow(signedOut, share)
        assertEquals(share, door.open)
        door.close()
        door.follow(SessionState.SignedIn, null)
        assertNull(door.open)

        val asked = LinkDoor()
        asked.follow(signedOut, share)
        asked.signInFirst(share.copy(add = true))
        assertNull(asked.open)
        asked.follow(SessionState.SignedIn, null)
        assertEquals(share.copy(add = true), asked.open)
    }

    @Test
    fun `signing out closes what was open, and a link that comes then is the next user's`() {
        val door = LinkDoor()
        door.follow(SessionState.SignedIn, share)
        door.follow(signedOut, invite)
        assertNull(door.open)
        assertEquals(invite, door.waiting)
    }

    @Test
    fun `what was open or waiting is still there when Android started the app anew`() {
        val app = StateRestorationTester(compose)
        lateinit var door: LinkDoor
        app.setContent { door = rememberSaveable(saver = LinkDoor.Saver) { LinkDoor() } }
        compose.runOnIdle {
            door.follow(signedOut, invite)
            door.follow(signedOut, share)
        }
        app.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertEquals(share, door.open)
            assertEquals(invite, door.waiting)
            door.follow(signedOut, null)
            assertEquals("nobody signed out", share, door.open)
            door.signInFirst(share.copy(add = true))
        }
        app.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertNull(door.open)
            assertEquals(share.copy(add = true), door.waiting)
        }
    }

    @Test
    fun `an open invite waits again when its session ended while the app was closed`() {
        val door = LinkDoor(open = invite)
        door.follow(signedOut, null)
        assertNull(door.open)
        assertEquals(invite, door.waiting)
    }
}

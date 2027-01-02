package app.aaru.feature.share

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.aaru.api.generated.models.InvitePreview
import app.aaru.api.generated.models.InviteRedemption
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ShareKind
import app.aaru.api.generated.models.SharePreview
import app.aaru.data.CallResult
import app.aaru.design.AaruTheme
import app.aaru.rules.ShareLoadFailure
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1400dp-420dpi")
class LinkPagesTest {
    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()
    private val handle = TextFieldState()
    private val onShare = ShareCallbacks(
        onRetry = { did += "retry" },
        onAdd = { did += "add" },
        onSignIn = { did += "sign in $it" },
        onTitle = { did += "title $it" },
        onEvent = { did += "event $it" },
        onWeb = { did += "web $it" }
    )
    private val onInvite = InviteCallbacks(
        onRetry = { did += "retry" },
        onAddTitle = { did += "adds $it" },
        onAccept = { did += "accept ${handle.text}" },
        onClose = { did += "close" }
    )
    private val faces = SharedFaces(
        event = { Text("Face of ${it.name}") },
        concert = { concert, onTickets ->
            TextButton({ onTickets(concert.url) }) { Text("Tickets for ${concert.name}") }
        }
    )

    private fun show(content: @Composable () -> Unit) = compose.setContent { AaruTheme { SheetPage(content) } }

    private fun share(state: ShareState) = show { SharePage("Ab3dE9", state, faces, onShare) }

    private fun invite(state: InviteState) = show { InvitePage(state, handle, onInvite) }

    private fun shows(vararg texts: String) = texts.forEach { compose.onNodeWithText(it).assertIsDisplayed() }

    private fun tap(text: String) = compose.onNodeWithText(text).performClick()

    private fun lacks(text: String) = compose.onNodeWithText(text).assertDoesNotExist()

    @Test
    fun `signed out, a title shows with a way to keep it after sign-in, and nobody's name`() {
        share(ShareState(signedIn = false, sharedTitle))
        shows("Arrival", "Film · 2016")
        lacks("From Ana Sousa")
        tap("Add to my Aaru")
        tap("What is Aaru?")
        assertEquals(listOf("sign in true", "web https://aaruapp.com/"), did)
    }

    @Test
    fun `a friend's share says who it is from and what they wrote, and one tap plans it`() {
        share(ShareState(signedIn = true, sharedByAna))
        shows("From Ana Sousa", "“The end of this one!”")
        tap("Add to Plan to watch")
        assertEquals(listOf("add"), did)
    }

    @Test
    fun `a title that is theirs says so, and opens`() {
        share(ShareState(true, sharedTitle.copy(libraryItemId = UUID(0, 7), status = LibraryStatus.finished)))
        shows("In your library · Watched")
        lacks("Add to Plan to watch")
        tap("Open")
        assertEquals(listOf("title ${UUID(0, 7)}"), did)
    }

    @Test
    fun `what was not added says why`() {
        share(ShareState(signedIn = true, sharedTitle, problem = CallResult.Refused("Your library is full.")))
        shows("Your library is full.", "Add to Plan to watch")
    }

    @Test
    fun `a match opens in Sports`() {
        share(ShareState(signedIn = true, sharedMatch, hasSports = true))
        shows("Face of Arsenal vs Chelsea")
        tap("Open in Sports")
        assertEquals(listOf("event 902"), did)
    }

    @Test
    fun `a match on a server without Sports is only shown`() {
        share(ShareState(signedIn = true, sharedMatch))
        shows("Face of Arsenal vs Chelsea")
        lacks("Open in Sports")
    }

    @Test
    fun `signed out, a match and its sport wait for sign-in`() {
        share(ShareState(signedIn = false, sharedMatch))
        tap("Follow sports on Aaru")
        assertEquals(listOf("sign in false"), did)
    }

    @Test
    fun `a concert's tickets open on the web`() {
        share(ShareState(signedIn = false, sharedConcert, noBrowser = true))
        tap("Tickets for Lorde")
        tap("Concerts near you on Aaru")
        assertEquals(listOf("web https://www.ticketmaster.pt/event/E2", "sign in false"), did)
        shows("No app on this phone opens web pages.")
    }

    @Test
    fun `a shared list opens on the web for now`() {
        share(ShareState(signedIn = true, sharedList))
        shows("Dune, in order")
        tap("Open on the web")
        assertEquals(listOf("web https://aaruapp.com/r/Ab3dE9"), did)
    }

    @Test
    fun `a match its provider could not give says so`() {
        share(ShareState(signedIn = true, SharePreview(ShareKind.sportEvent, unavailable = true)))
        shows("This match isn't available right now", "Try the link again later.")
    }

    @Test
    fun `something newer than the app is not a blank page`() {
        share(ShareState(signedIn = true, SharePreview(ShareKind.unknown, unavailable = false)))
        shows("This isn't available right now")
    }

    @Test
    fun `a link that is no good says so, without a way to try again`() {
        share(ShareState(signedIn = true, failed = ShareLoadFailure.Missing))
        shows("This link doesn't work")
        lacks("Try again")
    }

    @Test
    fun `a link that did not load can be tried again`() {
        share(ShareState(signedIn = true, failed = ShareLoadFailure.Retry))
        shows("This link didn't load")
        tap("Try again")
        assertEquals(listOf("retry"), did)
    }

    @Test
    fun `an invite says who sent it and what to read together, and makes friends`() {
        invite(InviteState(invitation, addTitle = false))
        shows("Ana Sousa invited you to Aaru.", "@ana", "“Read Dune with me.”")
        compose.onNodeWithText("Add to my Plan to read").assertIsOff().performClick()
        lacks("Handle")
        tap("Add Ana Sousa as a friend")
        assertEquals(listOf("adds true", "accept "), did)
    }

    @Test
    fun `a user without a handle types one, and is told when it will not do`() {
        invite(InviteState(invitation, needsHandle = true, problem = InviteProblem.BadHandle))
        shows("Choose a handle so Ana Sousa knows it's you", "Use 3–20 letters, numbers or underscores.")
        compose.onNodeWithText("Handle").performTextInput("rui")
        tap("Add Ana Sousa as a friend")
        assertEquals(listOf("accept rui"), did)
    }

    @Test
    fun `an accepted invite says what came of it`() {
        invite(InviteState(invitation, accepted = InviteRedemption(ana, titleAdded = true)))
        shows(
            "You and Ana Sousa are friends",
            "Dune is on your Plan to read. You can now see each other's shelves."
        )
        tap("Done")
        assertEquals(listOf("close"), did)
    }

    @Test
    fun `the sender's own invite is not accepted`() {
        invite(InviteState(invitation.copy(relationship = InvitePreview.Relationship.self)))
        shows("This is your invite")
        lacks("Add Ana Sousa as a friend")
    }

    @Test
    fun `a friend's invite has nothing to accept`() {
        invite(InviteState(invitation.copy(relationship = InvitePreview.Relationship.friend)))
        shows("You and Ana Sousa are already friends")
        lacks("Add Ana Sousa as a friend")
    }

    @Test
    fun `a spent invite says how invites work`() {
        invite(InviteState(failed = ShareLoadFailure.Missing))
        shows(
            "This invite isn't valid anymore",
            "Invites work once and last two weeks. Ask your friend for a new link."
        )
    }

    @Test
    fun `an invite that did not load is not called invalid`() {
        invite(InviteState(failed = ShareLoadFailure.Retry))
        shows("This invite didn't load")
        tap("Try again")
        assertEquals(listOf("retry"), did)
    }
}

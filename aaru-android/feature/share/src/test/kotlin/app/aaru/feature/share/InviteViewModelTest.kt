package app.aaru.feature.share

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.aaru.api.generated.models.InviteRedemption
import app.aaru.data.CallResult
import app.aaru.data.links.LinkAnswer
import app.aaru.rules.ShareLoadFailure
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class InviteViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val links = FakeLinks()

    private fun open() = InviteViewModel("Ab3dE9", links)

    private fun InviteViewModel.acceptAs(typed: String) {
        handle.setTextAndPlaceCursorAtEnd(typed)
        accept()
    }

    @Test
    fun `an invite is accepted once, with its title unless the user says no`() {
        links.gate = CompletableDeferred()
        val model = open()
        assertEquals(invitation, model.state.value.preview)
        repeat(2) { model.accept() }
        assertTrue(model.state.value.working)
        links.gate.complete(Unit)
        assertEquals(listOf("invite Ab3dE9", "accept Ab3dE9 true"), links.asked)
        assertEquals(InviteRedemption(ana, titleAdded = true), model.state.value.accepted)

        val other = open()
        other.addsTitle(false)
        other.accept()
        assertEquals("accept Ab3dE9 false", links.asked.last())
    }

    @Test
    fun `an invite without a title asks for none`() {
        links.invite = LinkAnswer.Found(invitation.copy(title = null))
        open().accept()
        assertEquals("accept Ab3dE9 false", links.asked.last())
    }

    @Test
    fun `a user without a handle chooses one first`() {
        links.hasHandle = CallResult.Done(false)
        val model = open()
        assertTrue(model.state.value.needsHandle)
        model.acceptAs(" ")
        assertEquals(InviteProblem.NoHandle, model.state.value.problem)
        model.acceptAs("a b")
        assertEquals(InviteProblem.BadHandle, model.state.value.problem)
        assertEquals(listOf("invite Ab3dE9"), links.asked)
        links.claimed = CallResult.Refused("That handle is taken.")
        model.acceptAs("rui")
        assertEquals(InviteProblem.NotSaved(links.claimed as CallResult.Failure), model.state.value.problem)
        assertFalse(model.state.value.working)
        links.claimed = CallResult.Done(Unit)
        model.acceptAs("rui_2")
        assertEquals(listOf("claim rui", "claim rui_2", "accept Ab3dE9 true"), links.asked.drop(1))
        assertFalse(model.state.value.needsHandle)
    }

    @Test
    fun `a handle that was saved is not asked for again when the invite then fails`() {
        links.hasHandle = CallResult.Done(false)
        links.accepted = CallResult.Offline
        val model = open()
        model.acceptAs("rui")
        assertEquals(InviteProblem.NotSaved(CallResult.Offline), model.state.value.problem)
        model.accept()
        assertEquals(listOf("claim rui", "accept Ab3dE9 true", "accept Ab3dE9 true"), links.asked.drop(1))
    }

    @Test
    fun `a spent invite is not valid anymore, and one that did not load can be tried again`() {
        links.invite = LinkAnswer.NotFound(404)
        assertEquals(ShareLoadFailure.Missing, open().state.value.failed)
        links.invite = LinkAnswer.NotFound(null)
        val model = open()
        assertEquals(ShareLoadFailure.Retry, model.state.value.failed)
        links.invite = LinkAnswer.Found(invitation)
        links.hasHandle = CallResult.Offline
        model.load()
        assertEquals("the handle decides what to ask", ShareLoadFailure.Retry, model.state.value.failed)
        links.hasHandle = CallResult.Done(true)
        model.load()
        assertNull(model.state.value.failed)
        assertEquals(invitation, model.state.value.preview)
    }
}

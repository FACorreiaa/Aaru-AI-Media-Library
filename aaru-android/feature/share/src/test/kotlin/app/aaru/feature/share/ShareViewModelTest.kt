package app.aaru.feature.share

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.SportSettings
import app.aaru.data.CallResult
import app.aaru.data.links.LinkAnswer
import app.aaru.rules.ShareLoadFailure
import app.aaru.rules.SiteLink
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShareViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val links = FakeLinks()
    private val library = FakeLibrary()
    private val here = FakeHere()

    private fun open(signedIn: Boolean = true, add: Boolean = false) =
        ShareViewModel(SiteLink.Share("Ab3dE9", add), signedIn, links, library, here)

    @Test
    fun `a shared title is shown, and nothing is added by opening it`() {
        val model = open()
        assertEquals(sharedTitle, model.state.value.preview)
        assertEquals(listOf("share Ab3dE9"), links.asked)
        assertEquals(emptyList<String>(), library.added)
    }

    @Test
    fun `only an unknown link is no good, and the rest can be tried again`() {
        links.share = LinkAnswer.NotFound(404)
        assertEquals(ShareLoadFailure.Missing, open().state.value.failed)
        links.share = LinkAnswer.NotFound(null)
        val model = open()
        assertEquals(ShareLoadFailure.Retry, model.state.value.failed)
        links.share = LinkAnswer.Found(sharedTitle)
        model.load()
        assertNull(model.state.value.failed)
        assertEquals(sharedTitle, model.state.value.preview)
    }

    @Test
    fun `a tap plans the title once, and the page then says it is theirs`() {
        library.gate = CompletableDeferred()
        val model = open()
        repeat(2) { model.add() }
        assertTrue(model.state.value.adding)
        library.gate.complete(Unit)
        assertEquals(listOf("Arrival 2016 329865 wishlist"), library.added)
        assertFalse(model.state.value.adding)
        assertEquals(UUID(0, 7), model.state.value.preview?.libraryItemId)
        assertEquals(LibraryStatus.wishlist, model.state.value.preview?.status)
    }

    @Test
    fun `a title that was not added says why, and can be tried again`() {
        library.failure = CallResult.Offline
        val model = open()
        model.add()
        assertEquals(CallResult.Offline, model.state.value.problem)
        assertNull(model.state.value.preview?.libraryItemId)
        library.failure = null
        model.add()
        assertNull(model.state.value.problem)
        assertEquals(UUID(0, 7), model.state.value.preview?.libraryItemId)
    }

    @Test
    fun `what was asked for before signing in is added after it, unless it is theirs already`() {
        open(add = true)
        assertEquals(1, library.added.size)
        links.share = LinkAnswer.Found(sharedTitle.copy(libraryItemId = UUID(0, 9), status = LibraryStatus.finished))
        open(add = true)
        links.share = LinkAnswer.Found(sharedTitle)
        open(signedIn = false, add = true)
        assertEquals(1, library.added.size)
    }

    @Test
    fun `a match leads to Sports where the server has it, for a signed-in user`() {
        links.share = LinkAnswer.Found(sharedMatch)
        assertTrue(open().state.value.hasSports)
        here.setting.value = SportSettings(available = false)
        assertFalse(open().state.value.hasSports)
        here.setting.value = null
        assertFalse(open(signedIn = false).state.value.hasSports)
        assertNull("nothing of an account is asked signed out", here.setting.value)
    }
}

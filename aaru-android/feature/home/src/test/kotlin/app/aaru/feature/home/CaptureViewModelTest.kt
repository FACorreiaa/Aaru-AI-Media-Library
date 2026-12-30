package app.aaru.feature.home

import android.net.Uri
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.aaru.api.generated.models.AISharing
import app.aaru.data.CallResult
import app.aaru.data.imports.CaptureAnswer
import app.aaru.rules.Capture
import app.aaru.shelf.CaptureProblem
import app.aaru.shelf.CaptureViewModel
import app.aaru.shelf.SharingAsk
import app.aaru.testing.MainDispatcherRule
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CaptureViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val captures = FakeCaptures()
    private var sharing = FakeSharing(AISharing.State.allowed)
    private val model by lazy { CaptureViewModel(captures, FakePictures(), sharing) }
    private val state get() = model.state.value

    private fun type(text: String) = model.words.setTextAndPlaceCursorAtEnd(text)

    private fun pick(vararg names: String) = model.add(names.map { Uri.parse("content://pictures/$it") })

    @Test
    fun `what was typed is sent once, and its review opens`() = runTest {
        captures.held = CompletableDeferred()
        type("Dune, Arrival")
        model.send()
        model.send()
        assertTrue(state.sending)
        captures.held?.complete(Unit)
        assertEquals(UUID(8, 1), model.started.first())
        assertEquals(listOf(Capture.Text("Dune, Arrival")), captures.sent)
        assertEquals("", model.words.text.toString())
        assertFalse(state.sending)
    }

    @Test
    fun `nothing typed sends nothing`() {
        type("  \n")
        model.send()
        assertTrue(captures.sent.isEmpty())
    }

    @Test
    fun `without a yes the question comes first, and what was typed waits for it`() {
        sharing = FakeSharing(AISharing.State.unanswered)
        type("Dune")
        model.send()
        assertEquals(SharingAsk(), state.asking)
        assertTrue(captures.sent.isEmpty())
        model.notNow()
        assertNull(state.asking)
        assertEquals("Dune", model.words.text.toString())
        assertTrue("not now is no answer", sharing.answers.isEmpty())
        model.send()
        model.allow()
        assertNull(state.asking)
        assertEquals(listOf(true), sharing.answers)
        assertEquals(listOf(Capture.Text("Dune")), captures.sent)
    }

    @Test
    fun `a request for books stays one while it waits for the yes`() {
        sharing = FakeSharing(AISharing.State.unanswered)
        type("X-Men in reading order")
        model.send(booksOnly = true)
        model.allow()
        type("Dune")
        model.send()
        assertEquals(listOf(true, false), captures.books)
    }

    @Test
    fun `an answer that is not saved keeps the question open and says why`() {
        sharing = FakeSharing(AISharing.State.declined)
        sharing.answer = CallResult.Offline
        type("Dune")
        model.send()
        model.allow()
        assertEquals(SharingAsk(problem = CallResult.Offline), state.asking)
        assertTrue(captures.sent.isEmpty())
    }

    @Test
    fun `a link goes without the question`() {
        sharing = FakeSharing(AISharing.State.declined)
        type("https://anilist.co/manga/30002")
        model.send()
        assertNull(state.asking)
        assertEquals(listOf(Capture.Link("https://anilist.co/manga/30002")), captures.sent)
    }

    @Test
    fun `a yes taken back on another device brings the question here`() {
        captures.answer = CallResult.Done(CaptureAnswer.SharingNeeded)
        type("Dune")
        model.send()
        assertEquals(SharingAsk(), state.asking)
        assertEquals(AISharing.State.unanswered, sharing.standing.value.sharing)
        assertEquals("Dune", model.words.text.toString())
    }

    @Test
    fun `a refusal is shown and what was typed is kept, until the next try`() {
        captures.answer = CallResult.Refused("That's 30 captures today.")
        type("Dune")
        model.send()
        assertEquals(CaptureProblem.NotSent(CallResult.Refused("That's 30 captures today.")), state.problem)
        assertEquals("Dune", model.words.text.toString())
        captures.answer = CallResult.Done(CaptureAnswer.Started(capture()))
        model.send()
        assertNull(state.problem)
    }

    @Test
    fun `pictures go instead of text, five at most with their pieces`() {
        pick("1", "3")
        assertEquals(4, state.pictures.size)
        pick("2")
        assertEquals(4 to CaptureProblem.TooLong, state.pictures.size to state.problem)
        pick("1")
        assertEquals(5 to null, state.pictures.size to state.problem)
        val second = state.pictures[1]
        model.remove(0)
        assertTrue(state.pictures.first() === second)
        model.send()
        assertEquals(4, (captures.sent.single() as Capture.Pictures).jpegs.size)
        assertTrue(state.pictures.isEmpty())
    }

    @Test
    fun `a picture that cannot be used says why, and those before it stay`() {
        pick("1", "broken", "1")
        assertEquals(1 to CaptureProblem.Unreadable, state.pictures.size to state.problem)
        pick("long")
        assertEquals(1 to CaptureProblem.TooLong, state.pictures.size to state.problem)
    }
}

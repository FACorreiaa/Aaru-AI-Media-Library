package app.aaru.feature.settings

import app.aaru.api.generated.models.AISharing.State
import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SharingViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    @Test
    fun `the switch waits for the answer, and shows one given elsewhere`() = runTest(main.dispatcher) {
        val sharing = FakeSharing(known = null)
        val model = SharingViewModel(sharing)
        assertFalse(model.state.value.canChange)
        model.set(true)
        assertEquals(emptyList<Boolean>(), sharing.answers)
        sharing.elsewhere = State.allowed
        model.look()
        assertEquals(SharingState(State.allowed), model.state.value)
        assertTrue(model.state.value.isOn)
    }

    @Test
    fun `turned off, it says so at once and is sent once`() = runTest(main.dispatcher) {
        val sharing = FakeSharing(State.allowed)
        val model = SharingViewModel(sharing)
        sharing.gate = CompletableDeferred()
        model.set(false)
        model.set(true)
        assertFalse(model.state.value.isOn)
        assertFalse(model.state.value.canChange)
        sharing.gate.complete(Unit)
        assertEquals(listOf(false), sharing.answers)
        assertEquals(SharingState(State.declined), model.state.value)
    }

    @Test
    fun `a change that was not saved goes back and says why, until the next one`() = runTest(main.dispatcher) {
        val sharing = FakeSharing(State.allowed)
        val model = SharingViewModel(sharing)
        sharing.failure = CallResult.Offline
        model.set(false)
        val back = SharingState(State.allowed, problem = SharingProblem.NotSaved(CallResult.Offline))
        assertEquals(back, model.state.value)
        assertTrue(model.state.value.isOn)
        sharing.failure = null
        model.look()
        assertEquals("another look does not hide it", back, model.state.value)
        model.set(false)
        assertEquals(SharingState(State.declined), model.state.value)
    }

    @Test
    fun `that it could not be read is said only when nothing is known`() = runTest(main.dispatcher) {
        val sharing = FakeSharing(known = null)
        val model = SharingViewModel(sharing)
        sharing.failure = CallResult.Offline
        model.look()
        assertEquals(SharingProblem.NotRead(CallResult.Offline), model.state.value.problem)
        sharing.failure = null
        sharing.elsewhere = State.unanswered
        model.look()
        assertEquals(SharingState(State.unanswered), model.state.value)
        assertFalse(model.state.value.isOn)
        sharing.failure = CallResult.Offline
        model.look()
        assertEquals(SharingState(State.unanswered), model.state.value)
    }
}

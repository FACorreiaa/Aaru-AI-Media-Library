package app.aaru.feature.discover

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import app.aaru.data.CallResult
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlacesViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val concerts = FakeConcerts()

    private fun PlacesViewModel.type(text: String) {
        Snapshot.withMutableSnapshot { words.setTextAndPlaceCursorAtEnd(text) }
        Snapshot.sendApplyNotifications()
    }

    @Test
    fun `cities are looked for from two letters, a pause after the last one`() = runTest(main.dispatcher) {
        val model = PlacesViewModel(concerts)
        listOf("L", "Li", "Lis").forEach {
            model.type(it)
            advanceTimeBy(100)
        }
        assertEquals(emptyList<String>(), concerts.asked)
        advanceUntilIdle()
        assertEquals(listOf("places Lis"), concerts.asked)
        assertEquals(listOf(lisboa, porto), model.state.value.found)
        model.type("L")
        advanceUntilIdle()
        assertNull(model.state.value.found)
    }

    @Test
    fun `a city that is picked is saved, and one that is not says why`() = runTest(main.dispatcher) {
        val model = PlacesViewModel(concerts)
        model.chosen.test {
            concerts.failure = CallResult.Refused("Not now.")
            model.choose(porto)
            assertEquals(PlaceProblem.NotSaved(CallResult.Refused("Not now.")), model.state.value.problem)
            expectNoEvents()
            concerts.failure = null
            model.choose(porto)
            awaitItem()
        }
        assertEquals(PlacesState(saved = porto), model.state.value)
    }

    @Test
    fun `the saved city is removed, and there is nothing to remove after`() = runTest(main.dispatcher) {
        val model = PlacesViewModel(concerts)
        concerts.failure = CallResult.Offline
        model.forget()
        assertEquals(PlaceProblem.NotRemoved(CallResult.Offline) to lisboa, model.state.value.run { problem to saved })
        concerts.failure = null
        model.forget()
        assertNull(model.state.value.saved)
        model.forget()
        assertEquals(listOf("forget", "forget"), concerts.asked)
    }

    @Test
    fun `the picker opens empty, whatever it was left with`() = runTest(main.dispatcher) {
        concerts.failure = CallResult.Offline
        val model = PlacesViewModel(concerts)
        model.type("Porto")
        advanceUntilIdle()
        assertEquals(PlaceProblem.NotSearched, model.state.value.problem)
        model.open()
        Snapshot.sendApplyNotifications()
        concerts.setting.update { it?.copy(place = null) }
        assertEquals("" to PlacesState(), model.words.text.toString() to model.state.value)
    }
}

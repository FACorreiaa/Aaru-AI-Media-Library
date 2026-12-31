package app.aaru.feature.discover

import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import app.aaru.api.generated.models.ConcertPlaceSetting
import app.aaru.data.CallResult
import app.aaru.data.concerts.ConcertsFound
import app.aaru.data.concerts.Whereabout
import app.aaru.rules.ConcertArtist
import app.aaru.rules.ConcertRadius
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConcertsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val concerts = FakeConcerts()
    private val whereabouts = FakeWhereabouts()

    private fun TestScope.opened(): ConcertsViewModel = ConcertsViewModel(concerts, whereabouts).also {
        backgroundScope.launch { it.follow() }
    }

    private val ConcertsViewModel.listed get() = state.value.list as? ConcertList.Listed

    private fun ConcertsViewModel.type(name: String) {
        Snapshot.withMutableSnapshot { artist.words.setTextAndPlaceCursorAtEnd(name) }
        artist.search()
    }

    private fun ConcertsViewModel.empty() {
        Snapshot.withMutableSnapshot { artist.words.clearText() }
        Snapshot.sendApplyNotifications()
    }

    @Test
    fun `the artists and what is on around the saved city are read once, until pulled`() = runTest(main.dispatcher) {
        val model = opened()
        val again = backgroundScope.launch { model.follow() }
        assertEquals(tours, model.state.value.artists.concerts)
        assertEquals(listOf(radiohead, lorde), model.listed?.concerts)
        assertEquals(listOf("look", "artists", "page 1 50 km around the city", "look"), concerts.asked)
        again.cancel()
        concerts.asked.clear()
        model.refresh()
        assertEquals(listOf("look", "artists", "page 1 50 km around the city"), concerts.asked)
        assertFalse(model.state.value.refreshing)
    }

    @Test
    fun `a server without concerts is asked for none`() = runTest(main.dispatcher) {
        concerts.setting.value = null
        val model = opened()
        assertFalse(model.state.value.available)
        concerts.setting.value = ConcertPlaceSetting(available = false)
        assertFalse(model.state.value.available)
        assertEquals(listOf("look"), concerts.asked)
    }

    @Test
    fun `without a city it asks where to look, and a city chosen anywhere in the app is looked around`() =
        runTest(main.dispatcher) {
            concerts.setting.update { it?.copy(place = null) }
            val model = opened()
            assertEquals(ConcertList.NoPlace, model.state.value.list)
            assertFalse(concerts.asked.any { it.startsWith("page") })
            concerts.setting.update { it?.copy(place = porto) }
            assertEquals(listOf(radiohead, lorde), model.listed?.concerts)
        }

    @Test
    fun `my location is used for this visit, and the city comes back`() = runTest(main.dispatcher) {
        val model = opened()
        model.useMyLocation()
        assertEquals(here, model.state.value.search.point)
        assertEquals("page 1 50 km around me", concerts.asked.last())
        assertFalse(model.state.value.locating)
        model.ask { it.copy(point = null) }
        assertEquals("page 1 50 km around the city", concerts.asked.last())
        assertNull("nothing of it is kept", ConcertsViewModel(concerts, whereabouts).state.value.search.point)
    }

    @Test
    fun `without a yes, or without an answer, it says why and a city still works`() = runTest(main.dispatcher) {
        concerts.setting.update { it?.copy(place = null) }
        val model = opened()
        model.problems.test {
            model.notAllowed()
            assertEquals(ConcertProblem.NotAllowed, awaitItem())
            whereabouts.answer = Whereabout.NotAllowed
            model.useMyLocation()
            assertEquals(ConcertProblem.NotAllowed, awaitItem())
            whereabouts.answer = Whereabout.Unknown
            model.useMyLocation()
            assertEquals(ConcertProblem.NotFound, awaitItem())
        }
        assertEquals(ConcertList.NoPlace, model.state.value.list)
        concerts.save(lisboa)
        assertEquals(listOf(radiohead, lorde), model.listed?.concerts)
    }

    @Test
    fun `more comes under what is there, each concert once`() = runTest(main.dispatcher) {
        val model = opened()
        concerts.sent = { _, _ -> ConcertsFound.Page(listOf(lorde, rosalia), hasMore = false, silent = false) }
        model.more()
        assertEquals(listOf(radiohead, lorde, rosalia), model.listed?.concerts)
        model.more()
        assertEquals("there is no more", 1, concerts.asked.count { it.startsWith("page 2") })
    }

    @Test
    fun `more that does not come says so and can be asked for again`() = runTest(main.dispatcher) {
        val model = opened()
        concerts.failure = CallResult.Offline
        model.problems.test {
            model.more()
            assertEquals(ConcertProblem.NoMore, awaitItem())
        }
        assertEquals(false to 2, model.listed?.run { loadingMore to concerts.size })
        concerts.failure = null
        model.more()
        assertEquals(2, model.listed?.pages)
    }

    @Test
    fun `a page that comes after another radius was chosen is dropped`() = runTest(main.dispatcher) {
        val model = opened()
        val late = CompletableDeferred<Unit>()
        concerts.gate = late
        model.more()
        concerts.gate = CompletableDeferred(Unit)
        concerts.sent = { _, _ -> ConcertsFound.Page(listOf(rosalia), hasMore = false, silent = false) }
        model.ask { it.copy(radius = ConcertRadius.Far) }
        late.complete(Unit)
        assertEquals(listOf(rosalia), model.listed?.concerts)
        assertEquals("page 1 100 km around the city", concerts.asked.last())
    }

    @Test
    fun `more asked for while the list is read again does not land over the new one`() = runTest(main.dispatcher) {
        val model = opened()
        concerts.gate = CompletableDeferred()
        model.refresh()
        concerts.sent = { _, _ -> ConcertsFound.Page(listOf(rosalia), hasMore = false, silent = false) }
        model.more()
        concerts.gate.complete(Unit)
        assertEquals(listOf(rosalia), model.listed?.concerts)
        assertFalse(concerts.asked.any { it.startsWith("page 2") })
    }

    @Test
    fun `a list that did not load is tried again, and one that is there stays`() = runTest(main.dispatcher) {
        concerts.failure = CallResult.Offline
        val model = opened()
        assertEquals(ConcertList.Failed, model.state.value.list)
        assertTrue(model.state.value.artists.failed)
        concerts.failure = null
        model.list(again = true)
        model.readArtists()
        assertEquals(tours, model.state.value.artists.concerts)
        concerts.failure = CallResult.Offline
        model.problems.test {
            repeat(2) {
                model.refresh()
                assertEquals(ConcertProblem.NotLoaded, awaitItem())
            }
        }
        assertEquals(listOf(radiohead, lorde), model.listed?.concerts)
        assertEquals(ArtistsState(tours), model.state.value.artists)
    }

    @Test
    fun `a submitted name offers who it may be, and one picked is looked for near or anywhere`() =
        runTest(main.dispatcher) {
            val model = opened()
            model.type(" lorde ")
            assertEquals(Picks("lorde", performers), model.state.value.picks)
            model.artist.pick(performers.first())
            assertEquals("Lorde", model.artist.words.text.toString())
            assertNull(model.state.value.picks)
            model.ask { it.copy(anywhere = true) }
            assertEquals(
                listOf("performers lorde", "page 1 of Lorde K1 50 km around the city", "page 1 of Lorde K1 anywhere"),
                concerts.asked.takeLast(3)
            )
            model.empty()
            assertNull(model.state.value.search.artist)
            assertEquals("page 1 50 km around the city", concerts.asked.last())
        }

    @Test
    fun `with nobody to offer, or no answer, it lists every event with the name`() = runTest(main.dispatcher) {
        val model = opened()
        concerts.known = emptyList()
        model.type("NOS Alive")
        assertEquals("page 1 of NOS Alive by name 50 km around the city", concerts.asked.last())
        assertEquals(ConcertArtist("NOS Alive"), model.state.value.search.artist)
        concerts.asked.clear()
        model.type("a")
        assertEquals("one letter is not a name", emptyList<String>(), concerts.asked)
    }

    @Test
    fun `clearing the name while it is looked up leaves nothing to pick from`() = runTest(main.dispatcher) {
        val model = opened()
        concerts.gate = CompletableDeferred()
        model.type("Lorde")
        assertEquals(Picks("Lorde"), model.state.value.picks)
        model.empty()
        concerts.gate.complete(Unit)
        assertNull(model.state.value.picks)
        assertNull(model.state.value.search.artist)
    }

    @Test
    fun `an artist can be looked for anywhere without a city`() = runTest(main.dispatcher) {
        concerts.setting.update { it?.copy(place = null) }
        val model = opened()
        model.type("Lorde")
        model.artist.pick(performers.first())
        assertEquals(ConcertList.NoPlace, model.state.value.list)
        model.ask { it.copy(anywhere = true) }
        assertEquals(listOf(radiohead, lorde), model.listed?.concerts)
    }
}

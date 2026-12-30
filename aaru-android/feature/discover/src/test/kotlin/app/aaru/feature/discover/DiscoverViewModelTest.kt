package app.aaru.feature.discover

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.rules.MediaKind
import app.aaru.rules.Release
import app.aaru.rules.Season
import app.aaru.rules.SeasonKind
import app.aaru.rules.SeasonOfYear
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DiscoverViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val discover = FakeDiscover()
    private val library = FakeLibrary()
    private val clock = Clock.fixed(Instant.parse("2026-12-30T15:00:00Z"), zone)

    private fun model() =
        DiscoverViewModel(RowsReader(discover), Shelved(library, LibraryActions(library), clock), main.dispatcher)

    @Test
    fun `the rows are read once a visit, and again after a failure`() = runTest(main.dispatcher) {
        val model = model()
        discover.failure = CallResult.Offline
        model.open()
        assertEquals(RowsState(null, loading = false, CallResult.Offline), model.today.first { !it.loading })
        discover.failure = null
        model.open()
        val came = model.today.first { it.rows != null && !it.loading }
        assertEquals(listOf("tv_on_air", "anime_season", "movies_in_theaters"), came.rows?.map { it.id })
        assertNull(came.problem)
        model.open()
        assertEquals(listOf("rows", "rows"), discover.asked)
    }

    @Test
    fun `rows from before stay when a refresh fails, which says so`() = runTest(main.dispatcher) {
        discover.rows.value = rows
        discover.failure = CallResult.Refused(null)
        val model = model()
        model.refresh()
        val behind = model.today.first { !it.loading }
        assertEquals(3, behind.rows?.size)
        assertEquals(CallResult.Refused(null), behind.problem)
    }

    @Test
    fun `a card knows the library, and when it is out by the row it is in`() = runTest(main.dispatcher) {
        val known = model().known.first { it.today == today }
        assertEquals(inLibrary, known.card(severance)?.item)
        assertNull(known.card(frieren)?.item)
        assertEquals(Release.Out, known.card(dune, "movies_in_theaters")?.release)
        assertNull("only the row in theaters says that it is out", known.card(dune, "season")?.release)
        assertEquals(Release.InDays(3), known.card(avengers, "season")?.release)
    }

    @Test
    fun `a title is added once, and says so`() = runTest(main.dispatcher) {
        val model = model()
        model.said.test {
            model.add(CatalogCard(frieren, MediaKind.Anime, null, adding = false), LibraryStatus.wishlist)
            assertEquals(Said.Added(frieren.title, MediaKind.Anime, LibraryStatus.wishlist), awaitItem())
            assertEquals(listOf("add ${frieren.title} wishlist"), library.asked)
        }
    }

    @Test
    fun `the guide is read once with the country, and keeps what it has`() = runTest(main.dispatcher) {
        val model = OnAirViewModel(discover, clock)
        model.open("PT")
        model.open("PT")
        assertEquals(listOf("on air in PT"), discover.asked)
        assertEquals(OnAirState(zone, channels), model.state.value)
        discover.failure = CallResult.Offline
        model.refresh(null)
        assertEquals(OnAirState(zone, channels, problem = CallResult.Offline), model.state.value)
    }

    @Test
    fun `a season seen before is not read again, and one left early is not waited for`() = runTest(main.dispatcher) {
        val model = SeasonsViewModel(discover, clock)
        model.open()
        model.step(1)
        model.step(-1)
        assertEquals(listOf("Anime Fall 2026 page 1", "Anime Winter 2027 page 1"), discover.asked)
        discover.gate = CompletableDeferred()
        model.step(-1)
        assertTrue(model.state.value.listing.loading)
        model.step(1)
        assertEquals("back on one that is here", listOf(frieren), model.state.value.listing.titles)
        discover.gate = CompletableDeferred(Unit)
        model.step(-1)
        assertEquals(2, discover.asked.count { it == "Anime Summer 2026 page 1" })
        assertEquals(listOf(frieren), model.state.value.listing.titles)
        model.choose(SeasonKind.Films)
        assertEquals("Films Summer 2026 page 1", discover.asked.last())
    }

    @Test
    fun `more adds the next page, each title once, and a failed one keeps the first`() = runTest(main.dispatcher) {
        discover.pages =
            { if (it == 1) page(frieren, chainsaw, more = true) else page(chainsaw, severance, number = it) }
        val model = SeasonsViewModel(discover, clock)
        model.open()
        discover.failure = CallResult.Offline
        model.more()
        assertEquals(2, model.state.value.listing.titles.size)
        assertEquals(CallResult.Offline, model.state.value.listing.problem)
        discover.failure = null
        model.more()
        assertEquals(listOf(frieren, chainsaw, severance), model.state.value.listing.titles)
        model.more()
        assertEquals("the last page has none after it", 3, discover.asked.size)
        model.refresh()
        assertEquals("from the start again", 1, model.state.value.listing.pages.size)
    }

    @Test
    fun `the steps end where the server's seasons do`() {
        val last = SeasonsState(SeasonOfYear(Season.Fall, 2027), today)
        assertNull(last.beside(1))
        assertEquals(2027, last.beside(-1)?.year)
    }
}

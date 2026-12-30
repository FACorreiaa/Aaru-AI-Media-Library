package app.aaru.feature.home

import app.aaru.api.generated.models.EpisodeRef
import app.aaru.api.generated.models.ImportJob
import app.aaru.api.generated.models.LibraryCounts
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.MediaType
import app.aaru.api.generated.models.TonightFeedback.Verdict
import app.aaru.api.generated.models.UpNext
import app.aaru.data.CallResult
import app.aaru.data.home.HomeParts
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.rules.Pick
import app.aaru.rules.Release
import app.aaru.shelf.CatalogCard
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.Said
import app.aaru.shelf.writing
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private fun rows(parts: HomeParts = everything) =
        homeState(parts, entries, emptySet(), now).content as HomeContent.Rows

    @Test
    fun `a failure never reads as an empty Home, and neither does a load on its way`() {
        fun content(parts: HomeParts) = homeState(parts, emptyList(), emptySet(), now).content
        assertEquals(HomeContent.Loading, content(HomeParts()))
        assertEquals(HomeContent.Loading, content(HomeParts(loading = true, problem = CallResult.Offline)))
        assertEquals(HomeContent.Failed(CallResult.Offline), content(HomeParts(problem = CallResult.Offline)))
        val old = homeState(everything.copy(problem = CallResult.Offline), entries, emptySet(), now)
        assertEquals(CallResult.Offline, old.behind)
        assertTrue(old.content is HomeContent.Rows)
    }

    @Test
    fun `Tonight leads as the server says, and Continue watching leaves its show out`() {
        val rows = rows()
        assertEquals(Pick.Ranked(tonight.picks.first(), wire), rows.tonight?.first)
        assertEquals(severance.title, rows.tonight?.also?.title)
        assertEquals(listOf(severance, bear), rows.watching.first)
        assertEquals("one airs tonight, one is tomorrow's date", 1, rows.airingToday)
    }

    @Test
    fun `yesterday's answer is made again on the device, and today's empty one is not`() {
        val old = everything.copy(tonight = tonight.copy(day = tonight.day.minusDays(1)))
        assertEquals(Pick.Continuing(severance), rows(old).tonight?.first)
        assertEquals(airings.first().title, rows(old).tonight?.also?.title)
        val hidden = everything.copy(hidden = setOf(wire.libraryItemId, severance.libraryItemId))
        assertNull("all of it was set aside", rows(hidden).tonight)
        assertEquals(3, rows(hidden).watching.first.size)
    }

    @Test
    fun `the rows come from the library too, and an album is not started here`() {
        val rows = rows()
        assertEquals(listOf(dune), rows.reading.first.map { it.entry })
        assertEquals(listOf(rainbows), rows.listening.first.map { it.entry })
        assertEquals(listOf(MediaType.movie), rows.start.map { it.title.type })
        val many = List(14) { severance.copy(libraryItemId = id("$it")) }
        val watching = rows(everything.copy(upNext = upNext.copy(continueWatching = many), tonight = null)).watching
        assertEquals(12 to 13, watching.first.size to watching.all)
        assertTrue(watching.hasMore)
        assertFalse(rows.watching.hasMore)
    }

    @Test
    fun `a phone's lists come from the library, and what is left from the server`() {
        fun lists(parts: HomeParts) = (homeState(parts, phoneShelf, emptySet(), now).content as HomeContent.Rows).lists
        val lists = lists(onPhone)
        assertEquals(listOf(5, 2) to 1, lists.sections.map { it.rows.size } to lists.backlog)
        assertEquals("The Lord of the Rings: The Rings of Power", lists.sections[0].rows[0].item.entry.title.title)
        val before = lists(everything).sections[0].rows
        assertEquals("before the server has said, none is new", emptyList<Any>(), before.filter { it.isNew })
    }

    @Test
    fun `a check goes to the library, and can be taken back`() = runTest(main.dispatcher) {
        val library = FakeLibrary(Shelf(phoneShelf))
        val model = model(FakeHome(onPhone), library)
        val severance = underWay.first().entry
        model.said.test {
            val tick = NowWrite.Tick(EpisodeRef(1, 8))
            model.step(NowItem(severance, MediaKind.Show), tick)
            assertEquals(library.action, (awaitItem() as Said.Stepped).undo)
            model.markWatched(severance)
            assertEquals(library.action, (awaitItem() as Said.Marked).undo)
            assertEquals(listOf("Severance $tick", "all of Severance"), library.asked)
        }
    }

    @Test
    fun `Discover's cards know the library, what is on its way, and when it is out`() {
        val doomsday = inTheaters.items.last()
        val parts = everything.copy(discover = listOf(inTheaters))
        val shelf = (
            homeState(
                parts,
                entries,
                setOf(doomsday.writing),
                now
            ).content as HomeContent.Rows
            ).discover.single()
        assertEquals(listOf(id("Arrival"), null, null), shelf.cards.map { it.item })
        assertEquals(listOf(false, false, true), shelf.cards.map { it.adding })
        assertEquals(listOf(null, Release.Out, Release.InDays(3)), shelf.cards.map { it.release })
    }

    @Test
    fun `last week's seven days are not shown as these`() {
        assertEquals(week, rows().week)
        val later = homeState(everything, entries, emptySet(), now.plusDays(1)).content as HomeContent.Rows
        assertNull(later.week)
    }

    @Test
    fun `an empty library is told from nothing to go on with`() {
        fun empty(counts: LibraryCounts) = homeState(
            HomeParts(UpNext(emptyList(), emptyList(), counts)),
            emptyList(),
            emptySet(),
            now
        ).content as HomeContent.Rows
        val blank = empty(LibraryCounts(0, 0, 0, 0, 0))
        assertTrue(blank.isBlank && blank.isEmpty)
        val done = empty(LibraryCounts(0, 0, 0, 3, 0))
        assertTrue(!done.isBlank && done.isEmpty)
        assertFalse(rows().isEmpty)
    }

    private val lists = FakeLists(friday, bookClub)
    private val imports = FakeImports(ratings)

    private fun model(home: FakeHome, library: FakeLibrary = FakeLibrary()) = HomeViewModel(
        home,
        library,
        HomeSides(lists, imports),
        LibraryActions(library),
        Clock.fixed(now.toInstant(), now.zone),
        Dispatchers.Main
    )

    @Test
    fun `it shows the lists and the last import, and reads them when it comes into view`() = runTest(main.dispatcher) {
        val model = model(FakeHome())
        model.state.launchIn(backgroundScope)
        backgroundScope.launch { model.follow() }
        val expected = Sides(listOf(friday, bookClub), ratings)
        assertEquals(expected, (model.state.value.content as HomeContent.Rows).sides)
        assertEquals(1, lists.reads)
        assertEquals(1, imports.watches)
    }

    @Test
    fun `it is read when it comes into view, and again when the library changes`() = runTest(main.dispatcher) {
        val home = FakeHome()
        val library = FakeLibrary()
        val model = model(home, library)
        backgroundScope.launch { model.follow() }
        assertEquals(listOf("refresh") to listOf("sync"), home.asked to library.asked)
        library.shelf.update { it.copy(syncing = true) }
        library.shelf.update { it.copy(syncing = false) }
        assertEquals("a sync that brought nothing", 1, home.asked.size)
        library.shelf.update { it.copy(changes = 1) }
        assertEquals(2, home.asked.size)
        model.refresh()
        assertEquals("refresh, asked", home.asked.last())
    }

    @Test
    fun `an airing marked up close stays there, even when it has left the list`() = runTest(main.dispatcher) {
        val home = FakeHome()
        val model = model(home)
        model.state.launchIn(backgroundScope)
        model.said.test {
            model.open(airings.first())
            assertEquals(airings.first(), model.state.value.opened)
            model.mark(airings.first(), watched = true)
            assertEquals("mark Slow Horses true", home.asked.last())
            assertEquals(Said.Episode("Slow Horses", EpisodeRef(2, 1), true, home.action), awaitItem())
            home.parts.update { it.copy(airing = emptyList()) }
            assertEquals(true, model.state.value.opened?.watched)
            model.open(null)
            assertNull(model.state.value.opened)
        }
    }

    @Test
    fun `a tick says what it did, once, and can be taken back`() = runTest(main.dispatcher) {
        val home = FakeHome().apply { gate = CompletableDeferred() }
        val library = FakeLibrary()
        val model = model(home, library)
        model.state.launchIn(backgroundScope)
        model.said.test {
            model.tick(severance)
            model.tick(severance)
            assertEquals(setOf(severance.libraryItemId), model.state.value.pending)
            home.gate.complete(Unit)
            val said = awaitItem() as Said.Stepped
            assertEquals(NowWrite.Tick(severance.next) to home.action, said.step to said.undo)
            assertEquals("the second tap sent nothing", 1, home.asked.size)
            model.undo(home.action)
            assertEquals(Said.Undone, awaitItem())
            model.tick(severance, season = true)
            assertEquals(Said.Season("Severance", 1, home.action), awaitItem())
            model.add(
                CatalogCard(inTheaters.items.last(), MediaKind.Film, item = null, adding = false),
                LibraryStatus.wishlist
            )
            assertEquals(Said.Added("Avengers: Doomsday", MediaKind.Film, LibraryStatus.wishlist), awaitItem())
            model.setAside(Pick.Continuing(severance), Verdict.rejected)
            assertEquals("aside rejected", home.asked.last())
            expectNoEvents()
            home.failure = CallResult.Offline
            model.setAside(Pick.Continuing(severance), Verdict.notTonight)
            assertEquals(Said.Failed(CallResult.Offline), awaitItem())
        }
    }

    @Test
    fun `a capture waits beside the last import, newest first, until it is approved`() = runTest {
        val old = capture(ImportJob.State.planned, number = 2, created = ratings.createdAt.minusDays(1))
        val done = capture(ImportJob.State.succeeded, number = 3)
        val sides = HomeSides(FakeLists(), FakeImports(old, ratings, done, found)).all.first()
        assertEquals(listOf(found, old), sides.waiting)
        assertEquals(ratings, sides.lastImport)
    }
}

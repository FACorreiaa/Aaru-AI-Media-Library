package app.aaru.feature.lists

import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.LibraryEntry
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.ListItem
import app.aaru.api.generated.models.MediaType
import app.aaru.data.CallResult
import app.aaru.data.library.Library
import app.aaru.data.library.NowWrite
import app.aaru.data.library.Shelf
import app.aaru.data.lists.ListsIndex
import app.aaru.rules.MediaKind
import app.aaru.rules.NowItem
import app.aaru.shelf.LibraryActions
import app.aaru.shelf.NameSaving
import app.aaru.shelf.Said
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeLibrary : Library {
    override val shelf = MutableStateFlow(Shelf())
    val asked = mutableListOf<String>()

    override suspend fun sync() {
        asked += "sync"
    }

    override suspend fun add(hit: CatalogHit, status: LibraryStatus): CallResult<LibraryEntry> {
        asked += "add ${hit.title} $status"
        return CallResult.Done(severanceEntry)
    }

    override suspend fun write(item: NowItem, step: NowWrite) = error("not from a list")

    override suspend fun markWatched(entry: LibraryEntry) = error("not from a list")

    override suspend fun remove(id: UUID) = error("not from a list")

    override suspend fun undo(action: UUID) = error("not from a list")

    override suspend fun watching() = error("not from a list")
}

class ListsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val library = FakeLibrary()

    private fun TestScope.index(lists: FakeLists) =
        ListsViewModel(lists, LibraryActions(library)).also { it.state.launchIn(backgroundScope) }

    private fun TestScope.friday(lists: FakeLists) = ListViewModel(
        friday.id,
        lists,
        library,
        LibraryActions(library),
        Clock.fixed(now.toInstant(), now.zone)
    ).also { it.state.launchIn(backgroundScope) }

    private fun OpenList.names() = matching.map { it.item.title.title }

    @Test
    fun `a name is asked for until it is saved`() = runTest(main.dispatcher) {
        val lists = FakeLists(ListsIndex(summaries))
        val model = index(lists)
        model.name(Naming(summaries[1]))
        lists.failure = CallResult.Offline
        model.save("Fridays")
        assertEquals(NameSaving(problem = CallResult.Offline), model.state.value.naming?.saving)
        lists.failure = null
        lists.gate = CompletableDeferred()
        model.save("Fridays")
        assertTrue(model.state.value.naming!!.saving.saving)
        lists.gate.complete(Unit)
        assertNull(model.state.value.naming)
        model.name(Naming())
        model.save("Sand")
        assertEquals(listOf("rename Fridays", "rename Fridays", "create Sand"), lists.asked)
    }

    @Test
    fun `an answer does not close another list's dialog`() = runTest(main.dispatcher) {
        val lists = FakeLists(ListsIndex(summaries)).apply { gate = CompletableDeferred() }
        val model = index(lists)
        model.name(Naming(summaries[1]))
        model.save("Fridays")
        model.name(Naming(summaries[0]))
        lists.gate.complete(Unit)
        assertEquals(Naming(summaries[0]), model.state.value.naming)
    }

    @Test
    fun `words narrow the lists, and a deleted one is named`() = runTest(main.dispatcher) {
        val model = index(FakeLists(ListsIndex(summaries)))
        model.type("fri")
        assertEquals(listOf("Friday nights"), model.state.value.matching.map { it.name })
        model.said.test {
            model.delete(summaries[1])
            assertEquals(Said.ListDeleted("Friday nights"), awaitItem())
        }
    }

    @Test
    fun `the library on this device says what is in it, once it has synced`() {
        assertEquals(severanceEntry, openList(friday, Shelf(), "").members.first().entry)
        assertNull("removed since", openList(friday, Shelf(synced = true), "").members.first().entry)
        val dropped = severanceEntry.copy(status = LibraryStatus.dropped)
        assertEquals(dropped, openList(friday, Shelf(listOf(dropped)), "").members.first().entry)
    }

    @Test
    fun `words find a title by its maker too, and a kind added later is left out`() {
        assertEquals(listOf("In Rainbows"), openList(friday, Shelf(), "radioh").names())
        val later = friday.copy(items = friday.items + ListItem(arrival.copy(UUID(1, 9), MediaType.unknown)))
        assertEquals(5, openList(later, Shelf(), "").members.size)
    }

    @Test
    fun `a roadmap starts at the first title not finished or dropped`() {
        val list = openList(hickman, Shelf(), "")
        assertEquals(listOf("The Fantastic Four", "Avengers", null), list.steps?.map { it.heading })
        assertEquals(
            "past the one read and the optional one",
            "Avengers: Avengers World",
            list.byId[list.startsAt]?.item?.title?.title
        )
        assertNull(openList(friday, Shelf(), "").steps)
    }

    @Test
    fun `it is read with the library, and a failure keeps what was there`() = runTest(main.dispatcher) {
        val lists = FakeLists(detail = friday).apply { failure = CallResult.Offline }
        val model = friday(lists)
        model.refresh()
        assertEquals(listOf("read") to listOf("sync"), lists.asked to library.asked)
        val state = model.state.value
        assertEquals("Friday nights", state.list?.name)
        assertEquals(CallResult.Offline to false, state.problem to state.loading)
    }

    @Test
    fun `adding is to the library, and taking off leaves it alone`() = runTest(main.dispatcher) {
        val lists = FakeLists(detail = friday)
        val model = friday(lists)
        val (first, film) = model.state.value.list!!.members
        model.said.test {
            model.add(film, LibraryStatus.wishlist)
            assertEquals(Said.Added("Arrival", MediaKind.Film, LibraryStatus.wishlist), awaitItem())
            assertEquals(listOf("add Arrival wishlist"), library.asked)
            model.remove(first)
            assertEquals(Said.OffList("Severance", "Friday nights"), awaitItem())
            lists.gate = CompletableDeferred()
            model.move(first, film.id)
            model.move(first, null)
            lists.gate.complete(Unit)
            expectNoEvents()
            assertEquals(
                listOf("remove", "move", "move"),
                lists.asked.map { it.substringBefore(' ') }
            )
            lists.failure = CallResult.Offline
            model.move(first, null)
            assertEquals(Said.Failed(CallResult.Offline), awaitItem())
        }
    }
}

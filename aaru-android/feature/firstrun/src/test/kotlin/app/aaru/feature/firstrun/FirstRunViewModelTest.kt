package app.aaru.feature.firstrun

import app.aaru.api.generated.models.AISharing
import app.aaru.api.generated.models.CatalogHit
import app.aaru.api.generated.models.ImportJob.State
import app.aaru.api.generated.models.LibraryStatus
import app.aaru.data.CallResult
import app.aaru.data.library.Shelf
import app.aaru.rules.Onboarding.Kind
import app.aaru.rules.Onboarding.Step
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirstRunViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private var gate = FakeFirstRun()
    private val picks = FakePicks()
    private var library = FakeLibrary()
    private var imports = FakeImports()
    private val model by lazy { FirstRunViewModel(gate, gate, picks, imports, library, main.dispatcher) }
    private val state get() = model.state.value

    private fun step(step: Step) = Screen.Of(step)

    private fun choose(vararg kinds: Kind) = kinds.forEach { kind -> model.change { it.toggled(kind) } }

    private fun mark(hit: CatalogHit, kind: Kind, status: LibraryStatus = LibraryStatus.finished) =
        model.change { it.marked(hit, kind, status) }

    /** On the first picker, with [marked] picked there. */
    private fun picking(vararg marked: CatalogHit, kinds: List<Kind> = listOf(Kind.Film)) {
        choose(*kinds.toTypedArray())
        model.next()
        marked.forEach { mark(it, kinds.first()) }
    }

    @Test
    fun `each kind chosen gets a picker, which loads its rows once`() {
        choose(Kind.Book, Kind.Film)
        assertEquals(step(Step.Kinds), state.screen)
        model.next()
        assertEquals(step(Step.Pick(Kind.Film)), state.screen)
        assertEquals(Rows.Loaded((picks.rows as CallResult.Done).value), state.rows[Kind.Film])
        model.next()
        assertEquals(step(Step.Pick(Kind.Book)), state.screen)
        model.back()
        model.next()
        assertEquals(listOf("rows Film", "rows Book"), picks.asked)
    }

    @Test
    fun `rows that did not load can be asked for again`() {
        picks.rows = CallResult.Offline
        picking()
        assertEquals(Rows.Failed(CallResult.Offline), state.rows[Kind.Film])
        picks.rows = CallResult.Done(emptyList())
        model.loadRows(Kind.Film)
        assertEquals(Rows.Loaded(emptyList()), state.rows[Kind.Film])
    }

    @Test
    fun `a tap goes through the statuses, and off again`() {
        picking()
        val seen = List(3) {
            model.change { it.tapped(dune, Kind.Film) }
            state.pick(dune)?.status
        }
        assertEquals(listOf(LibraryStatus.finished, LibraryStatus.wishlist, null), seen)
    }

    @Test
    fun `a title in the library is not picked again`() {
        library = FakeLibrary(listOf(entry(dune)))
        picking(dune, arrival.copy(libraryItemId = "there"))
        assertTrue(state.picks.isEmpty())
        assertEquals(Look.InLibrary, state.look(dune))
    }

    @Test
    fun `a screen's picks are saved as one action, and nothing without picks`() {
        picking(dune, arrival, kinds = listOf(Kind.Film, Kind.Show))
        model.next()
        assertEquals(step(Step.Pick(Kind.Show)), state.screen)
        model.next()
        assertEquals(listOf("add Dune finished, Arrival finished"), picks.asked.filter { it.startsWith("add") })
        assertEquals(Look.Saved(LibraryStatus.finished), state.look(dune))
    }

    @Test
    fun `a failed save keeps the picks and stays, and is tried again`() {
        picking(dune)
        picks.failure = CallResult.Offline
        model.next()
        assertEquals(step(Step.Pick(Kind.Film)), state.screen)
        assertEquals(Problem.PicksNotSaved(CallResult.Offline), state.problem)
        assertEquals(LibraryStatus.finished, state.pick(dune)?.status)
        picks.failure = null
        model.next()
        assertNull(state.problem)
        assertEquals(step(Step.Favorites), state.screen)
    }

    @Test
    fun `titles the catalog does not know are said, and left behind the second time`() {
        picking(dune, arrival)
        picks.unknown = setOf("Arrival")
        model.next()
        assertEquals(step(Step.Pick(Kind.Film)), state.screen)
        assertEquals(Problem.NotFound(1), state.problem)
        model.next()
        assertEquals(step(Step.Favorites), state.screen)
        assertNull(state.pick(arrival))
        assertEquals(1, picks.asked.count { it.startsWith("add") })
    }

    @Test
    fun `a screen saves sixty at most`() {
        picking()
        repeat(61) { mark(hit("Film $it"), Kind.Film) }
        assertEquals(60, state.picks.size)
        assertEquals(Problem.Full, state.problem)
    }

    @Test
    fun `while a screen saves, nothing else is done`() {
        picking(dune)
        picks.gate = CompletableDeferred()
        model.next()
        model.next()
        model.back()
        model.skip()
        mark(arrival, Kind.Film)
        assertTrue(state.busy)
        assertEquals(listOf(dune.title), state.picks.map { it.hit.title })
        assertEquals(emptyList<String>(), gate.finished)
        picks.gate.complete(Unit)
        assertFalse(state.busy)
        assertEquals(1, picks.asked.count { it.startsWith("add") })
    }

    @Test
    fun `favorites are the finished picks, starred in the order of taps`() {
        picking(dune, arrival)
        mark(partTwo, Kind.Film, LibraryStatus.wishlist)
        model.next()
        assertEquals(
            listOf(Kind.Film to listOf(dune, arrival)),
            state.toStar.map { (kind, of) ->
                kind to
                    of.map { it.hit }
            }
        )
        listOf(arrival, dune).forEach { hit -> model.change { it.starred(checkNotNull(it.pick(hit))) } }
        assertEquals(1, state.starOf(checkNotNull(state.pick(arrival))))
        assertEquals(2, state.starOf(checkNotNull(state.pick(dune))))
        model.next()
        assertTrue("star Film 2" in picks.asked)
    }

    @Test
    fun `a kind has ten stars`() {
        val films = List(11) { hit("Film $it") }
        picking(*films.toTypedArray())
        model.next()
        films.forEach { hit -> model.change { it.starred(checkNotNull(it.pick(hit))) } }
        assertEquals(10, state.stars[Kind.Film]?.size)
        assertNull(state.starOf(checkNotNull(state.pick(films.last()))))
    }

    @Test
    fun `favorites that were not saved stay starred`() {
        picking(dune)
        model.next()
        model.change { it.starred(checkNotNull(it.pick(dune))) }
        picks.failure = CallResult.Refused("Not now.")
        model.next()
        assertEquals(step(Step.Favorites), state.screen)
        assertEquals(Problem.FavoritesNotSaved(CallResult.Refused("Not now.")), state.problem)
        picks.failure = null
        model.next()
        assertEquals(listOf("finished"), gate.finished)
    }

    @Test
    fun `related titles are waited for, and planned as one action`() {
        picks.relatedGate = CompletableDeferred()
        picks.related = CallResult.Done(listOf(related(partTwo, dune), related(messiah, dune), related(dune, dune)))
        picking(dune)
        model.next()
        assertEquals(step(Step.Favorites), state.screen)
        model.next()
        assertTrue(state.busy)
        picks.relatedGate.complete(Unit)
        assertEquals(step(Step.Related), state.screen)
        assertEquals(listOf("Dune" to listOf(partTwo, messiah)), state.relatedGroups.map { it.from to it.hits })
        model.change { it.toggledRelated(messiah) }
        assertEquals(Look.Picked(LibraryStatus.wishlist), state.look(messiah))
        model.next()
        assertTrue("add Dune Messiah wishlist" in picks.asked)
        assertEquals(listOf("finished"), gate.finished)
    }

    @Test
    fun `a related title that was chosen is still there after going back to pick more`() {
        picks.related = CallResult.Done(listOf(related(partTwo, dune), related(messiah, dune)))
        picking(dune)
        model.next()
        model.next()
        model.change { it.toggledRelated(messiah) }
        repeat(2) { model.back() }
        mark(arrival, Kind.Film)
        model.next()
        assertEquals("related 2", picks.asked.last { it.startsWith("related") })
        model.next()
        assertEquals(listOf(partTwo, messiah), state.relatedGroups.flatMap { it.hits })
        model.next()
        assertTrue("add Dune Messiah wishlist" in picks.asked)
    }

    @Test
    fun `without related titles there is no such screen, nor when they did not come`() {
        picks.related = CallResult.Offline
        picking(dune)
        model.next()
        model.next()
        assertEquals(listOf("finished"), gate.finished)
    }

    @Test
    fun `AI sharing is asked last, and the answer goes on`() {
        gate = FakeFirstRun(AISharing.State.unanswered)
        picking()
        model.next()
        assertEquals(Screen.AiSharing, state.screen)
        model.answer(allowed = false)
        assertEquals(listOf(false), gate.answers)
        assertEquals(listOf("finished"), gate.finished)
    }

    @Test
    fun `an answer that was not saved stays, and says why`() {
        gate = FakeFirstRun(AISharing.State.unanswered).also { it.answer = CallResult.Offline }
        picking()
        model.next()
        model.answer(allowed = true)
        assertEquals(Screen.AiSharing, state.screen)
        assertEquals(Problem.AnswerNotSaved(CallResult.Offline), state.problem)
        assertNull(state.answering)
        assertEquals(emptyList<String>(), gate.finished)
    }

    @Test
    fun `an answer is sent once, and only its own button works on it`() {
        gate = FakeFirstRun(AISharing.State.unanswered).also { it.gate = CompletableDeferred() }
        picking()
        model.next()
        model.answer(allowed = true)
        model.answer(allowed = false)
        assertEquals(listOf(true), gate.answers)
        assertEquals(true, state.answering)
    }

    @Test
    fun `the question keeps its place once it is answered`() {
        gate = FakeFirstRun(AISharing.State.unanswered)
        choose(Kind.Film)
        gate.standing.value = gate.standing.value.copy(sharing = AISharing.State.allowed)
        assertTrue(Screen.AiSharing in state.screens)
    }

    @Test
    fun `Skip ends the first run, and what was saved stays saved`() {
        picking(dune, kinds = listOf(Kind.Film, Kind.Show))
        model.next()
        model.skip()
        assertEquals(listOf("skipped"), gate.finished)
        assertEquals(1, picks.asked.count { it.startsWith("add") })
    }

    @Test
    fun `back leads through the screens, and a problem stays on its own`() {
        picking(dune)
        picks.failure = CallResult.Offline
        model.next()
        model.back()
        assertEquals(step(Step.Kinds), state.screen)
        assertNull(state.problem)
        assertFalse(state.forward)
        assertFalse(state.canGoBack)
    }

    @Test
    fun `picks of a kind no longer chosen count only when they were saved`() {
        picking(dune)
        model.back()
        choose(Kind.Film, Kind.Show)
        assertEquals(listOf(step(Step.Kinds), step(Step.Pick(Kind.Show))), state.screens)
    }

    @Test
    fun `bringing a history takes the pickers' place, and favorites come from what landed`() {
        choose(Kind.Film)
        library.onSync = {
            library.shelf.value = Shelf(listOf(entry(arrival, rating = "9"), entry(severance, LibraryStatus.wishlist)))
        }
        model.bring()
        assertEquals(step(Step.History), state.screen)
        assertNull(state.opening)
        model.next()
        assertEquals(step(Step.Favorites), state.screen)
        assertEquals(
            listOf(Kind.Film to listOf(arrival.title)),
            state.toStar.map { (kind, of) ->
                kind to
                    of.map { it.hit.title }
            }
        )
        model.change { it.starred(it.toStar.first().second.first()) }
        model.next()
        assertTrue("star Film 1" in picks.asked)
        assertEquals(listOf("finished"), gate.finished)
    }

    @Test
    fun `an import that has not landed leaves nothing to star`() {
        imports = FakeImports(job(State.running))
        model.bring()
        assertEquals(ImportProgress.Matching, importProgress(state.imports))
        model.next()
        assertEquals(listOf("finished"), gate.finished)
    }

    @Test
    fun `an import begun before is gone back to, and one that landed is gone on from`() {
        val waiting = job(State.planned)
        model.bring(StartedImport(waiting, StartedImport.Stands.Waiting))
        assertEquals(step(Step.History), state.screen)
        assertEquals(waiting.id, state.opening)
        model.back()
        library.shelf.value = Shelf(listOf(entry(dune)))
        model.bring(StartedImport(job(State.succeeded), StartedImport.Stands.Landed))
        assertEquals(step(Step.Favorites), state.screen)
        model.back()
        assertEquals(step(Step.History), state.screen)
    }

    @Test
    fun `Continue on the first screen goes to the pickers again`() {
        choose(Kind.Film)
        model.bring()
        model.back()
        model.next()
        assertEquals(step(Step.Pick(Kind.Film)), state.screen)
    }

    @Test
    fun `the imports there are, are asked for once at the start`() {
        imports = FakeImports(job(State.planned))
        assertEquals(1, state.imports.size)
        assertEquals(1, imports.refreshed)
    }
}

package app.aaru.feature.title

import app.aaru.api.generated.models.LibraryStatus
import app.aaru.api.generated.models.TitlePreview
import app.aaru.data.CallResult
import app.aaru.data.library.Shelf
import app.aaru.testing.MainDispatcherRule
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val shelf = MutableStateFlow(Shelf())
    private val pages = FakePages(severance, CallResult.Offline, shelf)
        .apply { preview = CallResult.Done(TitlePreview(severanceTitle)) }

    /** The library's own, with the id the search result has. */
    private val mine = severance.copy(title = severance.title.copy(ids = severanceHit.ids))
    private val library = FakeLibrary(shelf).apply { added = mine }

    private fun model() = CatalogViewModel(severanceHit, pages, library, Dispatchers.Main)
    private val CatalogViewModel.now get() = page.value

    @Test
    fun `looking adds nothing, and what loaded is not asked for again`() = runTest(main.dispatcher) {
        val model = model()
        assertEquals("the search's own words are there at once", "Severance", model.now.hit.title)
        model.load()
        model.load()
        assertEquals(severanceTitle, model.now.title)
        assertEquals(1, pages.resolved)
        assertNull(model.now.item)
        assertEquals(emptyList<String>(), library.asked)
    }

    @Test
    fun `an add is sent once and lands in the title's own page`() = runTest(main.dispatcher) {
        val model = model()
        library.addGate = CompletableDeferred()
        model.add(LibraryStatus.inProgress)
        model.add(LibraryStatus.wishlist)
        assertTrue(model.now.adding)
        library.addGate.complete(Unit)
        assertEquals(listOf("add Severance in_progress"), library.asked)
        assertEquals(severance.id, model.now.item)
        shelf.value = Shelf()
        assertEquals("a removal is that page's to tell", severance.id, model.now.item)
    }

    @Test
    fun `a title that is in the library is its own page`() = runTest(main.dispatcher) {
        shelf.value = Shelf(listOf(mine))
        assertEquals("the shelf knows", severance.id, model().now.item)
        shelf.value = Shelf()
        val model = model()
        pages.preview = CallResult.Done(TitlePreview(severanceTitle, severance.id))
        model.load()
        assertEquals("the server knows", severance.id, model.now.item)
    }

    @Test
    fun `a failure to add says why, and it can be tried again`() = runTest(main.dispatcher) {
        val model = model()
        model.refused.test {
            library.failure = CallResult.Refused("Not now.")
            model.add(LibraryStatus.wishlist)
            assertEquals(CallResult.Refused("Not now."), awaitItem())
        }
        assertFalse(model.now.adding)
        library.failure = null
        model.add(LibraryStatus.wishlist)
        assertEquals(severance.id, model.now.item)
    }

    @Test
    fun `a page that did not load can still be added, and loads on the next try`() = runTest(main.dispatcher) {
        val loaded = pages.preview
        pages.preview = CallResult.Offline
        val model = model()
        model.load()
        assertEquals(CallResult.Offline, model.now.failed)
        pages.preview = loaded
        model.load()
        assertNull(model.now.failed)
        assertEquals(severanceTitle, model.now.title)
    }
}

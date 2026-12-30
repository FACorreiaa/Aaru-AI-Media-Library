package app.aaru.feature.firstrun

import app.aaru.api.generated.models.SearchResults
import app.aaru.data.CallResult
import app.aaru.data.catalog.CatalogSearch
import app.aaru.rules.MediaKind
import app.aaru.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TitleFinderTest {
    @get:Rule
    val main = MainDispatcherRule(StandardTestDispatcher())

    private val asked = mutableListOf<String>()
    private var answer: CallResult<SearchResults> = CallResult.Done(SearchResults(listOf(dune), incomplete = false))
    private val finder by lazy {
        TitleFinder(
            object : CatalogSearch {
                override suspend fun search(text: String, kind: MediaKind?): CallResult<SearchResults> {
                    asked += "$text $kind"
                    return answer
                }
            }
        )
    }

    private fun finds(test: suspend TestScope.() -> Unit) = runTest(main.dispatcher) {
        backgroundScope.launch { finder.found.collect { } }
        test()
    }

    @Test
    fun `one letter asks nothing, and the rows stay`() = finds {
        finder.find("d ", MediaKind.Film)
        advanceUntilIdle()
        assertEquals(Found.Nothing, finder.found.value)
        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun `it waits for the typing to pause, and asks for the last words alone`() = finds {
        finder.find("du", MediaKind.Film)
        advanceTimeBy(100)
        finder.find("dune", MediaKind.Film)
        advanceUntilIdle()
        assertEquals(listOf("dune Film"), asked)
        assertEquals(Found.Titles("dune", listOf(dune)), finder.found.value)
    }

    @Test
    fun `the last answer stays until the next one is there`() = finds {
        finder.find("dune", MediaKind.Film)
        advanceUntilIdle()
        finder.find("dunes", MediaKind.Film)
        advanceTimeBy(100)
        assertEquals(Found.Titles("dune", listOf(dune)), finder.found.value)
        answer = CallResult.Done(SearchResults(emptyList(), incomplete = false))
        advanceUntilIdle()
        assertEquals(Found.Titles("dunes", emptyList()), finder.found.value)
    }

    @Test
    fun `a search that failed says so`() = finds {
        answer = CallResult.Offline
        finder.find("dune", MediaKind.Film)
        advanceUntilIdle()
        assertEquals(Found.Failed(CallResult.Offline), finder.found.value)
    }

    @Test
    fun `no words bring the rows back at once`() = finds {
        finder.find("dune", MediaKind.Film)
        advanceUntilIdle()
        finder.find("", MediaKind.Film)
        advanceTimeBy(1)
        assertEquals(Found.Nothing, finder.found.value)
    }
}
